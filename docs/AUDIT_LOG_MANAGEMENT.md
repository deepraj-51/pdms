# Audit Log Management

Import [the 29 read-only requests](PDMS-Audit-Logs.postman_collection.json). Use fresh TPO_ADMIN, STUDENT and COMPANY_RECRUITER tokens from POST /api/v1/auth/login. Set adminToken, studentToken and recruiterToken locally without Bearer. Leave baseUrl at http://localhost:8080 and avoid environment overrides. Do not share credentials or export response bodies.

Run in order once. Request 1 captures the latest authenticated event and requires at least one. If none exists, perform a normal audited operation such as creating a test branch before restarting. Requests 2–8 check the captured detail, available filters and matching history. Requests 9–13 cover other actors and paging. Empty pages are valid. Requests 14–20 expect 400 or 404. Requests 21–29 expect 403 with non-admin JWTs and 401 without credentials.

## PostgreSQL checks

Run against the development database. Compare the first row from this query with request 1. Avoid concurrent writes while comparing. The displayed actor email comes from the current account.

```sql
SELECT a.id, a.user_id AS actor_id, u.email AS actor_email,
       a.action, a.entity_type, a.entity_id,
       a.created_at AT TIME ZONE 'Asia/Kolkata' AS local_time
FROM audit_logs a JOIN users u ON u.id = a.user_id
ORDER BY a.created_at DESC, a.id DESC LIMIT 1;
```

Use the captured auditId in place of 123 to check the history of that record.

```sql
SELECT a.id, a.user_id, a.action, a.created_at,
       a.details ? 'previous' AS has_previous,
       a.details ? 'updated' AS has_updated
FROM audit_logs a JOIN audit_logs selected
  ON a.entity_type=selected.entity_type AND a.entity_id=selected.entity_id
WHERE selected.id=123
ORDER BY a.created_at DESC, a.id DESC;
```

For optional write verification, use the existing company or recruiter endpoints to create a dedicated fixture and edit it twice with the same updated values. Filter by COMPANY or RECRUITER and its record ID. Expect a creation and one update. The recruiter ID is the profile ID. No historical events are backfilled.

## Contract

GET /api/v1/audit-logs accepts page (default 0), size (1–100, default 20), direction (asc or desc, default desc), search (literal actor email or action substring), actorId, actorType, action, entityType, entityId (requires entityType), fromDate and toDate (inclusive ISO dates in Asia/Kolkata). Equal timestamps use ID order. The actor performed the action. The entity is its target.

GET /api/v1/audit-logs/options returns recorded actions, recorded entity types and supported actor types. A known anonymous password recovery request and an automated offer expiration have no actor ID. Unrecognized events without an actor are UNKNOWN.

GET /api/v1/audit-logs/{id} returns a filtered snapshot. Only reviewed fields are shown. Free-text reasons, recruiter contact information and full website URLs are omitted. Company events include the host where available and indicate website changes. Account events have no credential data. No endpoint edits or deletes history.
