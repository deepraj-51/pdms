# PDMS browser verification

Use the local development server with PostgreSQL running. Swagger UI sends real requests to the server shown in the page. The checks below use login and reads only. Do not execute uploads, updates, invitations, password recovery or exports during this walkthrough. They can change data, send email or write audit events.

## 1. Open the reference

Start the application if necessary from the repository root in PowerShell.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Duser.timezone=Asia/Kolkata"
```

- Open [Swagger UI](http://localhost:8080/swagger-ui/index.html) in a private browser window. Look for **Placement Drive Management System**, version 1.0.0, the **Authorize** control, 15 groups and the Schemas section.
- Open [OpenAPI JSON](http://localhost:8080/v3/api-docs) and [OpenAPI YAML](http://localhost:8080/v3/api-docs.yaml). The browser may download the YAML. Both describe the same API. Multiple methods share a path. Expect 100 operations on 86 paths at this milestone.
- Look for /api/v1/students and /api/v1/auth/login. Actuator and Swagger's own routes should be absent. The specification contains the API contract and synthetic examples. Do not paste private API responses into online validators.

## 2. Verify login and bearer authentication

1. Before authorizing, expand **Users and accounts** and GET /api/v1/users/me. Choose **Try it out** and **Execute**. Expect 401 and an application/problem+json body with requestId.
2. Expand **Authentication and passwords** and POST /api/v1/auth/login. Choose **Try it out**. Replace the example email and password with those of your local administrator. Execute once and expect 200 with role TPO_ADMIN. The example values are placeholders.
3. Copy only accessToken, without quotes. Select **Authorize**, paste it into bearerAuth, choose **Authorize**, then **Close**. Swagger adds the Bearer prefix.
4. Execute GET /api/v1/users/me again. Expect 200 and the same role. GET /api/v1/audit-logs/options should also return 200.
5. Choose **Authorize → Logout** before switching accounts. Log in as a student, authorize with the new JWT and check GET /api/v1/users/me for 200. The same audit request should return 403. Repeat with COMPANY_RECRUITER if desired.
6. Reload the page. Authorization should be cleared and a protected request should return 401. Logging out in Swagger clears the browser's copy. It does not revoke the server-side validity of a JWT. Tokens expire after 15 minutes and password or account status changes invalidate earlier tokens.

Keep tokens, generated curl commands and request bodies out of screenshots and source control. Close the private window when done.

## 3. Check the React contract

With a fresh admin token use GET /api/v1/students. Set page to 0, size to 5, sortBy to rollNo and direction to asc. Leave optional filters empty. Inspect content, page, size, totalElements, totalPages and last. Add verified=true and confirm the returned rows are verified. Empty pages are valid. A size of 101 should be rejected by the UI or return 400 from the backend.

Inspect the following operations without executing them.

| Operation | Expected documentation |
| --- | --- |
| POST /api/v1/students | Required account and academic fields, CGPA range, 201 response |
| PUT /api/v1/branches/{id} | A name field only. The branch code is immutable. |
| POST /api/v1/students/import | Multipart file picker, required CSV headers and partial success summary |
| POST /api/v1/rounds/{id}/results/import | CSV with applicationId and result, row errors and 413 |
| GET /api/v1/offers/export | CSV attachment |
| POST /api/v1/drives/{driveId}/applications | 201 for a new record, 200 for reactivation and eligibility reasons on conflict |
| GET /api/v1/drives/{driveId}/offers | Separate administrator and recruiter result shapes |
| POST /api/v1/auth/reset-password | Write-only token and new password, 204 and rate limit information |

Expand the Schemas section to compare RoundDetails and OfferDetails. The former describes a selection round and the latter an offer with a response deadline.

## 4. Profiles and regression checks

Local and test profiles enable documentation. The base configuration disables it. Set SPRING_PROFILES_ACTIVE=prod explicitly for deployments because the development default is local. Production disables both endpoints and the security chain denies documentation paths. Never switch a running production instance to local to inspect Swagger.

Run these commands with the isolated test database set up as described in [backend hardening](BACKEND_HARDENING.md).

```powershell
.\mvnw.cmd "-Duser.timezone=Asia/Kolkata" "-Dtest=OpenApiTest" test
.\mvnw.cmd "-Duser.timezone=Asia/Kolkata" test
```

The contract test compares generated methods and paths against MVC mappings. For intentional API additions, review the new documentation, update the expected milestone count and verify the generated schemas again.
