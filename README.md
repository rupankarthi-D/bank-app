# SecureBank (`bank-app`) — Banking Operations Portal

Full-stack banking app: **Spring Boot 3.3 REST API** + **Spring Security 6 JWT (RBAC)** + **Spring Data JPA / MySQL 8** + **responsive Web Components SPA**, packaged with **Docker Compose + nginx**.

**Status:** Phases 1–12 complete. All business rules (Savings min-balance `1000.00` & `4%` interest, Current overdraft limit, atomic idempotent transfer) are enforced server-side, all endpoints are role-guarded, and the full stack is deployable with one command.

---

## Quick Start (Docker)

```bash
cp .env.example .env
# Edit .env — set MYSQL_ROOT_PASSWORD and BANK_JWT_SECRET (32+ bytes)
docker compose up --build -d

# Wait ~60s for stack to be healthy
docker compose ps
# -> mysql: healthy, bankops-api: healthy, bankops-web: running

# Run smoke test (24 assertions; requires Python 3 or Python)
BASE_URL=http://localhost:8081 ./scripts/smoke-test.sh
```

On Windows PowerShell:
```powershell
Copy-Item .env.example .env
# Edit .env — set MYSQL_ROOT_PASSWORD and BANK_JWT_SECRET (32+ bytes)
docker compose up --build -d
.\verify.ps1 -BaseUrl http://localhost:8081
```

Open → http://localhost:8081

### Seeded Demo Users (`dev` / `test` / `default` profiles only)

| Email | Password | Role |
|---|---|---|
| `admin@bank.local` | `admin123` | `ADMIN` |
| `teller@bank.local` | `teller123` | `TELLER` |
| `alice@mail.com` | `alice123` | `CUSTOMER` |

---

## Manual Setup (No Docker)

**Prerequisites:** Java 17+, Maven 3.9+ (or Eclipse m2e), MySQL 8.

1. Create schema in MySQL 8 (Workbench or CLI):
   - Fresh DB: run `sql/full_schema.sql`.
   - Migrating an existing DB from earlier phases: run `sql/schema_v4.sql` (if needed), then `sql/schema_v10.sql`, then `sql/schema_v11.sql`.
2. Configure environment variables (PowerShell example):
   ```powershell
   $env:BANK_DB_URL="jdbc:mysql://localhost:3306/bank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
   $env:BANK_DB_USER="root"
   $env:BANK_DB_PASSWORD="your-mysql-password"
   ```
3. Run the API + static SPA:
   ```powershell
   mvn spring-boot:run -Dspring-boot.run.profiles=dev
   ```
   *(Or run `com.example.bank.BankWebApplication` from Eclipse with active profile `dev`.)*
4. Open → http://localhost:8080/index.html
5. Run the smoke test in another terminal:
   ```powershell
   .\verify.ps1
   # Or in Git Bash:
   BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
   ```

---

## Run the Tests

Tests use an **H2 in-memory database** (`src/test/resources/application-test.properties`) — no MySQL instance is required.

```bash
mvn clean test                              # all 38 tests
mvn -Dtest=BankServiceTest test             # 10 unit tests (domain rules)
mvn -Dtest=JwtServiceTest test              # 4 unit tests (JWT signing/validation)
mvn -Dtest=SecurityRbacMockMvcTest test     # 6 web-slice RBAC tests
mvn -Dtest=ApiIntegrationTest test          # 18 full-stack integration tests
```

*(In Eclipse: right-click project → Run As → Maven test / JUnit Test.)*

---

## Architecture

```text
Browser (SPA — Web Components, ES modules)
  │  fetch /api/v1/* (Bearer JWT in Authorization header)
  ▼
nginx (bankops-web :8081)  ──▶  static HTML/JS/CSS
  │  /api/* reverse proxy
  ▼
Spring Boot (bankops-api :8080)
  ├─ Security: JwtAuthFilter → SecurityContext → @PreAuthorize guards
  ├─ Controllers: Auth, Health, Account, Transaction, Report (/api/v1)
  ├─ Service: JpaBankingService (transactional, pessimistic lock, idempotency)
  ├─ Fallback: BankService (console UI & JDBC legacy mode)
  └─ Repositories: Spring Data JPA → MySQL 8.4 (prod/docker) / H2 (tests)
```

- **Phases 1–3:** OOP domain model, Streams reporting, console UI, JDBC MySQL persistence
- **Phases 4–7:** Responsive multi-page Web Components SPA & API module
- **Phases 8–10:** Spring Boot REST, Spring Data JPA, pagination, `@Version` optimistic locking, persisted transfer idempotency
- **Phase 11:** Spring Security 6, HS256 JWT, BCrypt, `ADMIN` / `TELLER` / `CUSTOMER` RBAC
- **Phase 12:** H2 integration tests, Docker + nginx stack, smoke test scripts, API reference

See [docs/API.md](docs/API.md) for the complete endpoint reference and RBAC matrix.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Build | Maven 3.9 |
| Backend | Spring Boot 3.3.0, Spring Security 6, Spring Data JPA, Hibernate 6, JJWT 0.12.5 |
| Database | MySQL 8.4 (Docker) / 8.0+ (local), H2 (tests) |
| Frontend | Vanilla ES Modules + Web Components, no bundler |
| Container | Multi-stage Docker (`eclipse-temurin:17-jre-alpine`) + `nginx:1.27-alpine` |

---

## Environment Variables

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `MYSQL_ROOT_PASSWORD` | yes (Docker) | — | MySQL root password |
| `BANK_JWT_SECRET` | yes (prod/Docker) | dev fallback in `application-dev.properties` | HS256 signing key (32+ bytes) |
| `BANK_DB_URL` | prod | `jdbc:mysql://localhost:3306/bank?...` | JDBC URL |
| `BANK_DB_USER` | no | `root` | DB username |
| `BANK_DB_PASSWORD` | prod | `""` | DB password (Docker maps `MYSQL_ROOT_PASSWORD`) |
| `SPRING_PROFILES_ACTIVE` | no | `dev` (compose) / `prod` (Dockerfile) | `dev`, `prod`, or `test` |
| `WEB_PORT` | no | `8081` | Host port for nginx frontend |
| `BANK_CORS_ALLOWED_ORIGINS` | no | `http://localhost:8080,...` | Comma-separated allowed CORS origins |

---

## Operations

```bash
docker compose logs -f bankops-api      # follow API logs
docker compose restart bankops-api      # restart only API
docker compose down                     # stop containers (preserve DB volume)
docker compose down -v                  # stop + wipe DB volume (re-runs sql/init)
```

---

## Troubleshooting

| Problem | Fix |
|---|---|
| `bankops-api` unhealthy | Run `docker compose logs bankops-api` — usually DB connection or `BANK_JWT_SECRET` shorter than 32 bytes. |
| Login returns `401` for seeded users | Active profile isn't `dev`/`test`/`default`. Check `SPRING_PROFILES_ACTIVE`. |
| `403` on a valid role | Check the RBAC matrix in [docs/API.md](docs/API.md). |
| Port `3306` already in use | Stop local MySQL service, or remove `ports: ["3306:3306"]` from `docker-compose.yml` (the API connects internally). |
| Port `8081` already in use | Change `WEB_PORT` in `.env` (e.g., `WEB_PORT=8090`). |
| `sql/init` errors on first boot | Run `docker compose down -v`, then `docker compose up --build -d`. |
| Frontend logout keeps old session | Fixed in `shell-boot.js` (`sessionStore.clear()`). Hard-refresh browser (`Ctrl+Shift+R`). |
