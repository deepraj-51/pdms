# Codex Handover — Placement Drive Management System

## Why this handover exists
This repository is an ongoing project. Continue the existing codebase; do not create a replacement project. The developer is learning backend engineering through implementation and must understand each important change.

## Confirmed project decisions
- Project: Placement Drive Management System for a college Training and Placement Office.
- Architecture: modular monolith, not microservices.
- Backend: Java 21, Spring Boot (the supplied archive's `pom.xml` specifies 4.2.0), Maven.
- Database: PostgreSQL.
- Persistence: Spring Data JPA / Hibernate.
- Migrations: Flyway.
- Security: Spring Security + JWT.
- API prefix: `/api/v1`.
- Frontend: intentionally not started; build it after the backend is complete and verified.
- Java package root in the supplied archive: `com.pdms`.

## Current observed backend baseline
The supplied archive contains these implementation areas:
- Authentication and JWT classes under `com.pdms.auth`.
- User entity, role, repository, service, controller, and DTOs under `com.pdms.user`.
- Branch entity under `com.pdms.branch`.
- Student entity, repository, service, controller, and response DTO under `com.pdms.student`.
- Shared security and exception-handling classes under `com.pdms.common`.
- Flyway migration `V1__initial_schema.sql`.

The prior development conversation indicates JWT login and Spring Security were working, the student/branch work had begun, and a student endpoint had been tested. Treat these as reported history, not proof: verify the current code and run checks before relying on them.

## Product scope from the project guide
Roles:
- `STUDENT`: view own profile and eligible drives, apply/withdraw, track application status.
- `TPO_ADMIN`: import/verify students, manage companies and drives, rounds, results, offers, and reports.
- `TPO_VOLUNTEER`: proposed limited role; confirm scope before implementing.

Core features:
- Role-based login.
- Student CSV import and per-row error reporting.
- TPO verification of academic details.
- Company and drive management.
- Eligibility checks with reasons.
- Apply/withdraw before deadline.
- Round-wise results.
- Offer recording.
- Email notifications.
- Applicant export and audit log.

Eligibility rules in the guide:
- Student must be verified.
- Drive must be OPEN and deadline not passed.
- Branch and batch must match.
- CGPA must meet minimum; backlogs must be within limit.
- 2n−1 rule: `n` is the student's highest non-internship package offered, in LPA; declined offers count; internship-only offers do not count as placed; new package must be strictly greater than `2n−1`; no counted offer means pass.
- One application per student per drive.
- Recheck eligibility when listing and applying.
- Students cannot edit verified academic details.
- Admin changes are logged; eligibility override policy remains an open question.
- Email failure must not undo an application.

Build plan:
1. Setup, migrations, login, students, companies.
2. Eligibility, applications, rounds, offers, email, CI.
3. Frontend polish, audit log, export, deployment, pilot.
4. Load testing, then performance improvements only when justified.

## Important security cleanup
The supplied ZIP included a `.env` file. Before pushing or sharing the repository:
- Ensure `.env` is excluded by `.gitignore`.
- Do not commit or upload real credentials.
- Keep `.env.example` placeholders only.
- Remove unsafe hardcoded credential fallbacks from configuration where applicable.
- Rotate any credential that may already have been exposed.
- Do not include secret values in Codex audit output.

## Required working style
This is a learning project. For every feature, teach the developer:
- What business problem is being solved.
- Why the design is appropriate.
- Which classes and database objects are involved.
- How the request flows through controller, service, repository, and database.
- What the key annotations and methods do.
- How to test the feature and interpret failures.
- What trade-offs and interview-relevant points matter.

Use Codex as a coding assistant, not an autonomous project generator. Make small, reviewable changes. Explain the plan and wait for approval before implementation. Do not proceed to unrelated work until the current feature is verified.

## Backend hardening handover

See [backend operations](BACKEND_HARDENING.md) for environment variables, test provisioning, worker settings, rate limits, management probes and manual verification. Development uses the local profile by default. Deploy with the explicit prod profile. Maven integration tests require the separate pdms_test database and test-only credentials. Do not redirect them to development. The hardening Postman collection uses the server root as baseUrl.

## First Codex instruction
Read `AGENTS.md` and this handover document. Then perform the read-only audit specified in `AGENTS.md`. Do not modify any files. Stop and wait for approval after presenting the audit.
