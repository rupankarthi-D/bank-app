-- ============================================================================
-- SecureBank / bank-app — Complete MySQL 8 Database Schema & Demo Seed
-- ============================================================================
-- Aligned with:
--   - DatabaseConfig.java
--   - JdbcAccountRepository.java
--   - BankApiController.java (login, register, accounts, transfers, reports)
--   - PasswordUtil.java (PBKDF2WithHmacSHA256)
--
-- How to run:
--   1. Open MySQL Workbench (or mysql CLI) connected as root.
--   2. Execute this entire file.
--   3. If you previously had incompatible tables (for example INT customer.id),
--      uncomment the DROP TABLE block below first to start completely fresh.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS bank
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE bank;

-- ----------------------------------------------------------------------------
-- OPTIONAL CLEAN RESET (uncomment ONLY if you want to wipe existing data)
-- ----------------------------------------------------------------------------
-- SET FOREIGN_KEY_CHECKS = 0;
-- DROP TABLE IF EXISTS `transaction`;
-- DROP TABLE IF EXISTS account;
-- DROP TABLE IF EXISTS customer;
-- SET FOREIGN_KEY_CHECKS = 1;

-- ----------------------------------------------------------------------------
-- 1. CUSTOMER TABLE
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS customer (
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(190) NOT NULL,
    password_hash VARCHAR(255) NULL
        COMMENT 'PBKDF2 hash from PasswordUtil; NULL for console-only customers',
    role ENUM('CUSTOMER', 'TELLER', 'ADMIN') NOT NULL DEFAULT 'CUSTOMER',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_customer_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 2. ACCOUNT TABLE
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS account (
    account_number VARCHAR(32) PRIMARY KEY,
    customer_id VARCHAR(32) NOT NULL,
    account_type ENUM('SAVINGS', 'CURRENT') NOT NULL,
    balance DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    overdraft_limit DECIMAL(15, 2) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_account_customer (customer_id),
    INDEX idx_account_type (account_type),
    CONSTRAINT fk_account_customer
        FOREIGN KEY (customer_id) REFERENCES customer (id)
        ON UPDATE CASCADE
        ON DELETE CASCADE,
    CONSTRAINT chk_overdraft_non_negative
        CHECK (overdraft_limit IS NULL OR overdraft_limit >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 3. TRANSACTION TABLE
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `transaction` (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_number VARCHAR(32) NOT NULL,
    tx_type ENUM('DEPOSIT', 'WITHDRAW', 'TRANSFER_IN', 'TRANSFER_OUT', 'INTEREST') NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    balance_after DECIMAL(15, 2) NOT NULL,
    description VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_tx_account (account_number),
    INDEX idx_tx_type (tx_type),
    INDEX idx_tx_created_at (created_at),
    CONSTRAINT fk_tx_account
        FOREIGN KEY (account_number) REFERENCES account (account_number)
        ON UPDATE CASCADE
        ON DELETE CASCADE,
    CONSTRAINT chk_tx_amount_positive
        CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 4. OPTIONAL DEMO SEED DATA (safe to re-run with INSERT IGNORE)
--    Demo Login:
--      Email:    alice@mail.com
--      Password: alice123
--    (Remove or change this user before any real deployment.)
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO customer (id, name, email, password_hash, role)
VALUES (
    'CUST1001',
    'Alice Johnson',
    'alice@mail.com',
    'pbkdf2$120000$qMUiFuFAQVdNj6GzwywBVg==$K0ls8jA7rzpmfNRa0UHD+6c3gmxPXXS29BOX55VrLWE=',
    'CUSTOMER'
);

INSERT IGNORE INTO account (account_number, customer_id, account_type, balance, overdraft_limit)
VALUES
    ('ACC1001', 'CUST1001', 'SAVINGS', 5500.00, NULL),
    ('ACC1002', 'CUST1001', 'CURRENT', 7250.00, 1000.00),
    ('ACC1003', 'CUST1001', 'SAVINGS', 1500.00, NULL);

-- Seed sample transactions only if the transaction table is currently empty
INSERT INTO `transaction` (account_number, tx_type, amount, balance_after, description, created_at)
SELECT account_number, tx_type, amount, balance_after, description, created_at
FROM (
    SELECT 'ACC1001' AS account_number, 'DEPOSIT' AS tx_type, 5000.00 AS amount, 5000.00 AS balance_after, 'Initial deposit' AS description, '2026-12-10 11:00:00' AS created_at
    UNION ALL SELECT 'ACC1001', 'DEPOSIT',   500.00, 5500.00, 'Bonus deposit',   '2026-12-11 14:20:00'
    UNION ALL SELECT 'ACC1002', 'DEPOSIT',  8000.00, 8000.00, 'Initial deposit', '2026-12-10 11:05:00'
    UNION ALL SELECT 'ACC1002', 'WITHDRAW',  750.00, 7250.00, 'Office supplies', '2026-12-12 16:45:00'
    UNION ALL SELECT 'ACC1003', 'DEPOSIT',  1500.00, 1500.00, 'Initial deposit', '2026-12-12 09:30:00'
) AS seed_rows
WHERE NOT EXISTS (SELECT 1 FROM `transaction` LIMIT 1);

-- ----------------------------------------------------------------------------
-- 5. VERIFICATION QUERIES
-- ----------------------------------------------------------------------------
SHOW TABLES;
SELECT id, name, email, role, created_at FROM customer;
SELECT account_number, customer_id, account_type, balance, overdraft_limit FROM account;
SELECT id, account_number, tx_type, amount, balance_after, description, created_at FROM `transaction` ORDER BY id;
