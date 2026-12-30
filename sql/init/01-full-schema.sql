-- ============================================================================
-- SecureBank / bank-app — Consolidated MySQL 8 Schema (Phase 11 / 12)
-- ============================================================================
-- Combines create_schema.sql, schema_v10.sql, and schema_v11.sql into a single
-- idempotent script for fresh databases and Docker initialization.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS bank
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE bank;

-- 1. CUSTOMER (authentication + role-based access control)
CREATE TABLE IF NOT EXISTS customer (
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(190) NOT NULL,
    password_hash VARCHAR(255) NULL
        COMMENT 'BCrypt hash ($2a$/$2b$) used by Spring Security',
    role ENUM('CUSTOMER', 'TELLER', 'ADMIN') NOT NULL DEFAULT 'CUSTOMER',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_customer_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. ACCOUNT (single-table inheritance: SAVINGS / CURRENT, optimistic lock @Version)
CREATE TABLE IF NOT EXISTS account (
    account_number VARCHAR(32) PRIMARY KEY,
    customer_id VARCHAR(32) NOT NULL,
    account_type ENUM('SAVINGS', 'CURRENT') NOT NULL,
    balance DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    overdraft_limit DECIMAL(15, 2) NULL,
    version BIGINT NOT NULL DEFAULT 0,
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

-- 3. TRANSACTION (immutable ledger per account)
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

-- 4. IDEMPOTENCY_KEY (prevents duplicate transfer processing on retries)
CREATE TABLE IF NOT EXISTS idempotency_key (
    key_value VARCHAR(64) PRIMARY KEY,
    endpoint VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_json TEXT NOT NULL,
    created_at DATETIME NOT NULL,
    expires_at DATETIME NOT NULL,
    INDEX idx_idem_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
