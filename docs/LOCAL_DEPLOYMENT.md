# PlaceFlow local deployment

This is a local portfolio demonstration using synthetic records. It runs the Spring production profile with public documentation disabled. It does not configure public DNS, a trusted certificate, real mail, off-site backups or high availability. Use synthetic identities only. No cloud account is needed.

## Start

Install Docker with Compose v2 and start the Linux engine. Use PowerShell from the repository root, with OpenSSL on PATH or Git for Windows installed in its default directory. Node 22.12+ is used for verification. Allow outbound access on the first build for container images, Maven and npm. The images build Java and React from source.

```powershell
.\scripts\placeflow.ps1 up
.\scripts\placeflow.ps1 status
.\scripts\placeflow.ps1 verify
```

Open [PlaceFlow](https://localhost:8443). Use exactly this hostname and port. The browser will warn about the self-signed certificate. Compare its SHA-256 fingerprint with the local certificate before proceeding for this localhost site only. No system-wide trust changes are needed. The verification script trusts this certificate for its requests only.

```powershell
openssl x509 -in .env.placeflow/tls/localhost.crt -noout -fingerprint -sha256
```

Use the OpenSSL executable under Git's usr/bin directory if it isn't on PATH. Certificates last 90 days. For renewal, stop the stack, keep the original settings and backups, archive the tls directory privately, then start again.

Open the ignored file `.env.placeflow/settings` privately and use only its DEMO_PASSWORD value with these synthetic accounts. Do not share the file, terminal output containing secrets, rendered Compose configuration or database dumps.

| Role | Email | Check |
| --- | --- | --- |
| Placement office | admin@example.invalid | Filter students and open the activity feed |
| Student | student9@example.invalid | Compare cards and list, then review a drive |
| Recruiter | recruiter1@example.invalid | Review assigned drives and applicants |

Use separate browser profiles or sign out between roles. Reloading loses the in-memory session. Email delivery and scheduled offer expiration are disabled for this repeatable demo. Avoid invitations and password recovery. The seed runs after Flyway and skips a previously seeded database. Deadlines are relative to first seeding and can become stale.

## Architecture

Only Nginx publishes a host port, bound to IPv4 loopback. It serves the production SPA, forwards /api/ requests to Spring Boot, and replaces forwarded host and protocol information. Keep the backend private because it trusts proxy headers. The browser uses the same origin for assets and API calls. The rate limiter sees the local proxy client address, so repeated logins can share a limit. Wait a minute before retrying after a 429.

The database service initializes a dedicated non-superuser owner on an empty volume. The separate Compose project uses placeflow-local_records and leaves development and test databases alone. Keep the ignored settings with this volume. Regenerating passwords alone cannot change an existing PostgreSQL role. Docker administrators can inspect container environment values. Use a protected user account.

## Operations

```powershell
.\scripts\placeflow.ps1 backup
.\scripts\placeflow.ps1 restore-check
.\scripts\placeflow.ps1 stop
.\scripts\placeflow.ps1 up
```

Backup creates a custom PostgreSQL dump under .env.placeflow. The restore check uses the newest dump in a uniquely named scratch database and drops only that scratch database. It does not replace live data. These local copies share the host's failure domain. Keep separate encrypted copies if data matters. Stop preserves the volume. Avoid down -v.

For startup issues inspect the service state and logs locally. Do not paste unredacted logs into public issues.

```powershell
docker compose -p placeflow-local --env-file .env.placeflow/settings -f docker-compose.prod.yml logs --tail 60 api web
docker stats --no-stream
```

Before updating, take and test a backup and record the working revision. For application rollback, build the previous revision in a separate checkout using the same project name and private configuration only if the database schema remains compatible. For incompatible migrations, restore the backup into a separate database and verify before switching. Do not rewrite applied migrations.

## Verification and CI

The local smoke test checks certificate validation, static assets, client routing, access boundaries, the three dashboards and a small batch of concurrent roster reads. It is a functional check, not a capacity guarantee. Login attempts count against the configured limits.

The GitHub workflow uses standard Linux runners for public repositories only. It provisions isolated test credentials, runs both suites, builds images and exercises the local deployment. It never publishes images or deploys to a remote server. For private repositories use the local commands. No workflow is triggered until the file is pushed to GitHub.
