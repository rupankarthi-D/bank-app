# Testing Documentation

## 1. Automated Test Suite (`src/test/java`)
| Test Class | Type | Coverage |
|---|---|---|
| `BankServiceTest` | Unit (JUnit 5) | Savings minimum deposit/balance, 4% interest, Current overdraft limits, transfer atomicity, same-account rejection, not-found errors, reporting aggregations |
| `JwtServiceTest` | Unit (JUnit 5) | HS256 token issue & claim parsing, tampered signature rejection, wrong-secret rejection, expired token rejection |
| `SecurityRbacMockMvcTest` | Web slice (`@WebMvcTest`) | Public health endpoints, 401 unauthenticated/tampered JWT, register (`201`/`409`), login (`200`/`401`), full `CUSTOMER` / `TELLER` / `ADMIN` RBAC matrix |

Run all automated tests with:
```bash
mvn test
```

## 2. Live End-to-End Verification (`verify.ps1`)
Verified against live Spring Boot (`dev` profile) + MySQL 8:
- Public endpoints: `GET /api/health` (`200`), `GET /api/v1/health` (`200`)
- Unauthenticated `GET /api/v1/accounts` → `401`
- Invalid password login → `401`
- Seeded logins (`ADMIN`, `TELLER`, `CUSTOMER`) → `200` with signed JWT
- Tampered JWT signature → `401`
- `CUSTOMER`: read accounts (`200`), create/patch/delete/interest/deposit/withdraw/reports (`403`)
- `TELLER`: read accounts (`200`), read reports (`200`), delete account (`403`)
- `ADMIN`: read accounts (`200`), read reports (`200`)
- Static assets: `/index.html`, `/api/bankApi.js`, `/auth/sessionStore.js`, `/js/page-login.js` (`200`)
- Spring Security log check: no `Using generated security password` warning

Result: **25 PASSED, 0 FAILED** (non-destructive live suite).

## 3. Manual UI Checklist (Browser)
1. Clear `localStorage` and open `http://localhost:8080/index.html`.
2. Confirm `api.mode === "live"` in DevTools console.
3. Log in as `alice@mail.com` / `alice123` (`CUSTOMER`), inspect `localStorage.BANK_SESSION`, verify dashboard & statements load from `/api/v1/*`.
4. Log in as `teller@bank.local` / `teller123` (`TELLER`), perform a deposit and open Reports.
5. Log in as `admin@bank.local` / `admin123` (`ADMIN`), verify full navigation and delete-account access (on a zero-balance test account).
6. Refresh (F5) and confirm session persists; clear `localStorage` and confirm redirect to login.
