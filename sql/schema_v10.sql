-- ============================================================
-- Phase 10 delta
-- Run in MySQL Workbench once, after create_schema.sql (and schema_v4.sql if migrating from v1).
-- ============================================================
USE bank;

-- 1. Idempotency table — persists client-provided Idempotency-Key
--    for POST /api/transactions/transfer so retries return the same result.
CREATE TABLE IF NOT EXISTS idempotency_key (
    key_value     VARCHAR(64)  PRIMARY KEY,
    endpoint      VARCHAR(128) NOT NULL,
    request_hash  VARCHAR(64)  NOT NULL,
    response_json TEXT         NOT NULL,
    created_at    DATETIME     NOT NULL,
    expires_at    DATETIME     NOT NULL,
    INDEX idx_idem_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Optimistic locking on account (new @Version column)
--    If this errors with "Duplicate column name 'version'", it was already applied.
ALTER TABLE account
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- ============================================================
-- Reference shape after this delta
-- ============================================================
-- account          (account_number PK, customer_id FK, account_type,
--                   balance, overdraft_limit NULL, created_at, version)
-- transaction      (id PK, account_number FK, tx_type, amount,
--                   balance_after, description, created_at)
-- idempotency_key  (key_value PK, endpoint, request_hash, response_json,
--                   created_at, expires_at)

-- Verify in Workbench:
-- USE bank;
-- SHOW COLUMNS FROM account;           -- expect `version` row
-- SHOW TABLES LIKE 'idempotency_key';  -- expect 1 row
