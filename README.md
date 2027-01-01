# PlaceFlow

**Campus placement management for students, recruiters and placement teams.**

PlaceFlow follows a hiring drive from academic verification to offer acceptance. Students can see why a drive is unavailable, recruiters can record results for assigned drives, and the placement office can trace decisions through the audit log.

[Run the demo](#run-the-demo) · [Portal tour](#portal-tour) · [Architecture](docs/ARCHITECTURE.md) · [Database diagram](docs/ARCHITECTURE.md#data-model) · [API guide](docs/API.md) · [Tests](#testing)

![Administrator dashboard showing placement rate, active drives, branch outcomes and offer status for synthetic records](docs/screenshots/dashboard.png)

## Run the demo

On Windows, start Docker Desktop with Linux containers and Compose v2. Use PowerShell with Git and OpenSSL installed. The launcher also checks Git for Windows’ default OpenSSL location. Docker builds Java and React inside containers. The first build needs internet access.

```powershell
git clone https://github.com/deepraj-51/pdms.git
cd pdms
.\scripts\placeflow.ps1 up
```

Open [https://localhost:8443](https://localhost:8443). The launcher generates a self-signed certificate. Check its fingerprint using the [local TLS instructions](docs/LOCAL_DEPLOYMENT.md#start) before accepting the localhost warning.

Use the **DEMO_PASSWORD** value from the generated `.env.placeflow/settings` file for any account below. Each installation gets its own password. Keep that file private.

| Sign in as | Demo email | Try this first |
| --- | --- | --- |
| Placement administrator | `admin@example.invalid` | Filter the dashboard by batch, then inspect a branch in Reports. |
| Student | `student9@example.invalid` | Open Placement drives, review eligibility and compare Cards with List. |
| Recruiter | `recruiter1@example.invalid` | Open an assigned drive and follow its applicants into selection rounds. |

Sign out before switching roles. Reloading clears the in-memory session. Stop the demo with `.\scripts\placeflow.ps1 stop`. Restarting preserves records. Plain `docker compose up` starts only the development database.

The [seed script](scripts/demo.sql) creates 40 student profiles, five recruiters and example hiring records. This loopback-only demo disables outbound mail and scheduled offer expiration. Deadlines depend on when the database was first seeded. Use synthetic data only.

## Portal tour

### Student · Find a suitable drive

Review the role, package and deadline before applying. The server rechecks eligibility at submission, so changes to a student's academic record or a drive's deadline take effect even if the page is still open.

![Student view of placement drive cards with eligibility and deadlines](docs/screenshots/opportunities.png)

### Recruiter · Follow assigned drives

Recruiters see their company’s assigned drives. They can review candidates and record round results. Students see results after publication.

![Recruiter dashboard in dark mode showing assigned drives and hiring activity](docs/screenshots/recruiter.png)

### Placement office · Compare outcomes

Administrators import students, verify academic records, manage companies and drives, and review offers. Reports distinguish placed students from issued offers and support filtered CSV exports.

![Branch analytics with placement counts and rates](docs/screenshots/reports.png)

## How it works

| Layer | Technology |
| --- | --- |
| Web client | React, TypeScript, Vite, Tailwind CSS, TanStack Query and Recharts |
| API | Java 21, Spring Boot 4.2, Spring Security and JWT |
| Data | PostgreSQL 17, Flyway, Spring Data JPA and JDBC |
| Delivery | Docker Compose, Nginx, local TLS and GitHub Actions |

```mermaid
flowchart LR
    Browser["React + TypeScript"] -->|HTTPS| Web["Nginx"]
    Web -->|"/api/v1"| API["Spring Boot · Java 21"]
    API -->|JPA and JDBC| DB[("PostgreSQL 17")]
    API -.->|When enabled| Mail["SMTP"]
```

The backend is a modular monolith. Spring Security checks identity and roles. Services enforce record ownership, recruiter assignments and lifecycle transitions. Flyway manages schema changes. The [architecture guide](docs/ARCHITECTURE.md) describes transaction boundaries and relationships.

| Engineering decision | Example |
| --- | --- |
| [Explainable eligibility](src/main/java/com/pdms/eligibility/domain/EligibilityEngine.java) | When the optional 2N−1 rule applies, a highest qualifying offer of ₹6 lakh per year sets a strict threshold of ₹11 lakh. An offer of exactly ₹11 lakh fails that check. Internships are exempt. |
| [Independent CSV transactions](src/test/java/com/pdms/student/service/StudentImportRowServiceTest.java) | A failed profile rolls back its account creation. Other valid rows can still commit. |
| [Account security](docs/PASSWORD_ACCOUNT_MANAGEMENT.md) | Password and account status changes invalidate existing sessions. |
| [Audit history](docs/AUDIT_LOG_MANAGEMENT.md) | Administrators can distinguish who acted from which record changed. |
| [Transactional outbox](docs/ARCHITECTURE.md#consistency-boundaries) | Business changes and pending notifications commit together. A worker handles delivery when enabled. |

## Testing

The latest full regression run passed **564 tests** across both applications. Counts describe that run and can change as tests are added.

| Suite | Passed | Coverage |
| --- | ---: | --- |
| [Spring Boot](src/test/java/com/pdms/) | 379 | PostgreSQL transactions, concurrency, role checks, business rules and API contracts |
| [React and Vitest](frontend/src/) | 185 | Routing, forms, UI state, API integration and access boundaries |

Run `.\scripts\placeflow.ps1 verify` with Node 22.12+ and the demo running to check TLS, static assets, all three dashboards and authorization. This smoke test is separate from the regression suite. See [development and test commands](docs/DEVELOPMENT.md) and the [CI workflow](.github/workflows/ci.yml).

## Project guide

- [Local deployment, backups and restore checks](docs/LOCAL_DEPLOYMENT.md)
- [Backend development and Swagger UI](docs/DEVELOPMENT.md) · [Frontend development](frontend/README.md)
- [API examples and Postman collections](docs/API.md) · [React integration contract](docs/FRONTEND_INTEGRATION.md)
- [Backend hardening](docs/BACKEND_HARDENING.md) · [Standalone backend demo](docs/DEMO.md)
