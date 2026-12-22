ALTER TABLE customer
    ADD COLUMN password_hash VARCHAR(255) NULL
        COMMENT 'BCrypt password hash; NULL for console-only customers',
    ADD COLUMN role ENUM('CUSTOMER', 'ADMIN')
        NOT NULL DEFAULT 'CUSTOMER',
    ADD COLUMN created_at DATETIME
        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD CONSTRAINT uq_customer_email UNIQUE (email);

ALTER TABLE account
    ADD COLUMN created_at DATETIME
        NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX idx_tx_type
ON `transaction` (tx_type);