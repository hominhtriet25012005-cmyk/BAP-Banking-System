package com.bap.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bap.bank.shared.config.TestDatabaseSafetyGuard;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Isolated("The JDBC time probe changes the JVM default timezone")
class MySqlTestDatabaseBaselineIT {

    private static final List<String> IMMUTABLE_TABLES = List.of("journal", "posting", "audit_log");
    private static final String UTC_OPTIONS =
            "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&preserveInstants=true";

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource runtimeDataSource;

    @Autowired
    private Environment environment;

    @Test
    void safetyGuardRejectsDevAndAllowsTest() {
        // Verify the guard without opening either URL.
        String server = "jdbc:mysql://localhost:3306/";
        assertThrows(IllegalStateException.class,
                () -> TestDatabaseSafetyGuard.validateUrl(server + "bap_dev" + UTC_OPTIONS));
        assertDoesNotThrow(() -> TestDatabaseSafetyGuard.validateUrl(server + "bap_test" + UTC_OPTIONS));
    }

    @Test
    void validatesMigrationsAndFindsSimulatedCash() throws SQLException {
        // Flyway validates the history and checksums; the runtime user reads the seeded row.
        flyway.validate();
        assertThat(flyway.info().applied())
                .extracting(MigrationInfo::getVersion)
                .extracting(Object::toString)
                .containsSubsequence("1", "2", "3", "4");

        try (var connection = runtimeDataSource.getConnection();
                var statement = connection.createStatement();
                var cash = statement.executeQuery("""
                        SELECT account_type, normal_balance, owner_type, bank_account_id, currency
                        FROM ledger_account WHERE code = 'SIMULATED_CASH'
                        """)) {
            assertThat(connection.getCatalog()).isEqualTo("bap_test");
            assertThat(cash.next()).isTrue();
            assertThat(cash.getString("account_type")).isEqualTo("ASSET");
            assertThat(cash.getString("normal_balance")).isEqualTo("DEBIT");
            assertThat(cash.getString("owner_type")).isEqualTo("SYSTEM");
            assertThat(cash.getObject("bank_account_id")).isNull();
            assertThat(cash.getString("currency")).isEqualTo("VND");
            assertThat(cash.next()).isFalse();
        }
    }

    @Test
    void runtimeGrantsDenyUpdatesAndDeletes() throws SQLException {
        try (var connection = runtimeDataSource.getConnection();
                var statement = connection.createStatement()) {
            // False predicates make this probe harmless even if a grant is too broad.
            for (String table : IMMUTABLE_TABLES) {
                String update = "UPDATE " + table + " SET id = id WHERE 1 = 0";
                String delete = "DELETE FROM " + table + " WHERE 1 = 0";
                assertThat(assertThrows(SQLException.class, () -> statement.executeUpdate(update)).getErrorCode())
                        .as("UPDATE privilege on %s", table).isEqualTo(1142);
                assertThat(assertThrows(SQLException.class, () -> statement.executeUpdate(delete)).getErrorCode())
                        .as("DELETE privilege on %s", table).isEqualTo(1142);
            }
        }
    }

    @Test
    void triggersRejectChangesEvenWithDmlPrivileges() throws SQLException {
        String url = environment.getRequiredProperty("spring.flyway.url");
        TestDatabaseSafetyGuard.validateUrl(url);
        try (var connection = DriverManager.getConnection(url, environment.getRequiredProperty("spring.flyway.user"),
                environment.getRequiredProperty("spring.flyway.password"));
                var statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            try {
                // Use a logical business ID outside the positive generated ID range.
                long businessId = UUID.randomUUID().getMostSignificantBits() | Long.MIN_VALUE;
                long journalId = insertAndGetId(statement, """
                        INSERT INTO journal (business_tx_id, journal_type, posted_at)
                        VALUES (%d, 'DEPOSIT', UTC_TIMESTAMP(6))
                        """.formatted(businessId));
                long postingId = insertAndGetId(statement, """
                        INSERT INTO posting (journal_id, ledger_account_id, line_no, side, amount, created_at)
                        SELECT %d, id, 1, 'DEBIT', 1000, UTC_TIMESTAMP(6)
                        FROM ledger_account WHERE code = 'SIMULATED_CASH'
                        """.formatted(journalId));
                long auditId = insertAndGetId(statement, """
                        INSERT INTO audit_log (action, outcome, occurred_at)
                        VALUES ('DEPOSIT_COMPLETED', 'SUCCESS', UTC_TIMESTAMP(6))
                        """);
                assertImmutable(statement, "journal", journalId);
                assertImmutable(statement, "posting", postingId);
                assertImmutable(statement, "audit_log", auditId);
            } finally {
                // Roll back the fixtures so cleanup never needs to bypass immutability.
                connection.rollback();
            }
        }
    }

    @Test
    void verifiesIdempotencyCollationAndTransactionNullCheck() throws SQLException {
        try (var connection = runtimeDataSource.getConnection();
                var statement = connection.createStatement();
                var column = statement.executeQuery("""
                        SELECT collation_name
                        FROM information_schema.columns
                        WHERE table_schema = DATABASE() AND table_name = 'idempotency_record'
                          AND column_name = 'idempotency_key'
                        """)) {
            assertThat(column.next()).isTrue();
            assertThat(column.getString("collation_name")).isEqualTo("utf8mb4_0900_bin");

            connection.setAutoCommit(false);
            try {
                // A nullable comparison alone could let an invalid transfer pass as SQL UNKNOWN.
                var violation = assertThrows(SQLException.class, () -> statement.executeUpdate("""
                        INSERT INTO banking_transaction
                            (reference_code, tx_type, target_account_id, amount, status, initiated_by_user_id, created_at)
                        VALUES (UUID(), 'TRANSFER', 1, 1000, 'COMPLETED', 1, UTC_TIMESTAMP(6))
                        """));
                assertThat(violation.getErrorCode()).isEqualTo(3819);
            } finally {
                connection.rollback();
            }
        }
    }

    @Test
    void roundTripsUtcDatetimeWithBothJvmTimezones() throws SQLException {
        TimeZone original = TimeZone.getDefault();
        try {
            for (String zone : List.of("UTC", "Asia/Ho_Chi_Minh")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                assertUtcRoundTrip();
            }
        } finally {
            TimeZone.setDefault(original);
        }
    }

    private void assertUtcRoundTrip() throws SQLException {
        Instant expected = Instant.parse("2026-12-31T19:23:45.123456Z");
        String url = environment.getRequiredProperty("spring.datasource.url");
        TestDatabaseSafetyGuard.validateUrl(url);
        // Open a fresh physical connection after changing the timezone so Connector/J sees the new default.
        try (Connection connection = DriverManager.getConnection(url,
                environment.getRequiredProperty("spring.datasource.username"),
                environment.getRequiredProperty("spring.datasource.password"))) {
            connection.setAutoCommit(false);
            try (var insert = connection.prepareStatement("""
                        INSERT INTO audit_log (action, outcome, occurred_at)
                        VALUES ('LOGIN_FAILED', 'FAILURE', ?)
                        """, Statement.RETURN_GENERATED_KEYS);
                    var select = connection.prepareStatement("""
                        SELECT occurred_at, DATE_FORMAT(occurred_at, '%Y-%m-%d %H:%i:%s.%f') AS stored_utc
                        FROM audit_log WHERE id = ?
                        """)) {
                insert.setObject(1, expected.atOffset(ZoneOffset.UTC), Types.TIMESTAMP);
                assertThat(insert.executeUpdate()).isEqualTo(1);
                try (var keys = insert.getGeneratedKeys()) {
                    assertThat(keys.next()).isTrue();
                    select.setLong(1, keys.getLong(1));
                }
                try (var row = select.executeQuery()) {
                    assertThat(row.next()).isTrue();
                    // Checking the stored wall time catches symmetric timezone errors on write and read.
                    assertThat(row.getString("stored_utc")).isEqualTo("2026-12-31 19:23:45.123456");
                    assertThat(row.getTimestamp("occurred_at").toInstant()).isEqualTo(expected);
                }
            } finally {
                connection.rollback();
            }
        }
    }

    private static long insertAndGetId(Statement statement, String sql) throws SQLException {
        assertThat(statement.executeUpdate(sql, Statement.RETURN_GENERATED_KEYS)).isEqualTo(1);
        try (var keys = statement.getGeneratedKeys()) {
            assertThat(keys.next()).isTrue();
            return keys.getLong(1);
        }
    }

    private static void assertImmutable(Statement statement, String table, long id) {
        String update = "UPDATE " + table + " SET id = id WHERE id = " + id;
        String delete = "DELETE FROM " + table + " WHERE id = " + id;
        assertThat(assertThrows(SQLException.class, () -> statement.executeUpdate(update)).getSQLState())
                .as("UPDATE trigger on %s", table).isEqualTo("45000");
        assertThat(assertThrows(SQLException.class, () -> statement.executeUpdate(delete)).getSQLState())
                .as("DELETE trigger on %s", table).isEqualTo("45000");
    }
}
