# NOVAPAY — Multi-Currency FinTech Payment Wallet

NOVAPAY is a full-stack multi-currency digital wallet built with **Java 21 + Spring Boot 3.2.5**, **PostgreSQL + Flyway**, **Redis**, **Apache Kafka**, and **React 18 + TypeScript + Vite + Tailwind CSS**.

## Core Architecture

- **Modular Monolith Backend (`backend/src/main/java/com/novapay/`)**:
  - `identity` & `users`: JWT access tokens (in-memory on frontend), HttpOnly refresh-token rotation with reuse detection, BCrypt password hashing, brute-force lockout, RFC 6238 TOTP MFA, AES-256-GCM secret encryption, RBAC (`ROLE_USER`, `ROLE_ADMIN`), and active session management.
  - `ledger` & `wallets`: Double-entry accounting ledger (`journal_transactions`, `journal_entries`, `ledger_accounts`). Wallet available and pending balances are derived directly from immutable ledger entries (`Total Debits == Total Credits` per currency per transaction), with pessimistic row locking in deterministic UUID order to prevent deadlocks and overdrafts.
  - `deposits` & `payments`: Razorpay sandbox order creation, HMAC-SHA256 payment & webhook signature verification, idempotent webhook processing, and a clearly labeled `DEV_SIMULATOR` checkout flow when credentials are absent.
  - `transfers`: Instant same-currency P2P transfers with idempotency keys, daily/per-tx limits, self-transfer guard, and dual-sided transaction history.
  - `withdrawals`: State machine (`PENDING` → `PROCESSING` → `COMPLETED` or `FAILED` → `REVERSED`) using a pending-balance reservation ledger account and safe reversal on failure.
  - `exchange`: Fixer API integration with Redis caching, explicit development fallback rates, 120-second time-locked quotes, configurable conversion fees, and atomic dual-currency ledger posting.
  - `beneficiaries`, `notifications`, `transactions`, `audit`, `admin`: Full CRUD, search/filtering/pagination, downloadable receipts, audit logging, and admin governance (ledger reconciliation, withdrawal review, user status, fee/limit config).

## Supported Currencies & Precision

- `USD` ($), `EUR` (€), `GBP` (£), `INR` (₹): 2 decimal places (`HALF_EVEN`)
- `JPY` (¥): 0 decimal places (`HALF_EVEN`)
- Database monetary columns: `NUMERIC(19, 4)` (rates `NUMERIC(19, 8)`)

## Running Locally

### Option 1: Docker Compose (Recommended)
```bash
cp .env.example .env
docker compose up --build
```
- Frontend: http://localhost:3000
- Backend API: http://localhost:8080/api/v1
- Swagger UI: http://localhost:8080/swagger-ui.html

### Option 2: Manual Local Development
1. Start PostgreSQL (port `5432`, db `novapay_db`, user `novapay_user`).
2. Start the backend:
   ```bash
   mvn -f backend/pom.xml spring-boot:run
   ```
3. Start the frontend:
   ```bash
   npm --prefix frontend install
   npm --prefix frontend run dev
   ```
   Open http://localhost:5173.

### Development Demo Accounts (`dev` profile)
- Standard User: `alex@novapay.dev` / `User123!@#`
- Admin User: `admin@novapay.dev` / `Admin123!@#`

## Running Tests

- **Backend Unit, Integration & Financial Integrity Tests**:
  ```bash
  mvn -f backend/pom.xml test
  ```
- **Frontend Unit & Component Tests (Vitest)**:
  ```bash
  npm --prefix frontend test
  ```
- **Frontend TypeScript & Production Build**:
  ```bash
  npm --prefix frontend run build
  ```
- **End-to-End Tests (Playwright, requires running app)**:
  ```bash
  npx --prefix frontend playwright test
  ```
