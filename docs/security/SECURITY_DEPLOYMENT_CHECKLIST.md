# NOVAPAY — Production Security Deployment Checklist

1. **Profile & Guardrails**
   - [ ] Set `SPRING_PROFILES_ACTIVE=prod` (activates `ProductionSafetyValidator`).
   - [ ] Confirm `RAZORPAY_SANDBOX_MODE=false` and `FIXER_ALLOW_DEV_FALLBACK=false`.
   - [ ] Confirm OpenAPI/Swagger UI is disabled (`novapay.docs.enabled=false`).

2. **Secrets & Cryptography**
   - [ ] Generate unique >= 32-char `JWT_SECRET` and `APP_ENCRYPTION_KEY` stored in AWS Secrets Manager / KMS (never in `.env` committed to git).
   - [ ] Configure `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, and `FIXER_API_KEY`.
   - [ ] Establish key-rotation schedule for JWT signing keys and AES-256 encryption keys.

3. **Transport, Cookies & CORS**
   - [ ] Terminate TLS 1.2+ / 1.3 at load balancer / Kong API Gateway.
   - [ ] Set `COOKIE_SECURE=true` and `COOKIE_SAME_SITE=Strict`.
   - [ ] Set `CORS_ALLOWED_ORIGINS` to exact production HTTPS origin(s) only (no `*`, no `localhost`).

4. **Database & Infrastructure**
   - [ ] Use separate least-privilege PostgreSQL roles for Flyway migrations vs runtime application queries.
   - [ ] Place PostgreSQL, Redis, and Kafka in private subnets with no public internet exposure.
   - [ ] Enable automated encrypted PostgreSQL backups and test point-in-time restore.
   - [ ] Enable `REDIS_ENABLED=true` for distributed rate limiting and FX rate caching.

5. **Monitoring & Incident Response**
   - [ ] Ship structured logs and `audit_logs` to centralized SIEM / CloudWatch.
   - [ ] Alert on `REFRESH_TOKEN_REUSE`, repeated `LOGIN` failures, `ADMIN_RECONCILIATION` discrepancies, and webhook signature failures.
