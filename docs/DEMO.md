# Isolated backend demo

Use Docker, JDK 21 and PowerShell from the repository root. Port 5434 and HTTP port 8081 bind to loopback. The demo profile uses .env.demo, disables email delivery and pauses automatic offer expiration. Keep other profiles and external Spring overrides unset. Swagger is available separately on the local profile.

1. Run `.\scripts\setup-demo.ps1` once. This generates private credentials in ignored .env.demo and starts pdms-demo-postgres. For subsequent sessions run `docker start pdms-demo-postgres`.
2. Run `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"`. Wait for [readiness](http://127.0.0.1:8081/actuator/health/readiness).
3. In another PowerShell terminal run `.\scripts\seed-demo.ps1`. The transaction checks the database and user, requires empty primary tables and records DEMO_SEEDED. Repeating it preserves changes. Only this database uses PostgreSQL's bundled pgcrypto extension to hash the generated demo login password.
4. Run `.\scripts\verify-demo.ps1` on the initial dataset. The script checks logins, dashboard responses and profile filters. Avoid rapid repeats because login requests are rate limited.

Use POST http://127.0.0.1:8081/api/v1/auth/login with email and the shared DEMO_PASSWORD from .env.demo. Use these synthetic accounts only on your own machine.

| Email | Walkthrough |
| --- | --- |
| admin@example.invalid | Review profiles, drives, analytics and audit history |
| recruiter1@example.invalid | Review company assignments and candidates |
| student1@example.invalid | Review an accepted offer and eligibility |
| student9@example.invalid | Review a pending offer during its seven-day response window |
| student40@example.invalid | Check an unverified profile |

The initial dataset has 5 branches, 40 students, 8 companies, 5 recruiters, 13 drives, 80 applications, 12 rounds and 15 offers. pending@example.invalid is deliberately missing a profile and password. Dates are relative to first seed. Demo inserts bypass service workflows and create a single seed audit event. Use the API to generate further history.

Stop the backend with Ctrl+C and run `docker stop pdms-demo-postgres`. Keep .env.demo private for subsequent sessions.
