# PDMS backend operations

## Profiles

Run commands from the project root with Java 21. Without an explicit profile the application uses local development settings. Only the local profile imports the ignored `.env` file and permits the bootstrap administrator. Leave both bootstrap fields empty once an administrator exists. Never commit the local files or paste secrets into tickets.

```powershell
docker compose up -d postgres
.\mvnw.cmd spring-boot:run
```

For deployment, select `SPRING_PROFILES_ACTIVE=prod` explicitly in the deployment environment. Never combine prod with local or test. Supply DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET and CORS_ALLOWED_ORIGINS through the deployment environment or a secret store. Use a dedicated application database and a randomly generated, Base64-encoded signing key of at least 32 decoded bytes. Administrator provisioning in production is a separate operational step. The local initializer is disabled there.

Use an exact comma-separated list of HTTPS frontend origins without paths. The default local origin is `http://localhost:5173`. Browsers can send bearer tokens in Authorization. Cookie credentials are disabled. Revisit CSRF protection before adding cookie authentication. Terminate HTTPS at the deployment edge, prevent public access to the backend port and only trust forwarded client addresses from configured infrastructure. A proxy must enforce its own request and body limits. The application uses the servlet remote address and does not parse forwarded headers.

Set SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD and SMTP_FROM for authenticated STARTTLS. INVITATION_SETUP_URL is an optional HTTPS page URL without a query or fragment. In production the enabled notification worker requires mail settings. APPLICATION_EMAIL_ENABLED=false pauses queued delivery. Pending messages remain in PostgreSQL and resume when enabled. This flag does not turn off direct invitation delivery. Invitations require working SMTP.

## Tests

On a new local installation with the existing Docker service running, run the setup script once. Skip setup if the dedicated database and ignored credentials already exist.

```powershell
.\scripts\setup-test-db.ps1
.\mvnw.cmd test
.\mvnw.cmd "-Dtest.timezone=UTC" test
```

The script creates the non-superuser pdms_test_user and database pdms_test in pdms-postgres. It writes generated TEST_DB_PASSWORD and TEST_JWT_SECRET to ignored `.env.test`. It never drops, resets or replaces an existing database. If provisioning is interrupted, check the database, role and local credentials before trying again. For CI, provide the same test variables and provision the same isolated database at localhost port 5433. Do not use production secrets in test jobs.

The test classpath selects the test profile. TestDatabaseGuard checks active profiles and datasource settings before Flyway starts. Spring integration tests run the real PostgreSQL migrations. Workers and bootstrap are disabled. Mock email tests provide isolated settings. HTTP and concurrency tests clean up committed fixtures. The application clock uses instants for deadlines. Calendar dates and reporting months use Asia/Kolkata. The Maven test timezone defaults to Asia/Kolkata and can be overridden as shown above.

## Access and errors

JWTs use the existing 15-minute lifetime. A signed bearer token is checked against an active account with exactly its current PDMS role. Missing, malformed or expired credentials return 401. A disabled, removed or role-mismatched account returns 403. After a role change, sign in again. These checks do not implement logout revocation or token rotation.

The application assigns X-Request-ID and logs the matched route template, method, status and elapsed milliseconds. Match the ID with the requestId field on problem responses or the production JSON log. Avoid logging bodies, query parameters, Authorization headers and raw exception messages. For a failed worker, inspect the exception class and relevant queue state. A problem response cannot replace a partially transmitted CSV file. Re-download a truncated export.

## Limits and operations

| Setting | Default |
|---|---|
| LOGIN_PER_MINUTE | 10 attempts per IP |
| SETUP_PER_MINUTE | 5 attempts per IP |
| INVITATIONS_PER_MINUTE | 5 per administrator and target |
| MULTIPART_MAX_FILE_SIZE / MULTIPART_MAX_REQUEST_SIZE | 1 MB / 2 MB |
| STUDENT_IMPORT_MAX_ROWS | 1000 |
| DB_POOL_MAX / DB_POOL_MIN_IDLE | 10 / 1 |
| DB_CONNECT_TIMEOUT_MS / DB_IDLE_TIMEOUT_MS / DB_MAX_LIFETIME_MS | 10000 / 600000 / 1800000 |
| EMAIL_POLL_MS / EMAIL_BATCH_SIZE | 10000 / 20 |
| OFFER_POLL_MS / OFFER_BATCH_SIZE | 30000 / 100 |

The application counts successful and unsuccessful attempts. Each fixed window starts with the first request. A 429 response contains Retry-After in seconds. Each endpoint tracks up to 10,000 keys in memory. A full tracker blocks new keys until space is available. Restarts reset counters. These limits are per process and shared by clients behind the same address. Use a trusted edge or shared limiter when scaling out.

The two workers share a two-thread scheduler. OFFER_EXPIRATION_ENABLED controls offer expiry processing. A response deadline is still enforced on write even between polling cycles. Email retries retain the existing bounded backoff and lease recovery. SMTP acceptance and database acknowledgement are separate operations, so duplicate delivery remains possible after a crash.

Public GET probes at `/actuator/health`, `/actuator/health/liveness` and `/actuator/health/readiness` expose status without component details. Readiness includes database connectivity. SMTP is excluded. Restrict management network access in deployment. TPO_ADMIN can request `/actuator/info` and `/actuator/metrics`. The following metrics help diagnose issues.

- `/actuator/metrics/pdms.notifications?tag=status:PENDING` and `?tag=status:FAILED`
- `/actuator/metrics/pdms.offers.overdue`
- `/actuator/metrics/http.server.requests`, `/actuator/metrics/jvm.memory.used` and `/actuator/metrics/hikaricp.connections.active`

Queue gauges execute count queries when sampled. Check a rising backlog against the worker flags, SMTP settings and database availability. Avoid frequent polling on large tables. Review query plans under representative load before changing pool sizes or indexes.

## Manual checks

Import `docs/PDMS-Hardening.postman_collection.json`. The collection baseUrl is the server root without /api/v1. Avoid a conflicting environment override. Obtain three fresh JWTs from POST /api/v1/auth/login and set the local adminToken, studentToken and recruiterToken values without Bearer. Wait 60 seconds after authentication before a run with default limits.

Run all 45 requests in order at the normal local runner speed, without long delays. The final groups submit empty bodies to validation endpoints and use a nonexistent invitation target. They fill local quotas without using a real password or issuing an invitation. Configured SMTP is assumed for the invitation target check. A disabled SMTP configuration returns 503 before looking up the target. Recheck a login validation request after Retry-After to confirm recovery. The invalid token, authorization, media type and rate-limit requests intentionally expect HTTP errors.

Use the isolated automated suite for account deactivation, role changes, expiration, oversized multipart bodies and database failure handling. Do not disable real users or interrupt the working database for a manual test.
