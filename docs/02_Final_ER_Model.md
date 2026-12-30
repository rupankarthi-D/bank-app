# Final Entity Relationship Model

## 1. Project Information

**Project Name:** Bank Management System (SecureBank)  
**Updated:** Phase 11 / 12 (aligned with MySQL 8 schema in `sql/full_schema.sql`)  
**Database:** MySQL 8 (`bank`)

## 2. Overview

The database consists of four tables:

- `customer` — user profiles, BCrypt password hashes, and RBAC roles (`CUSTOMER`, `TELLER`, `ADMIN`)
- `account` — single-table inheritance for `SAVINGS` and `CURRENT` accounts with optimistic locking (`version`)
- `transaction` — immutable transaction ledger per account
- `idempotency_key` — request deduplication records for `POST /api/v1/transactions/transfer`

## 3. Entity Relationship Diagram

```mermaid
erDiagram
    CUSTOMER ||--o{ ACCOUNT : owns
    ACCOUNT ||--o{ TRANSACTION : records

    CUSTOMER {
        varchar(32) id PK
        varchar(120) name
        varchar(190) email UK
        varchar(255) password_hash
        enum role "CUSTOMER | TELLER | ADMIN"
        datetime created_at
    }

    ACCOUNT {
        varchar(32) account_number PK
        varchar(32) customer_id FK
        enum account_type "SAVINGS | CURRENT"
        decimal(15_2) balance
        decimal(15_2) overdraft_limit "NULL for SAVINGS"
        bigint version "Optimistic lock"
        datetime created_at
    }

    TRANSACTION {
        bigint id PK
        varchar(32) account_number FK
        enum tx_type "DEPOSIT | WITHDRAW | TRANSFER_IN | TRANSFER_OUT | INTEREST"
        decimal(15_2) amount
        decimal(15_2) balance_after
        varchar(255) description
        datetime created_at
    }

    IDEMPOTENCY_KEY {
        varchar(64) key_value PK
        varchar(128) endpoint
        varchar(64) request_hash
        text response_json
        datetime created_at
        datetime expires_at
    }
```

## 4. Entity Descriptions

### 4.1 `customer`
| Column | Type | Notes |
|---|---|---|
| `id` | `VARCHAR(32)` PK | e.g. `U001`, `U002`, `C001`, `CUST1001` |
| `name` | `VARCHAR(120)` NOT NULL | Display name |
| `email` | `VARCHAR(190)` UNIQUE NOT NULL | Login identifier & JWT `sub` claim |
| `password_hash` | `VARCHAR(255)` NULL | BCrypt hash (`$2a$` / `$2b$`) |
| `role` | `ENUM('CUSTOMER','TELLER','ADMIN')` | Defaults to `'CUSTOMER'` |
| `created_at` | `DATETIME` NOT NULL | Creation timestamp |

### 4.2 `account`
| Column | Type | Notes |
|---|---|---|
| `account_number` | `VARCHAR(32)` PK | e.g. `ACC1001` |
| `customer_id` | `VARCHAR(32)` FK | References `customer(id)` (`ON UPDATE/DELETE CASCADE`) |
| `account_type` | `ENUM('SAVINGS','CURRENT')` | JPA discriminator column |
| `balance` | `DECIMAL(15,2)` NOT NULL | Current balance |
| `overdraft_limit` | `DECIMAL(15,2)` NULL | Non-negative check; used by `CURRENT` accounts |
| `version` | `BIGINT` NOT NULL DEFAULT 0 | JPA `@Version` optimistic lock |
| `created_at` | `DATETIME` NOT NULL | Creation timestamp |

### 4.3 `transaction`
| Column | Type | Notes |
|---|---|---|
| `id` | `BIGINT` AUTO_INCREMENT PK | Sequence id |
| `account_number` | `VARCHAR(32)` FK | References `account(account_number)` |
| `tx_type` | `ENUM(...)` NOT NULL | `DEPOSIT`, `WITHDRAW`, `TRANSFER_IN`, `TRANSFER_OUT`, `INTEREST` |
| `amount` | `DECIMAL(15,2)` NOT NULL | Positive check (`amount > 0`) |
| `balance_after` | `DECIMAL(15,2)` NOT NULL | Running balance snapshot |
| `description` | `VARCHAR(255)` NULL | Human-readable note |
| `created_at` | `DATETIME` NOT NULL | Timestamp |

### 4.4 `idempotency_key`
| Column | Type | Notes |
|---|---|---|
| `key_value` | `VARCHAR(64)` PK | Client `Idempotency-Key` header |
| `endpoint` | `VARCHAR(128)` NOT NULL | Target endpoint |
| `request_hash` | `VARCHAR(64)` NOT NULL | Payload hash for conflict detection |
| `response_json` | `TEXT` NOT NULL | Cached JSON response |
| `created_at` | `DATETIME` NOT NULL | Stored timestamp |
| `expires_at` | `DATETIME` NOT NULL | Indexed expiry timestamp |

## 5. Relationships & Constraints
- One `customer` owns zero or more `account` records (`1:N`).
- One `account` records zero or more `transaction` entries (`1:N`).
- Unique email constraint on `customer(email)`.
- Positive amount constraint on `transaction(amount)`.
- Non-negative overdraft constraint on `account(overdraft_limit)`.
