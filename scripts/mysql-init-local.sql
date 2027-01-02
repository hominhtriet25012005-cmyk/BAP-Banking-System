-- Open this file in MySQL Workbench as root on your local MySQL server.
-- Run the two selections separately and keep this connection open between steps.

-- Step 1: Select and run this block before Flyway.
CREATE DATABASE IF NOT EXISTS bap_dev
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS bap_test
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- Save the generated passwords from Workbench's result grids for local configuration.
-- Rerunning this block keeps the passwords and existing grants of these accounts.
CREATE USER IF NOT EXISTS 'bap_migrator'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
CREATE USER IF NOT EXISTS 'bap_app'@'localhost' IDENTIFIED BY RANDOM PASSWORD;

-- Flyway owns schema creation. The test suite also uses the migrator for trigger DML probes.
-- These grants escape the underscores for MySQL's default partial_revokes=OFF.
GRANT CREATE, REFERENCES, TRIGGER, SELECT, INSERT, UPDATE, DELETE
    ON `bap\_dev`.* TO 'bap_migrator'@'localhost';
GRANT CREATE, REFERENCES, TRIGGER, SELECT, INSERT, UPDATE, DELETE
    ON `bap\_test`.* TO 'bap_migrator'@'localhost';

-- With binary logging enabled, temporarily allow the migrator to create triggers.
-- Step 2 restores the original setting using this Workbench connection.
SET @bap_original_trigger_trust = @@GLOBAL.log_bin_trust_function_creators;
SET GLOBAL log_bin_trust_function_creators = IF(@@GLOBAL.log_bin, 1, @bap_original_trigger_trust);

-- Pause here. Run Flyway V1 through V4 as bap_migrator on bap_dev and bap_test.

-- Step 2: Select and run this block after both schemas have migrated.
SET GLOBAL log_bin_trust_function_creators =
    COALESCE(@bap_original_trigger_trust, @@GLOBAL.log_bin_trust_function_creators);

-- Append-only records and fixed ledger accounts.
GRANT SELECT, INSERT ON bap_dev.journal TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_dev.posting TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_dev.audit_log TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_dev.banking_transaction TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_dev.ledger_account TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_test.journal TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_test.posting TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_test.audit_log TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_test.banking_transaction TO 'bap_app'@'localhost';
GRANT SELECT, INSERT ON bap_test.ledger_account TO 'bap_app'@'localhost';

-- Mutable projections and customer/account state.
GRANT SELECT, INSERT, UPDATE ON bap_dev.balance_projection TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_dev.bank_account TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_dev.customer_profile TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_dev.user_account TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.balance_projection TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.bank_account TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.customer_profile TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.user_account TO 'bap_app'@'localhost';

-- Expired idempotency records are deleted after the retention window.
GRANT SELECT, INSERT, UPDATE, DELETE ON bap_dev.idempotency_record TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON bap_test.idempotency_record TO 'bap_app'@'localhost';

-- Verify bap_app has only global USAGE and the table grants above, with no role grants.
SHOW GRANTS FOR 'bap_app'@'localhost';
SHOW GRANTS FOR 'bap_migrator'@'localhost';

-- The append-only triggers should show bap_migrator@localhost as their definer.
SELECT TRIGGER_SCHEMA, TRIGGER_NAME, DEFINER
FROM information_schema.TRIGGERS
WHERE TRIGGER_SCHEMA IN ('bap_dev', 'bap_test')
ORDER BY TRIGGER_SCHEMA, TRIGGER_NAME;

