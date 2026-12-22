# Final Entity Relationship Model

## 1. Project Information

**Project Name:** Bank Management System  
**Phase:** Phase 4 – Final ER Model  
**Database:** MySQL  
**Database Name:** bank

## 2. Overview

The Bank Management System uses a relational database consisting of three main entities:

- CUSTOMER
- ACCOUNT
- TRANSACTION

The database maintains customer information, bank account details, and transaction records. Each customer can own multiple accounts, and each account can have multiple transactions.

## 3. Entity Relationship Diagram

```mermaid
erDiagram
    CUSTOMER ||--o{ ACCOUNT : owns
    ACCOUNT ||--o{ TRANSACTION : records

    CUSTOMER {
        int id PK
        string name
        string email UK
        string password_hash
        string role
        datetime created_at
    }

    ACCOUNT {
        string account_number PK
        int customer_id FK
        string account_type
        decimal balance
        decimal overdraft_limit
        datetime created_at
    }

    TRANSACTION {
        int id PK
        string account_number FK
        string tx_type
        decimal amount
        decimal balance_after
        string description
        datetime created_at
    }
```

## 4. Entity Descriptions

### 4.1 CUSTOMER

Stores customer and authentication information.

| Attribute | Description |
|---|---|
| id | Primary key |
| name | Customer name |
| email | Customer email; unique |
| password_hash | Hashed login password; nullable |
| role | CUSTOMER or ADMIN |
| created_at | Customer creation timestamp |

### 4.2 ACCOUNT

Stores customer bank account information.

| Attribute | Description |
|---|---|
| account_number | Primary key |
| customer_id | Foreign key referencing CUSTOMER |
| account_type | SAVINGS or CURRENT |
| balance | Current account balance |
| overdraft_limit | Nullable; applicable to current accounts |
| created_at | Account creation timestamp |

### 4.3 TRANSACTION

Stores all account transaction records.

| Attribute | Description |
|---|---|
| id | Primary key |
| account_number | Foreign key referencing ACCOUNT |
| tx_type | Transaction type |
| amount | Transaction amount |
| balance_after | Balance after the transaction |
| description | Transaction description |
| created_at | Transaction timestamp |

## 5. Relationships

1. **CUSTOMER – ACCOUNT:** One customer can own multiple accounts. Each account belongs to one customer.
2. **ACCOUNT – TRANSACTION:** One account can have multiple transactions. Each transaction belongs to one account.

## 6. Database Constraints

- Customer email must be unique.
- Customer role defaults to CUSTOMER.
- Password hash is nullable to maintain compatibility with existing console-created customers.
- Account customer_id references CUSTOMER.
- Transaction account_number references ACCOUNT.
- Existing account-type and transaction-type rules are retained.
- Appropriate indexes support account and transaction queries.

## 7. Design Notes

- The database uses three main entities.
- No separate authentication table is introduced.
- The password is stored as a hash, never as plain text.
- The overdraft_limit column is nullable and is relevant to CURRENT accounts.
- The account and transaction records maintain their relationships through foreign keys.
- The same database supports the existing Java console application and the future web application.

## 8. Conclusion

The final ER model provides a structured and normalized database design for the Bank Management System. It supports customer management, savings and current accounts, transaction history, authentication preparation, and reporting.