# PlaceFlow API

All paths below are relative to `/api/v1`. Use [Swagger UI](http://localhost:8080/swagger-ui/index.html) or the [OpenAPI JSON](http://localhost:8080/v3/api-docs) with the [development profile](DEVELOPMENT.md) for the full request and response schemas. The Docker demo serves API requests over localhost HTTPS and disables Swagger.

## First authenticated request

Start the [Docker demo](LOCAL_DEPLOYMENT.md) and sign in as a student. Open the browser's Network panel and select the requests for `/users/me` and `/dashboard/student`. Compare the account role with the profile data. Keep tokens and network captures private.

To repeat the flow in an API client, trust the generated localhost certificate only for this demo. Send the following request with the generated demo password substituted locally.

```http
POST /api/v1/auth/login HTTP/1.1
Host: localhost:8443
Content-Type: application/json

{"email":"student9@example.invalid","password":"<local demo password>"}
```

Use the returned `accessToken` in the next request.

```http
GET /api/v1/students/me/drives?page=0&size=10 HTTP/1.1
Host: localhost:8443
Authorization: Bearer <accessToken>
```

Read a `driveId` from the page's `content` array. Use it in the eligibility request below. A successful eligibility response can still describe an ineligible student. Check `eligible` and `reasons` before attempting to apply.

## Selected workflows

| Role | Method and path | Result |
| --- | --- | --- |
| Student | `GET /students/me/drives/{driveId}/eligibility` | Review the current decision |
| Student | `POST /drives/{driveId}/applications` | Submit for the signed-in student |
| Student | `GET /students/me/applications/{id}/rounds` | Inspect round participation and released results |
| Student | `PUT /students/me/offers/{id}/accept` | Respond to an offer |
| Assigned recruiter | `GET /drives/{id}/applications` | List drive applicants |
| Assigned recruiter | `GET /rounds/{id}/candidates` | Review a round roster |
| Administrator | `POST /students/import` | Upload multipart field `file` and inspect row errors |
| Administrator | `PUT /students/{id}/verification` | Verify academic data |
| Administrator | `GET /audit-logs` | Review activity with filters |

For a read-only authorization check, request `GET /audit-logs` with a student token. Expect 403. A request to `GET /users/me` without a token should return 401. See [error handling and pagination](FRONTEND_INTEGRATION.md) and the [Swagger walkthrough](SWAGGER_VERIFICATION.md).

## Postman collections

Import a collection into Postman and read its description before running individual requests. Check the target URL, supply tokens locally and use disposable data for writes. Some requests update account status, publish results or send email on a configured development server.

- **Identity and access** — [Accounts](PDMS-Accounts.postman_collection.json), [Audit logs](PDMS-Audit-Logs.postman_collection.json), [Hardening](PDMS-Hardening.postman_collection.json)
- **Recruitment setup** — [Branches](PDMS-Branches.postman_collection.json), [Recruiters](PDMS-Recruiters.postman_collection.json), [Drives](PDMS-Drives.postman_collection.json)
- **Hiring workflow** — [Eligibility](PDMS-Eligibility.postman_collection.json), [Applications](PDMS-Applications.postman_collection.json), [Selection rounds](PDMS-Selection-Rounds.postman_collection.json), [Offers](PDMS-Offers.postman_collection.json)
- **Analytics** — [Reporting](PDMS-Reporting.postman_collection.json)
