# NOVAPAY — Security Audit & Remediation Report

## 1. Executive Summary
This document records the baseline security audit, STRIDE threat model, remediations implemented, and adversarial verification results for the NOVAPAY multi-currency payment wallet (`backend/` and `frontend/`).

All critical and high-risk findings identified in the initial baseline were remediated directly in code and verified via automated unit, integration, concurrency, and adversarial security tests. No compliance certification (e.g., PCI DSS, SOC 2) is claimed without independent external assessment.

---

## 2. STRIDE Threat Model

| Threat | Actor | Component | Potential Impact | Existing Control | Mitigation Implemented | Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Spoofing (JWT)** | External attacker | `JwtService`, `JwtAuthenticationFilter` | Forged user/admin identity | HMAC-SHA256 signature | Explicit `HS256`, `iss=novapay-api`, `aud=novapay-web`, `typ=access`, `nbf`, `exp` validation | `SecurityAdversarialTest` |
| **Tampering / Replay (MFA)** | Account hijacker | `TotpService`, `AuthService` | Reuse of intercepted 6-digit TOTP within 90s window | AES-256-GCM secret encryption | `lastUsedBucket` replay protection + 8 single-use hashed recovery codes (`V4__security_hardening.sql`) | `SecurityAdversarialTest` |
| **CSRF on Auth Cookies** | Malicious website | `AuthController` (`/refresh`, `/logout`) | Forced session refresh or logout | `HttpOnly`, `SameSite` cookie | `CookieOriginCsrfFilter` validating `Origin`/`Referer` against allowlist | `SecurityAdversarialTest` |
| **Repudiation / Ledger Tampering** | Malicious user / bug | `LedgerService`, `WalletService` | Unbalanced money creation or negative balance | Double-entry ledger, `NUMERIC(19,4)` | Deterministic dual-wallet pessimistic locks, immutable `JournalEntry`, `ReconciliationService` | `FinancialIntegrityIntegrationTest` |
| **Information Disclosure (Cache/Headers)** | Shared browser / XSS | `SecurityConfig`, `AuthContext.tsx` | Residual cached financial data or clickjacking | In-memory access token | CSP, HSTS, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy`, `queryClient.clear()` on logout | `SecurityAndApiIntegrationTest` |
| **Denial of Service** | Unauthenticated / Authenticated | Controllers, `RateLimitingFilter` | OOM via `size=1000000` or brute-force flooding | Basic auth rate limit | `PageResponse.clampSize` (`1..100`), expanded rate limiting on MFA, transfers, withdrawals, deposits, FX, webhooks | `SecurityAdversarialTest` |
| **Elevation of Privilege / Misconfig** | DevOps / Deployment error | `application-prod.yml`, `docker-compose.yml` | Prod booting with dev fallback rates or simulator | Separate `prod` YAML | `ProductionSafetyValidator` refuses `prod` boot if dev flags/default secrets are active; Compose binds DB/Redis/Kafka to `127.0.0.1` | `SecurityAdversarialTest` |

---

## 3. Vulnerabilities Discovered & Remediated

1. **[HIGH] Missing Production Startup Guardrails**: Under `prod`, insecure env overrides could silently enable `DEV_SIMULATOR` or `DEV_FALLBACK` FX rates.
   - **Fix**: Added [ProductionSafetyValidator.java](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/java/com/novapay/common/config/ProductionSafetyValidator.java) (`@Profile("prod")`) blocking startup on 8 insecure conditions.
2. **[HIGH] JWT Claims Validation Gaps**: `JwtService` did not enforce `iss`, `aud`, `typ`, or `nbf`.
   - **Fix**: Enforced strict issuer, audience, `typ=access`, `nbf`, and `Jwts.SIG.HS256` in [JwtService.java](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/java/com/novapay/identity/service/JwtService.java).
3. **[HIGH] TOTP Replay & Missing Recovery Codes**: A valid 6-digit TOTP could be replayed within the 90-second window, and users had no recovery mechanism.
   - **Fix**: Added `last_used_bucket` replay protection and `mfa_recovery_codes` (SHA-256 hashed, CSPRNG, single-use) in [V4__security_hardening.sql](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/resources/db/migration/V4__security_hardening.sql), [TotpService.java](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/java/com/novapay/identity/service/TotpService.java), and [AuthService.java](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/java/com/novapay/identity/service/AuthService.java).
4. **[MEDIUM] Cookie-Endpoint CSRF Exposure**: `/auth/refresh` and `/auth/logout` accepted cookies without Origin/Referer verification.
   - **Fix**: Added [CookieOriginCsrfFilter.java](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/java/com/novapay/identity/security/CookieOriginCsrfFilter.java).
5. **[MEDIUM] Unbounded Pagination & Narrow Rate Limiting**: Endpoints accepted arbitrary `size` values and lacked rate limits on financial mutations and webhooks.
   - **Fix**: Clamped pagination (`1..100`) via `PageResponse.clampSize` and expanded [RateLimitingFilter.java](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/java/com/novapay/identity/security/RateLimitingFilter.java).
6. **[MEDIUM] Missing HTTP Security Headers & Actuator Protection**: Added CSP, HSTS, Referrer-Policy, Permissions-Policy, and restricted `/actuator/**` (except `/actuator/health`) to `ROLE_ADMIN` in [SecurityConfig.java](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/backend/src/main/java/com/novapay/identity/security/SecurityConfig.java).
7. **[MEDIUM] Frontend Cache Retention on Logout**: Cleared TanStack Query cache (`queryClient.clear()`) on logout in [AuthContext.tsx](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/frontend/src/app/AuthContext.tsx).
8. **[MEDIUM] Docker Compose Network Exposure & Privileges**: Bound Postgres, Redis, and Kafka ports to `127.0.0.1` and added `no-new-privileges:true`, `cap_drop: ALL`, and `read_only: true` on backend in [docker-compose.yml](file:///Users/mouuuryan/Desktop/Mobile%20Wallet%20with%20Multiple%20currency%20support/docker-compose.yml).
9. **[LOW/INFO] npm Audit Findings**: `npm audit` reported 9 advisories (`react-router-dom` 6.x, `zod` 3.x, `tinypool` devDependency) whose upstream fixes require breaking major upgrades (`react-router-dom@7`, `zod@4`, `vitest@4`). Documented for scheduled major-version upgrade.

---

## 4. Remaining Risks & Limitations
- Tests execute against H2 in PostgreSQL compatibility mode; full PostgreSQL + Redis + Kafka container integration should be validated in CI/staging.
- `npm audit` advisories requiring breaking major version bumps (`react-router-dom@7`, `zod@4`, `vitest@4`) remain open pending major-version migration.
- Live Razorpay Checkout and Fixer API calls require production/sandbox credentials not present in this environment.
