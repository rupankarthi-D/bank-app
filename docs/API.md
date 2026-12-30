# API Reference — SecureBank (`bank-app`)

Base path: `/api/v1`. All endpoints except health and auth require:
```http
Authorization: Bearer <jwt>
```
Obtain `<jwt>` from `POST /api/v1/auth/login` or `POST /api/v1/auth/register`.

---

## Common Shapes

**Error payload** (standard `4xx`/`5xx` JSON responses):
```json
{
  "code": "ACCOUNT_NOT_FOUND",
  "message": "Account not found: ACC9999",
  "field": "accountNumber"
}
```

**Paged response envelope:**
```json
{
  "content": [ ... ],
  "page": 0,
  "size": 20,
  "totalElements": 42,
  "totalPages": 3,
  "first": true,
  "last": false
}
```

**Error codes:**

| Code | HTTP | Meaning |
|---|---|---|
| `ACCOUNT_NOT_FOUND` | 404 | Account does not exist |
| `INSUFFICIENT_FUNDS` | 422 | Minimum balance (`1000` for SAVINGS) or overdraft limit violated |
| `INVALID_AMOUNT` | 400 | Bad business argument / numeric input (also returned on same-account transfer & non-zero account delete) |
| `INVALID_STATE` | 400 | Operation invalid in current application state |
| `VALIDATION_ERROR` | 400 | Request validation / JSON parsing failed |
| `MISSING_PARAM` | 400 | Missing required query parameter |
| `INVALID_PARAM` | 400 | Invalid query parameter type |
| `UNAUTHORIZED` | 401 | Missing, expired, or invalid JWT |
| `FORBIDDEN` | 403 | Role not permitted for this endpoint |
| `DUPLICATE_ENTRY` | 409 | Unique constraint violation (e.g., duplicate email or ID) |
| `CONCURRENT_MODIFICATION` | 409 | Optimistic lock conflict (`@Version`) |
| `FK_VIOLATION` | 409 | Foreign key constraint violation |
| `NETWORK_ERROR` | — | Client-side fetch failure |

---

## Auth

### `POST /api/v1/auth/register`
Creates a new `CUSTOMER` account and returns a JWT + customer object.

Request:
```json
{ "id": "C999", "name": "Jane", "email": "jane@test.com", "password": "password123" }
```
Response `201 Created`:
```json
{
  "token": "eyJ...",
  "customer": { "id": "C999", "name": "Jane", "email": "jane@test.com", "role": "CUSTOMER" }
}
```
Errors: `409` if email/ID already exists, `400` if validation fails (`password` min 8 chars).

### `POST /api/v1/auth/login`
Request:
```json
{ "email": "admin@bank.local", "password": "admin123" }
```
Response `200 OK`: same shape as register. `401` on invalid credentials.

### `POST /api/v1/auth/logout`
Stateless acknowledgement for client logout flows.
Response `200 OK`: `{ "ok": true }`.

---

## Accounts

### `GET /api/v1/accounts`
Roles: `ADMIN`, `TELLER`, `CUSTOMER`.

Query params:

| Param | Type | Description |
|---|---|---|
| `page` | int | Default `0` |
| `size` | int | `1–100`, default `20` |
| `sort` | string | `field,asc|desc` — e.g. `balance,desc` (default `accountNumber,asc`) |
| `type` | string | `SAVINGS` or `CURRENT` (unknown values return empty page) |
| `customerId` | string | Filter by customer ID |
| `minBalance` | double | Balance `>=` value |
| `search` | string | Case-insensitive substring match on `accountNumber` |

Response: `PageResponse<AccountDto>`.

### `GET /api/v1/accounts/{number}`
Roles: `ADMIN`, `TELLER`, `CUSTOMER`.
Response: `AccountDto`. Errors: `404` if unknown.

### `GET /api/v1/accounts/{number}/transactions`
Roles: `ADMIN`, `TELLER`, `CUSTOMER`.
Query: `page` (default `0`), `size` (`1–100`, default `20`).
Response: `PageResponse<TransactionDto>` ordered by `id ASC` (chronological).

### `POST /api/v1/accounts`
Roles: `ADMIN`, `TELLER`.

Request:
```json
{
  "customer": { "id": "C001", "name": "Alice", "email": "alice@mail.com" },
  "accountType": "SAVINGS",
  "initialDeposit": 5000,
  "overdraftLimit": null
}
```
Response `201 Created`: `AccountDto`.
Errors: `400` if savings deposit `< 1000`, negative values, or unknown `accountType`.

### `PATCH /api/v1/accounts/{number}`
Roles: `ADMIN`, `TELLER`.
Body: `{ "overdraftLimit": 2000 }`.
Only valid on `CURRENT` accounts (`400` on `SAVINGS` or negative value).

### `DELETE /api/v1/accounts/{number}`
Roles: `ADMIN` only.
Response: `204 No Content`.
Errors: `400` if balance `!= 0` (withdraw all funds first).

### `POST /api/v1/accounts/{number}/interest`
Roles: `ADMIN`, `TELLER`.
Applies `4%` annual interest to `SAVINGS` accounts.
Response `200 OK`: `AccountDto` (updated balance). `400` on `CURRENT`.

---

## Transactions

### `POST /api/v1/transactions/deposit`
Roles: `ADMIN`, `TELLER`.
Body: `{ "accountNumber": "ACC1001", "amount": 100 }`.
Response `200 OK`: `{ "account": AccountDto, "transaction": TransactionDto }`.

### `POST /api/v1/transactions/withdraw`
Roles: `ADMIN`, `TELLER`.
Body: `{ "accountNumber": "ACC1001", "amount": 100 }`.
Response `200 OK`: `{ "account": AccountDto, "transaction": TransactionDto }`.
Errors: `422 INSUFFICIENT_FUNDS` if balance would fall below `1000` (SAVINGS) or `-overdraftLimit` (CURRENT).

### `POST /api/v1/transactions/transfer`
Roles: `ADMIN`, `TELLER`, `CUSTOMER`.
Optional header: `Idempotency-Key: <uuid>`.
Body: `{ "fromAccount": "ACC1001", "toAccount": "ACC1002", "amount": 200 }`.
Response `200 OK`: `{ "from": AccountDto, "to": AccountDto, "txOut": TransactionDto, "txIn": TransactionDto }`.

**Idempotency:** re-sending the same `Idempotency-Key` with the same body returns the cached original response without a second debit. Records expire after 24 hours. Re-using a key with different request details returns `400`.

Errors:
- `422 INSUFFICIENT_FUNDS` — atomic rollback, no balance changes
- `404 ACCOUNT_NOT_FOUND` — either account missing
- `400 INVALID_AMOUNT` — same-account transfer or >2 decimal places

---

## Reports

Roles: `ADMIN`, `TELLER` for all report endpoints.

- `GET /api/v1/reports/high-value?threshold=5000` → `AccountDto[]` sorted by balance DESC
- `GET /api/v1/reports/totals-by-type` → `{ "SAVINGS": 22000.0, "CURRENT": 12500.0 }`
- `GET /api/v1/reports/deposits-by-type` → total of `DEPOSIT` transactions grouped by account type
- `GET /api/v1/reports/top-transactions`
  - `?n=3` → `TransactionDto[]` (flat top-N, backward compatible)
  - `?page=0&size=20` → `PageResponse<TransactionDto>` (paged)
- `GET /api/v1/reports/top-customers?n=5` → `string[]` formatted as `"<id> - <name> : <total>"`

---

## Health

- `GET /api/health` · `GET /api/v1/health` — Public. Returns `{ "status": "UP", "service": "bank-app" }`.

*(Note: `/actuator/health` is not currently enabled because `spring-boot-starter-actuator` is not included in `pom.xml`.)*

---

## RBAC Matrix

| Endpoint | ADMIN | TELLER | CUSTOMER | Unauth |
|---|---|---|---|---|
| `POST /api/v1/auth/*` | ✓ | ✓ | ✓ | ✓ |
| `GET /api/health`, `/api/v1/health` | ✓ | ✓ | ✓ | ✓ |
| `GET /api/v1/accounts` | ✓ | ✓ | ✓ | 401 |
| `GET /api/v1/accounts/{n}` | ✓ | ✓ | ✓ | 401 |
| `GET /api/v1/accounts/{n}/transactions` | ✓ | ✓ | ✓ | 401 |
| `POST /api/v1/accounts` | ✓ | ✓ | 403 | 401 |
| `PATCH /api/v1/accounts/{n}` | ✓ | ✓ | 403 | 401 |
| `DELETE /api/v1/accounts/{n}` | ✓ | 403 | 403 | 401 |
| `POST /api/v1/accounts/{n}/interest` | ✓ | ✓ | 403 | 401 |
| `POST /api/v1/transactions/deposit` | ✓ | ✓ | 403 | 401 |
| `POST /api/v1/transactions/withdraw` | ✓ | ✓ | 403 | 401 |
| `POST /api/v1/transactions/transfer` | ✓ | ✓ | ✓ | 401 |
| `GET /api/v1/reports/**` | ✓ | ✓ | 403 | 401 |
