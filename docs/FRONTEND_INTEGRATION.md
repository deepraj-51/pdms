# React integration contract

The [full Docker demo](LOCAL_DEPLOYMENT.md) serves both React and the API on `https://localhost:8443`. Its API prefix is `/api/v1`. The HTTP ports and cross-origin instructions below apply to separate development servers.

Use http://localhost:8080/api/v1 locally and http://127.0.0.1:8081/api/v1 for the separate demo. Configure the client through a public base URL only. The allowed local browser origin is http://localhost:5173. The local [OpenAPI document](http://localhost:8080/v3/api-docs) defines request fields, enums, status codes and paths. The paths below are relative to /api/v1.

## Session and routing

1. POST /auth/login with email and password. Read accessToken, tokenType, expiresIn (900 seconds), role and email. Send Authorization: Bearer followed by a space and the token. Keep it in memory, clear it on logout and request a fresh login after expiry. There is no refresh endpoint.
2. GET /users/me returns account id, email, role, active, profileConfigured and createdAt. If a student or recruiter has no linked profile, display a pending-profile screen with instructions to contact the placement office. Never infer a profile ID from an account ID.
3. Select the dashboard by role. The backend enforces permissions and recruiter assignments even if UI controls are hidden.

| Role | Dashboard | Profile |
| --- | --- | --- |
| TPO_ADMIN | GET /dashboard/admin | GET /users/me |
| STUDENT | GET /dashboard/student | GET /students/me |
| COMPANY_RECRUITER | GET /dashboard/recruiter | GET /recruiters/me |

TPO_VOLUNTEER remains reserved. Show an unsupported-role screen for an existing volunteer. Creation and onboarding are disabled.

## Admin onboarding

1. Search GET /users?role=STUDENT&active=true&profileConfigured=false or use COMPANY_RECRUITER. Reuse an existing identity only after checking the email. For a new account POST /users with email and role.
2. Send the account id as userId to POST /students or POST /recruiters. CSV student import creates both records per successful row. Administrators require no separate profile. A linked student may still be academically unverified.
3. GET /users supports independent active, passwordConfigured and profileConfigured filters. Admin student responses expose id (profile), userId (account), email, active and passwordConfigured alongside academic fields. GET /students/me keeps its academic response. Use the account ID for status and invitation actions.
4. POST /auth/invitations/{userId} only for active, profile-ready accounts without a password. A new invitation supersedes the previous one. For configured accounts use password recovery. Do not send setup messages automatically on a list refresh.
5. POST /auth/setup-password consumes the invitation. POST /auth/forgot-password and POST /auth/reset-password use separate recovery codes. For configured HTTPS links read #token= locally and remove the fragment from browser history immediately. Never log tokens. A changed password or account status invalidates prior sessions.

## Lists, failures and files

- Send page=0 for the first page. Account searches default to size=20 (maximum 100), sortBy=id and direction=asc. Read content, page, size, totalElements, totalPages and last. Reset page on search or filter changes. Omit unused parameters.
- Treat 400 as invalid input, 401 as authentication failure, 403 as forbidden or inactive, 404 as missing, 409 as a state conflict and 429 as throttling. Respect Retry-After. For ProblemDetail read detail and optional errors, reasons and requestId. Security responses may have no body. Keep X-Request-ID for support.
- POST /students/import and /rounds/{id}/results/import use FormData with a file part. Let the browser set the multipart boundary. Inspect row errors even for successful HTTP responses. Default upload limits are 1 MB per file and 2 MB per request. Student import accepts up to 1,000 data rows.
- Download CSV via an authenticated fetch, check the status and content type before saving a Blob, use Content-Disposition for the filename and revoke the object URL afterward. Dates with offsets represent instants. Display deadlines in the user's time zone. CTC uses lakhs of INR per year.

## First browser acceptance check

Log in as each role, load /users/me and the corresponding dashboard, then confirm a student receives 403 on GET /users. Inspect the browser network panel for the Authorization preflight. Verify that account and profile IDs remain distinct through the invitation flow. Use a controlled SMTP inbox on the local profile for real delivery.
