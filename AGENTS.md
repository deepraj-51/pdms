# AGENTS.md — Placement Drive Management System

## Mission
Continue the existing Placement Drive Management System (PDMS) as a learning project and a serious portfolio/resume project. The developer must understand the implementation, not merely receive generated code.

## Source of truth
- The existing repository is the source of truth.
- Inspect before changing anything.
- Preserve the current implementation and its history.
- Do not recreate the project or replace working code with a fresh scaffold.
- Do not assume this instruction file or a previous AI conversation is more authoritative than the code and migrations currently in the repository.

## Confirmed project baseline
- Java package root: `com.pdms`
- Java version: 21
- Build: Maven
- Spring Boot parent version in the supplied project archive: 4.2.0
- Database: PostgreSQL
- Persistence: Spring Data JPA / Hibernate
- Schema migrations: Flyway
- Authentication: Spring Security and JWT
- Architecture: modular monolith
- API base prefix: `/api/v1`
- Frontend: not started; backend is the current focus.

## Existing source files observed in the supplied archive
- Application entry point: `PlacementDriveManagementSystemApplication`
- Auth: `AuthController`, `AuthService`, `JwtService`, `AuthenticationConfig`, `SecurityConfig`, `JwtConfig`, `PasswordConfig`, `CustomUserDetailsService`, `BootstrapAdminInitializer`
- User: `User`, `Role`, `UserRepository`, `UserService`, `UserController`, `CreateUserRequest`, `UserResponse`
- Branch: `Branch`
- Student: `Student`, `StudentRepository`, `StudentService`, `StudentController`, `StudentResponse`
- Common: `CurrentUserService`, `MethodSecurityConfig`, `GlobalExceptionHandler`, `ConflictException`, `ResourceNotFoundException`
- Initial migration: `V1__initial_schema.sql`

This inventory describes files observed in the supplied archive, not a guarantee that every class is complete or correct. Re-inspect the current repository before relying on it.

## Architecture and coding rules
1. Preserve the `com.pdms` package root and existing package layout.
2. Keep the modular-monolith architecture. Do not introduce microservices.
3. Controllers should be thin; business rules belong in services.
4. Use DTOs for API input/output. Do not expose JPA entities directly.
5. Follow the existing dependency-injection and coding style; prefer constructor injection for new code.
6. Use validation and consistent exception handling.
7. Use PostgreSQL and Flyway for schema evolution.
8. Never edit an already-applied Flyway migration. Add a new migration for schema changes.
9. Do not silently change API paths, security rules, role names, or existing behavior.
10. Do not add dependencies or change framework versions without explaining the reason and asking for approval.
11. Never hardcode credentials, tokens, or secrets. Never print secret values in reports.
12. Keep `.env` out of Git. Keep `.env.example` limited to placeholders.
13. Do not add the React frontend until the backend milestone is explicitly completed.

## Learning-first collaboration
For each feature:
1. Explain the business requirement.
2. Inspect the existing implementation and relevant database schema.
3. Explain the request flow, affected classes, and design choices.
4. Propose a small implementation plan and wait for approval.
5. Implement one logical change at a time.
6. Explain important annotations, methods, and trade-offs.
7. Run relevant tests/build checks and report exact commands and outcomes.
8. Explain failures and root causes; do not hide or work around them blindly.
9. Summarize changed files and suggest a meaningful Git commit.

Do not make broad changes merely to satisfy a prompt. Ask before destructive changes, renames, package restructuring, migration rewrites, or security changes.

## First task for Codex
Perform a read-only audit of the current repository:
- Inspect the complete current folder/package structure.
- Read `pom.xml`, application configuration, Docker Compose, `.gitignore`, and Flyway migrations.
- Inspect all existing auth, user, branch, student, and common classes.
- Inspect tests and determine what coverage exists.
- Determine whether the working tree has uncommitted changes.
- Identify secrets safely without displaying their values; report only file names and remediation steps.
- Do not edit, create, delete, rename, format, or generate any files during this audit.

Return:
1. Actual architecture and folder structure.
2. Existing classes and responsibilities.
3. Database tables, constraints, and relationships from migrations.
4. Existing endpoints and security/role behavior.
5. What is complete, partial, missing, or unverified.
6. Build/test status, with exact commands and results (do not claim tests passed unless run).
7. The smallest sensible next Student Module task.
8. Questions or risks that need the developer's decision.

Stop after the audit and wait for the developer's approval.
