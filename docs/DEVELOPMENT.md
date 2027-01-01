# Development and regression tests

For the prepopulated full application, follow [Local deployment](LOCAL_DEPLOYMENT.md). These commands run the backend on port 8080 with a separate development database. They do not provision the Docker portfolio demo.

## Run locally

Install JDK 21 and Docker with Compose. Run these PowerShell commands from the repository root. For a populated, isolated walkthrough, use the [demo guide](DEMO.md) instead.

1. On a new checkout run `Copy-Item .env.example .env`. Preserve an existing file. Set DB_USERNAME and DB_PASSWORD for the local container. Set DB_URL to `jdbc:postgresql://localhost:5433/pdms`. Docker uses these credentials when initializing its volume.
2. Generate a random Base64 JWT_SECRET of at least 32 decoded bytes. For example, use a password manager or `openssl rand -base64 48` privately. Set BOOTSTRAP_ADMIN_EMAIL and a unique BOOTSTRAP_ADMIN_PASSWORD of 12–72 ASCII characters for first startup. Keep all secrets outside Git.
3. Run `docker compose up -d` and then `docker exec pdms-postgres pg_isready -d pdms`. Wait until PostgreSQL accepts connections.
4. Run `.\mvnw.cmd spring-boot:run`. The default local profile imports .env. Flyway applies migrations and Hibernate validates the schema. Check [readiness](http://localhost:8080/actuator/health/readiness). Remove the two bootstrap values after the first admin is created.
5. Open [Swagger UI](http://localhost:8080/swagger-ui/index.html). Use POST /api/v1/auth/login and paste only accessToken into Authorize. See [browser checks](SWAGGER_VERIFICATION.md) and the [Postman collections](API.md#postman-collections).
6. To deliver invitations and password recovery mail, configure SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD and SMTP_FROM for authenticated STARTTLS. Optional HTTPS page URLs receive the token in the fragment. Leave SMTP blank for local work without delivery. Set APPLICATION_EMAIL_ENABLED=false to pause the outbox worker.

Start the [React development server](../frontend/README.md) in a second terminal. Its default API URL targets this backend. Open [the client](http://localhost:5173) to sign in.

Stop the server with Ctrl+C. Use `docker compose stop` to retain local data.

## Regression tests

With the local container running, provision a separate PostgreSQL database once using `.\scripts\setup-test-db.ps1`. This creates pdms_test and an ignored .env.test. Skip provisioning if already configured. Never use development credentials as a substitute for test credentials.

```powershell
.\mvnw.cmd "-Duser.timezone=Asia/Kolkata" clean verify
```

The suite exercises Spring MVC, authentication, transactions, concurrent requests, email boundaries, reports and OpenAPI contracts. Inspect target/surefire-reports for failures. To repeat a single class, run `.\mvnw.cmd "-Dtest=AccountManagementTest" test`.


## Frontend verification

In a fresh terminal at the repository root, use Node 22.12+ on the 22.x line or Node 24+.

```powershell
cd frontend
npm.cmd ci
npm.cmd test -- --maxWorkers=1
npm.cmd run build
```

The frontend tests use a browser-like test environment with controlled API responses. The [deployment smoke test](../scripts/verify-local.mjs) exercises real HTTPS and database-backed requests. It requires the full Docker demo, rather than the development server.
