-- ============================================================
-- Phase 11 delta
-- Run in MySQL once to allow the TELLER role in customer.role.
-- ============================================================
USE bank;

ALTER TABLE customer
    MODIFY COLUMN role ENUM('CUSTOMER', 'TELLER', 'ADMIN') NOT NULL DEFAULT 'CUSTOMER';
