CREATE DATABASE IF NOT EXISTS bap_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS bap_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'bap_migrator'@'localhost' IDENTIFIED BY 'BapMigrator@Local2026';
ALTER USER 'bap_migrator'@'localhost' IDENTIFIED BY 'BapMigrator@Local2026';

CREATE USER IF NOT EXISTS 'bap_app'@'localhost' IDENTIFIED BY 'BapApp@Local2026';
ALTER USER 'bap_app'@'localhost' IDENTIFIED BY 'BapApp@Local2026';

GRANT CREATE, REFERENCES, TRIGGER, SELECT, INSERT, UPDATE, DELETE ON `bap\_dev`.* TO 'bap_migrator'@'localhost';
GRANT CREATE, REFERENCES, TRIGGER, SELECT, INSERT, UPDATE, DELETE ON `bap\_test`.* TO 'bap_migrator'@'localhost';

SET GLOBAL log_bin_trust_function_creators = 1;
FLUSH PRIVILEGES;

SET GLOBAL log_bin_trust_function_creators = 0;

-- Bang bat bien (chi SELECT, INSERT - cam UPDATE/DELETE)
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

-- Bang duoc cap nhat trang thai & so du
GRANT SELECT, INSERT, UPDATE ON bap_dev.balance_projection TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_dev.bank_account TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_dev.customer_profile TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_dev.user_account TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.balance_projection TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.bank_account TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.customer_profile TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE ON bap_test.user_account TO 'bap_app'@'localhost';

-- Bang idempotency (can them DELETE de don ban ghi qua 24h)
GRANT SELECT, INSERT, UPDATE, DELETE ON bap_dev.idempotency_record TO 'bap_app'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON bap_test.idempotency_record TO 'bap_app'@'localhost';

FLUSH PRIVILEGES;