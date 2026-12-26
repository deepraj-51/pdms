# Password and account management

## Local verification

Import [PDMS Accounts](PDMS-Accounts.postman_collection.json). Run requests manually in order against http://localhost:8080. This collection sends real mail and changes the test student's password twice. It temporarily disables that student's account. Use a dedicated local student whose inbox you control. Keep a separate working admin login. Do not run on a shared or production account.

1. Use a private local Postman environment. Keep values unshared, avoid logging bodies and clear secrets and history after testing. Leave baseUrl at its collection default. Use the existing login request to get a fresh administrator accessToken. JWTs issued before V7 are invalid.
2. Set adminToken without Bearer, studentEmail, currentPassword, resetPassword and finalPassword. Choose three distinct passwords. New passwords need at least 12 characters and at most 72 UTF-8 bytes. Scripts fill IDs and tokens. Use the environment selected when you started.
3. Send requests 1–9. Verify the student's returned ID and email. Registration and recovery are separate. Students without a password need an invitation. Both public recovery responses must be identical. Stop if an identity check fails.
4. Wait for the email. Copy only the code or the text after #token= into resetToken in the same local environment. A new successful issuance invalidates earlier codes. Do not rerun request 1 while waiting.
5. Send 10–20. Request 11 sets resetPassword. Request 18 sets finalPassword. Verify that the second use of a token fails and that previous sessions now receive 401. Check for two password change notifications. If interrupted, sign in with the last successfully set password.
6. Send 21–31. Requests 24 and 25 disable the student twice. Existing access receives 403 while inactive. Request 28 restores access. If interrupted during suspension, refresh adminToken if necessary and run 28 for the verified student ID. The original JWT remains invalid after reactivation. Request 30 signs in again with finalPassword.
7. Use the read-only queries below in the development database. Replace 123 with the student's ID and inspect the events for this run. A normal run adds five events, including only one deactivation. The version advances four times. Leave the test account active and retain its final password securely.

```sql
SELECT id, role, is_active, password_set_at, token_version
FROM users WHERE id = 123;

SELECT id, created_at, expires_at, used_at, revoked_at, octet_length(token_hash) AS digest_bytes
FROM password_reset_tokens WHERE user_id = 123 ORDER BY id DESC;

SELECT action, user_id AS actor_id, entity_id AS affected_id, created_at
FROM audit_logs WHERE entity_type = 'USER' AND entity_id = 123 ORDER BY id DESC LIMIT 5;
```

Expected order from oldest to newest is PASSWORD_RESET_REQUESTED (anonymous actor), PASSWORD_RESET_COMPLETED, PASSWORD_CHANGED, ACCOUNT_DEACTIVATED and ACCOUNT_ACTIVATED. The last two actor IDs should match the administrator. The digest is 32 bytes. Successful redemption sets used_at.

## Configuration and limits

Use the existing SMTP_HOST, SMTP_USERNAME, SMTP_PASSWORD and SMTP_FROM settings. PASSWORD_RESET_LIFETIME defaults to 15m. Leave PASSWORD_RESET_URL empty for a one-time code while testing without React. A configured plain HTTPS page URL receives the token in a fragment. Never log or persist the raw token. The future client should clear the fragment immediately and submit the token in the POST body.

Each public password endpoint allows five attempts per IP per minute. Change password allows five per account per minute. These counters are per server instance. A 429 response includes Retry-After. PostgreSQL separately limits issuance to three per account per rolling 15 minutes, including used and revoked tokens. Suppressed requests still return 202. The same generic response applies to unknown, inactive and unconfigured accounts.

Recovery requests and password notifications use a bounded in-memory mail queue. They do not persist raw secrets or retry automatically. A process restart, missing SMTP configuration, saturated queue or mail failure can prevent delivery. Check sanitized server logs, then request a new code within quota. A failed notification never rolls back a committed password change.

GET /api/v1/users supports search (email substring), role, active, passwordConfigured, page, size (1–100), sortBy (id, email, role, active, createdAt) and direction (asc or desc). The default page is 0 with 20 users ordered by ID. PUT /api/v1/users/{id}/status accepts a boolean active field. Only TPO_ADMIN can use these routes.
