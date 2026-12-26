# Backend architecture

One Spring Boot application owns a PostgreSQL schema. Packages under com.pdms group controllers, DTOs, services and repositories by business responsibility. Spring MVC binds requests and validates DTOs. Method security checks roles. Services enforce ownership, assignment and lifecycle rules inside transactions. JPA handles entity changes and JDBC supports reporting and targeted SQL. Controllers return DTOs with open-in-view disabled.

```mermaid
flowchart LR
  Client --> Security[JWT and account state]
  Security --> Controller[Validation and role checks]
  Controller --> Service[Transactional business rules]
  Service --> Repository[JPA and JDBC]
  Repository --> DB[(PostgreSQL)]
  DB --> Worker[Notification worker]
  Worker --> SMTP
```

## Data model

[Flyway migrations](../src/main/resources/db/migration/) define the constraints. Apply new migrations for future schema changes. Arrows below show the primary relationships. Administrator references and timestamps are omitted for clarity.

```mermaid
erDiagram
  users ||--o| students : owns
  users ||--o| recruiter_profiles : owns
  users ||--o{ invitation_tokens : receives
  users ||--o{ password_reset_tokens : requests
  branches ||--o{ students : groups
  companies ||--o{ recruiter_profiles : employs
  companies ||--o{ drives : runs
  drives ||--o{ drive_branches : permits
  branches ||--o{ drive_branches : qualifies
  drives ||--o{ drive_recruiters : assigns
  recruiter_profiles ||--o{ drive_recruiters : manages
  students ||--o{ applications : submits
  drives ||--o{ applications : receives
  drives ||--o{ rounds : orders
  rounds ||--o{ round_candidates : includes
  applications ||--o{ round_candidates : enters
  round_candidates ||--o| round_results : receives
  applications ||--o| offers : yields
  users ||--o{ notifications : receives
  users o|--o{ audit_logs : acts
```

## Consistency boundaries

- Account identity, profile linkage, password setup, activation and academic verification are independent. A computed Hibernate formula reads profile existence through unique user_id keys. Admin student queries fetch the account and branch in the same entity graph.
- CSV student import commits each valid account/profile pair independently. One row can fail without leaving an orphan account or rolling back other rows.
- A changed academic record resets verification. Verification and its audit event commit together. Drive eligibility checks verification, deadline, branch, batch, CGPA, backlogs and the configured package rule. The application transaction rechecks eligibility.
- The database enforces one application per student and drive, company-consistent recruiter assignments and one offer per application. Round candidates preserve attendance history when application status changes.
- Business notifications use a transactional outbox. SMTP delivery happens separately and can retry. Treat an accepted business request and successful delivery as separate events. Invitations and password recovery have separate token flows.
- Account status and password changes invalidate existing JWTs. Secrets and raw tokens must stay out of DTOs, audit details and logs. The local Swagger guide covers the public authentication flows and protected operations.
