# PlaceFlow frontend

For a populated demo, use the [Docker launcher](../docs/LOCAL_DEPLOYMENT.md). The commands below start the Vite development server.

Run from this folder with Node 22.12+ on the 22.x line or Node 24+. Use npm 11 if npm 10.9 fails while resolving dependencies. The lockfile pins the installed package tree.

```powershell
npx.cmd --yes npm@11 ci
npm.cmd run dev
```

Open http://localhost:5173 with the [local backend](../README.md) running. The dev server uses a fixed port to match Spring's CORS configuration. Stop it with Ctrl+C. The development-only [component preview](http://localhost:5173/components) uses local sample data and runs independently of Spring.

## Checks

- `npm.cmd test` runs Vitest once. Use `npm.cmd run test:watch` during development.
- `npm.cmd run typecheck` checks strict TypeScript types without emitting files.
- `npm.cmd run build` checks types and generates the production bundle in dist/.
- `npm.cmd run preview` serves the built files locally. Its default origin differs from the backend's allowed development origin.

## Architecture

- index.html loads src/main.tsx, which mounts BrowserRouter and routes/AppRoutes.tsx under StrictMode and QueryClientProvider. The development gallery lives in app/App.tsx. Tailwind is compiled by the Vite plugin.
- Use @/ for imports from src/. Both TypeScript and Vite resolve this alias.
- routes/portals.ts defines the navigation and allowed pages for each role. routes/AppRoutes.tsx checks sessions, roles and profile readiness. layouts/PortalLayout.tsx wraps nested screens through Outlet. Spring remains responsible for all API access and recruiter assignments.
- features/ groups business code by workflow. Keep pages, feature-specific hooks, schemas and tests alongside the code they support.
- components/ui/ contains local primitives. components.json maps shadcn/ui aliases. The button uses typed variants and the dialog wraps Radix. Review registry changes before replacing local components.
- components/shared/ composes primitives into state views and controlled pagination. Pass zero-based page numbers like those in the server response. The parent handles page changes.
- Use the semantic tokens in src/index.css and the cn utility for conditional Tailwind styles. Avoid hardcoding brand colors in feature screens.
- api/client.ts separates public requests from authenticated Axios calls. stores/session.ts keeps the JWT in memory and clears the query cache on session end. features/auth/service.ts validates Spring responses before committing a session. Auth forms use React Hook Form.

The default public API URL is http://localhost:8080/api/v1. Optionally copy .env.example to .env.local and change VITE_API_BASE_URL for the [demo](../docs/DEMO.md). Restart Vite after changes. Browser configuration is public. Never put passwords, JWTs, signing keys or database credentials in VITE_ variables.

See the [backend integration contract](../docs/FRONTEND_INTEGRATION.md) for authentication and role behavior.

## Authentication browser checks

Use a dedicated test account and a controlled mailbox. Avoid sharing screenshots of browser request bodies, Authorization headers, credentials or email codes. Open My account from a dashboard or the account menu to access the account details.

1. Open / and submit the blank form. Check both field errors. Try an incorrect password once. Check the generic error and the absence of a profile request.
2. Sign in with valid credentials. In DevTools Network verify POST /api/v1/auth/login and GET /api/v1/users/me both return 200. Check the account email and role. Refresh account should repeat only the protected GET. Existing accounts with a missing profile show Profile pending.
3. Sign out, then sign in as another role. Check the previous identity is gone. Reload the page to confirm memory-only sessions. In a separate run leave the tab open for 15 minutes and check automatic expiry.
4. Use Set up password at /setup-password with a fresh invitation for a linked account without a password. A placement administrator can send an invitation through the local Swagger UI. Test a mismatch first, then submit matching passwords. Expect 204. Confirm the used code fails on replay.
5. Use Forgot password at /forgot-password. Both known and unknown addresses receive generic feedback. For an eligible account enter the emailed code at /reset-password. Expect 204 on success. Confirm old credentials fail and new credentials work.
6. While signed in try Change password with a wrong current password. Expect a 401 followed by a successful account check. The form should remain available. A successful change returns 204 and requires a fresh login. Check that another tab with an older session loses access on Refresh account.
7. For direct email links configure the backend HTTPS page URLs with paths /setup-password and /reset-password. The app reads #token= once and immediately clears the fragment. The local HTTP workflow supports manually pasting the code. Configure deployment hosts to serve index.html for these paths.

Password setup, reset and change require at least 12 Unicode code points and at most 72 UTF-8 bytes. Passwords are never trimmed. Signing out clears local state. A previously copied JWT can remain valid until server expiry or revocation.

## Role navigation checks

| Role | Landing page | Navigation |
| --- | --- | --- |
| TPO_ADMIN | /admin/dashboard | Directory, recruitment and administration |
| STUDENT | /student/dashboard | Profile, drives, applications, rounds and offers |
| COMPANY_RECRUITER | /recruiter/dashboard | Company, assigned drives, applicants, rounds and offers |

1. From a signed-out tab, open /admin/students. Expect the sign-in page. After login verify the role landing page. Accounts missing a profile and volunteers stay on /account without the role sidebar.
2. Collapse the sidebar and select an icon. Check the highlighted destination. The administrator dashboard, Branches, Students, Companies and Recruiters are connected to the API. Other business sections and the student and recruiter dashboards remain navigation previews.
3. Open the avatar menu. Try Escape, My account, Refresh account and Change password. Cancel to return to the account.
4. In a fresh tab sign in as an administrator, click Students and sign out from the avatar menu while on Students. In that same tab sign in as a student and use browser Back once. The saved admin dashboard path should lead to /unauthorized with a 403 message. Return home opens the student dashboard. A full page reload clears memory and exercises the signed-out guard instead.
5. Try /missing to see the 404 page. Unknown routes and role denials are client-side pages. They do not imply an HTTP error from Spring.
6. At 390px wide open the navigation drawer. Tab should stay inside. Escape and choosing a destination should close it.
7. Deploy the frontend with SPA fallback to index.html for frontend routes. Preserve API routes separately.

## Administrator dashboard checks

Open /admin/dashboard by signing in as TPO_ADMIN. Use DevTools Network with Fetch/XHR selected. Do not share headers containing the JWT. The first visit uses four GET requests under /api/v1.

| Endpoint | Purpose |
| --- | --- |
| /dashboard/admin | Student and drive totals, offers, compensation and upcoming deadlines |
| /reports/placements/funnel | Application progress |
| /reports/placements/branches | Branch choices and placement breakdown |
| /reports/placements/trends | Batch choices |

1. Compare the cards to the dashboard response. Placed students count once each with their highest accepted CTC. Offers count individually. The server returns up to five upcoming deadlines. Times use the browser time zone.
2. Pick a batch and branch. Check batchYear and branchCode in the query string for the dashboard, funnel and branch chart. Choices remain independent and reflect student records. Clear filters restores the overall scope.
3. Switch Students to Rate. Counts use a common scale. Rates show placement shares within branches. Hover an offer segment or select a legend entry to see its count. Select the same entry again to restore the total.
4. Select Refresh to request current data. Repeating a filter within 60 seconds can reuse cached data. Refreshing the browser itself ends your session.
5. In DevTools block only */reports/placements/funnel* and click Refresh. Other panels should remain visible. Unblock it and select Retry. Remove the blocking rule after testing.
6. Check at phone width. Empty cohorts should have no placement percentage. A cohort with students but no placements has 0%. A dash for compensation means no value was reported.

The optional [isolated demo](../docs/DEMO.md) initially has 40 students, 5 placed, 80 applications and 15 offers. Use batch 2028 to see an empty offer chart. Drive deadlines and pending offers are time-sensitive.

## Branch and student browser checks

Use a local administrator and disposable records. Navigate through the sidebar to preserve the session. Only send invitations to a mailbox you control.

1. Create a unique branch. Search by code and select Apply. Use Manage to rename it. The code stays fixed. Deactivate and check the inactive filter. The branch should disappear from Add student options. Reactivate it.
2. In Students choose Add student and New account. Enter a unique email and roll number, full name, branch, batch (2000–2200), CGPA (0–10 with up to two decimals) and nonnegative integer backlogs. Check both IDs and the initial unverified status.
3. Test a duplicate roll number on another new account. Correct it and retry. Only POST /students should repeat. If you closed the form, use Existing account to find the active unlinked student by email.
4. Apply search, batch, branch and verification filters. Test descending CGPA and pagination. Reset removes filters. Open a student by name or View.
5. Verify and check the timestamp. Saving unchanged academic values preserves verification. Changing CGPA clears verification. Verify again.
6. Use Import CSV and download the template. With PH6 active, try the [partial import sample](../docs/phase6-student-check.csv) once on a disposable dataset. Expect one success and a failure on row 3. Upload only corrected records. No emails are sent during import. The sample addresses cannot receive invitations.
7. For an active account with no password, confirm Send invitation. Check POST /auth/invitations/{userId} for 201. Finish password setup in a separate private browser session. Refresh and reopen the profile. The invitation action should disappear.
8. Check the mobile table, keyboard navigation, role restrictions and the updated administrator dashboard.

## Company and recruiter browser checks

Sign in as a local administrator. Use the sidebar to keep your session. Changes persist in the selected database. Use a test company and a dedicated inbox for real invitations.

1. Open Companies and add a company with a unique name and optional HTTP or HTTPS website. Check an invalid scheme and a duplicate name. Search by name and select Apply. Open Manage, rename the company, clear the website and save. Check the updated row.
2. Select Recruiters beside the company. The URL includes companyId and the list is scoped to that company. Add recruiter starts with that company selected. Reset returns to all companies.
3. Choose New account and enter an unused email and optional designation. In Network verify POST /api/v1/users with role COMPANY_RECRUITER, followed by POST /api/v1/recruiters. The second request links userId to companyId. No email is sent automatically.
4. For Existing account choose an active unlinked recruiter by email. Confirm the identity before linking. Only the profile is created. If the profile request fails after account creation, correct the issue and retry with the retained account or use this picker later.
5. Search by email, company or designation and use Apply. Try sorting and pagination. Change the designation. A recruiter without drive assignments can move companies. A transfer for an assigned recruiter returns 409 and leaves their company unchanged.
6. On an eligible profile choose Send invitation. Cancel first and confirm no POST is sent. Reopen, check the recipient and select Send email. Expect 201 on POST /api/v1/auth/invitations/{userId}. Only the latest code works.
7. In a private browser window open /setup-password, enter the emailed code, set a password and sign in. Verify /recruiter/dashboard. Reopen the profile as administrator. Password configured should replace the invitation action. Disabled accounts cannot be invited.
8. Check the company and recruiter lists at phone width. Names and emails open details directly. Check that student and recruiter roles have no administrator directory links.

## Component preview checks

Open /components in development.

1. Switch between Foundations and Components. Inspect colors, type and focus outlines with Tab.
2. Click Validate with a blank name. Enter a name, select a branch and validate again. The error clears and the toast disappears after five seconds. Check manual dismissal too.
3. Click Delete and cancel. The name should remain. Confirm Delete input to clear it. Saving and Disabled should ignore clicks.
4. Open View using Enter. Tab stays inside the dialog. Escape returns focus to the original View button.
5. Move to page two. Expect rows 4–5 and a disabled Next button. Select Loading, Empty and Error from Table state. Retry restores the current page.
6. Use Reset preview to restore initial sample state. Check at 390px and desktop widths. Only the wide table should scroll horizontally.

## Phase 8 — Administrator placement drives and eligibility

Use test records only. Publication makes drives visible to students. Closing, completion and cancellation cannot be reversed.

1. Log in as a TPO administrator and open Placement drives. Search by role or company, combine status, branch, batch and type filters, change sorting, then reset. Check pagination with more than ten records.
2. Pick a verified student without a prior offer and note the batch, active branch, CGPA and backlog count. Choose New drive and select a test company with a recruiter. Give the role a unique name. Use Full time, 12 LPA and the student's batch. Set academic limits they meet and a deadline tomorrow in local time.
3. Try a past deadline and then a future deadline without a branch. Both should block saving. Select the matching branch and save. Search for the role. Open Manage, edit CTC to 13 and reopen to confirm the value and local deadline.
4. Manage recruiters lists only that company's profiles. Select an active recruiter and save. Confirm the recruiter ID in details. Check that changing company requires clearing assignments first. Try clearing and reassigning.
5. Check eligibility by roll number while the drive is a draft. Expect a drive-not-open reason. Publish the drive, reopen and confirm that editing is unavailable. Check the same student again. Expect Eligible if all rules pass. Try a student with multiple mismatches and inspect every reason.
6. For the 2N−1 boundary, use a student with a highest counted offer of 7 LPA and two otherwise matching published drives with the rule enabled. 13 LPA fails the policy and 13.01 passes that rule. Other failures still count.
7. Close applications, then complete the test drive. Verify no editing, assignment or status controls remain. Create a separate internship draft. Confirm CTC and the policy checkbox disappear. Save and cancel that test drive.
8. Check the layout at 390px. Sign in as a student or recruiter and use in-app navigation to confirm the admin controls are absent. Refreshing the page clears the in-memory session, so a login redirect alone does not prove role isolation.

## Phase 9 — Administrator applications

1. Sign in as a placement administrator. Open Applications, search for a drive with existing test applications and click View applicants. The same list is available from Placement drives → Manage → View applicants.
2. Compare the drive ID, company and role with the selected drive. The five status counts should sum to Total. Subtract Withdrawn to verify the non-withdrawn count.
3. Search by roll number, name or email. Combine status and branch filters, sort by descending CGPA and click Apply. Only the table and pagination should change. Reset and try Next page on a drive with more than ten applications.
4. Open Details. Compare the student ID, email, academic values and application time with the test record. Withdrawn applications should show a withdrawal time. Administrators cannot submit, withdraw or manually override outcomes here.
5. Export CSV. With All statuses, expect all matching non-withdrawn records across pages. Apply Withdrawn and export again to get only withdrawals. Compare the sorted rows with the filtered results. Keep files private because they include email addresses and grades.
6. Change drive and choose a drive without applications. Expect zero totals and an empty list. At 390px width, check that the table scrolls within the card.
7. Sign in separately as a student and recruiter. The administrator directory must be unavailable. Direct role checks are covered by the route tests because a full browser reload clears the in-memory JWT.

## Phase 10 — Administrator selection rounds

Use a test drive with at least three Applied applications and test email addresses. Starting and publishing queue notifications. They cannot be undone.

1. Sign in as a placement administrator. Open Selection rounds, filter by company or role and choose View rounds. Check the same drive via Placement drives → Manage → View rounds.
2. Before starting, schedule Assessment (sequence 1) and Interview (sequence 2). Enter times in the displayed time zone, a venue and optional instructions. Edit a venue and verify it persists. Try a duplicate sequence. Add and delete a spare third round.
3. Close applications in Placement drives if needed. Only the first unfinished round can start. Check the candidate count before confirming. Once started, the entire plan is locked. Withdrawn applicants should be absent from the roster.
4. Open Manage results. Mark one applicant PASSED, edit the result and verify the pending count. Search by name, roll number or application ID. Filter to Pending. Publication should be disabled while any result is missing.
5. Download the template and keep its applicationId,result header. Enter an invalid result in row 2. Import it and verify that the error identifies row 2 and results stay unchanged. Repeat with a duplicate application ID. Use PASSED, FAILED and ABSENT for the valid upload. Remove rows you want to leave unchanged. Each UTF-8 CSV may contain up to 1,000 data rows and 1 MiB.
6. Check the processed and changed counts. Export results and compare the file with the full roster. Review every result before publication, including rows hidden by filters. Publication affects the entire round.
7. Publish Assessment. In Applications verify that passes became Shortlisted and failures or absences became Rejected. Return to the drive, start Interview and verify only the previous passes advanced. Publish the remaining results and verify final passes became Selected. Published results should remain readable and locked.
8. Check a narrow viewport and verify the administrator tools are unavailable to students and recruiters. When testing notifications, distinguish queued messages from actual SMTP delivery.

## Phase 11 — Administrator offers

Use test accounts and test email addresses. Issuing and extending an offer queue student notifications. The API permits only one offer per application and provides no undo action.

1. Sign in as a placement administrator. Open Offers. Check the status totals, distinct student counts and highest and average CTC. Search by company, job role, roll number or student name. Combine status and type filters, change sorting, navigate pages and reset. Filters affect the table and CSV. Totals cover the entire current scope.
2. Choose drive → View offers. Verify the drive ID and totals. The same screen is available from Placement drives → Manage → View offers. An open drive should have no Issue offer button.
3. Choose a closed or completed drive with a Selected application that has no offer. If necessary, publish a passing final round for a test candidate first. Click Issue offer, search by roll number and select the applicant.
4. Full-time offers require CTC in LPA. Internship offers allow an optional monthly stipend and omit CTC. Combined offers require CTC and allow a stipend. Try a past deadline and a zero amount. Correct them, use a future deadline in the displayed time zone and optionally add a joining date and remarks.
5. Click Review offer. Check the applicant, company, package and deadline. Edit terms and review again. Confirm issue once. Reset filters if needed and verify Pending. Choose the same application again to confirm duplicate prevention.
6. Open Details. Try an earlier deadline, then extend to a later date. Reopen to verify persistence. Accepted, declined and expired offers have no extension control. To check expiry, use a separate test application with a short future deadline, wait until it passes and refresh the list.
7. Apply a filter inside the drive and export CSV. Verify all matching pages and only the chosen drive's offers. Return to All offers and compare. Keep the CSV private. Check the layout at 390px and verify student and recruiter accounts cannot access administrator controls.

## Phase 12 — Student portal

Use test accounts only. Applying, withdrawing and responding to offers can queue emails. An offer decision is final.

1. Sign in as an active student with a linked profile. Compare the dashboard verification, branch and batch with My profile. Academic fields are read-only. Check an unverified account if available.
2. Click Eligible drives, then Reset to include all open drives. Search by company, sort by deadline and filter by eligibility. Review an ineligible drive and check each reason. Review an eligible drive and cancel once before confirming Apply for drive.
3. Open My applications. Search by role and confirm the Applied status. While the drive remains open, review Details and confirm withdrawal. Reopen the withdrawn record, follow the eligibility link and apply again. Verify the same application ID is reused. Closed drives must block withdrawal.
4. From an application, open View selection rounds. Compare with Selection rounds → View rounds. Only participating rounds appear. Verify schedule, instructions and venue. A saved draft result stays hidden until publication. An application with no rounds should show an empty history.
5. Check My offers and the placement summary. Compare highest offered and accepted CTC and the 2N−1 threshold when available. Review a pending test offer and cancel the decision. Accept it and verify the summary. Use a separate pending offer to test decline with an optional reason. Decided and expired offers are read-only.
6. Sign out, then use a different student account. Check that only its own applications, round history and offers appear. Test mobile navigation at 390px. A full refresh clears the in-memory session.

## Phase 13 — Recruiter portal

Use a recruiter with an active account and an assigned test drive. In the administrator portal, open Placement drives → Manage → Manage recruiters and save the assignment. For draft result testing, use a closed drive with applicants and an in-progress round. Schedule all rounds before starting the first one. Starting or publishing can queue real emails.

1. Sign in as the assigned recruiter. Compare the dashboard company, applicant counts, pending results and offer acceptance with your test records. Open My company and verify the email and designation. Profile changes belong to the placement office.
2. Open Assigned drives. Search by job role or drive ID, filter by status, change sorting and reset. Only explicitly assigned drives should appear, even if the company has others.
3. Open Applicants from a drive. Search by name or roll number and filter by branch and status. Verify withdrawn records, email addresses, CGPA and backlog counts are absent. Switch drives and make sure the old rows and filters disappear.
4. Open an active round from the dashboard or Selection rounds. Review the roster, record a draft result, edit it and refresh. Confirm that the pending count updates. Students cannot see draft outcomes.
5. Download the template. Keep the applicationId,result header and use PASSED, FAILED or ABSENT. Remove rows you want to leave untouched. Try an invalid value, verify the row error and correct it. Import the valid CSV and compare Export results with the roster. Uploads are limited to 1,000 rows and 1 MiB.
6. Confirm recruiters cannot schedule, start or publish rounds even when all results are recorded. If an administrator publishes a test round, refresh and confirm the published results are read-only.
7. Open Offers for an assigned drive. Check totals, package, deadline and response status. Try search, status filtering and sorting. Issuance, deadline changes and student decisions must be unavailable.
8. Sign in as a second recruiter without that assignment. Check the drive is absent from the selector. An account with no assignments should see an empty state. Test the navigation at 390px. Reloading clears the in-memory session, so a login screen alone does not demonstrate assignment enforcement.

## Phase 14 — Administrator reports and analytics

1. Sign in as a placement administrator and open Reports. Under Branches, compare placed and unplaced counts with the dashboard using the same batch and branch. The rate is placed students divided by total students. An accepted offer with CTC counts as a placement. The highest accepted CTC counts once per student.
2. Select a batch and branch. Switch between Students and Rate in the branch chart. Check that the same filters remain selected across reports. Clear filters for a multi-year comparison under Batch trends.
3. Under Monthly, change the metric and compare the bars with the table. Months follow Indian Standard Time. Repeat applications can appear as separate submissions, so monthly activity can exceed the number of distinct applications.
4. Compare Companies and Drives. Selection rate uses applications as the denominator. Acceptance rate uses issued offers. Distinct hires and accepted offers can differ. The company report shows the highest offered CTC.
5. Review Funnel counts and conversion rates. A single-round drive may select applicants without an intermediate shortlist. Under Packages, compare highest, average, median and lowest accepted CTC with the distribution. Stipends are monthly rupee amounts. A dash indicates missing data.
6. Under Students, switch between Placed and Unplaced. Search by name or roll number, sort, change page size and navigate to another page. Apply the search before exporting. Changing batch, branch or placement group resets the roster search and page.
7. Export Branches, Companies, Drives, Packages, Placed and Unplaced. Check that each CSV reflects the applied filters, including all matching student pages. Packages exports the distribution. Downloads are audited. Keep student CSVs private.
8. Check narrow-screen navigation at 390px. Wide tables should scroll within the card. Confirm the Reports menu is absent for student and recruiter accounts.

## Phase 15 — Accounts and audit logs

1. Sign in as an administrator. Open Accounts, search your email and choose Manage. Your own account should have no deactivation button.
2. Create a Student account using a fresh test mailbox you control. Check Active, Pending profile and Unset password. Repeat with the same address to check the conflict message. Try role, profile and password filters, sorting, pagination and Reset.
3. Link the account through Students with an unused roll number and valid academic details. Return to Accounts and confirm the invitation. In a private window, set a password from the email and sign in. The invitation button should disappear after refreshing Accounts.
4. Keep that student session open. Cancel deactivation once, then confirm it on the test account. Request fresh student data and check that access is lost. Reactivate and sign in again. The old session stays invalid.
5. In Audit logs, filter by ACCOUNT DEACTIVATED and ACCOUNT ACTIVATED separately. Open each event. Verify the administrator is the actor and the test account ID is the entity ID. The account history link filters actions performed by that account.
6. Try an entity ID without a type and reversed dates. Correct the filters, compare both time orders and reset. Dates include both endpoints in IST. Inspect an academic update for previous and updated values. Check that passwords and codes never appear.
7. In each signed-in student and recruiter session, navigate directly to /admin/accounts and /admin/audit-logs using in-app navigation or browser history where possible. Expect access denied. A full reload may require signing in again because sessions are kept in memory.

## Phase 16 — Testing and UI polish

Run `npm.cmd test -- --maxWorkers=1` and `npm.cmd run build` from frontend. From the repository root run `.\mvnw.cmd "-Duser.timezone=Asia/Kolkata" test`.

1. Sign in as an administrator. Switch between Students and Accounts. Check the tab title and use Tab to navigate. Focus should remain visible below the header. Press Escape in a dialog to return to its opener.
2. On a list with at least three pages, jump to the last page, check its record range, then return to the first. Filter for an unmatched value and reset.
3. At 360px width, check the navigation drawer and use More columns to reach the last table action. Scroll back, widen the window and collapse the sidebar. The arrows should disappear when all columns fit.
4. Hover over a success notification or focus its dismiss button. It should stay visible until both hover and focus leave, then disappear after five seconds.
5. To check a safe read failure, block the users API in browser developer tools and refresh the Accounts list. Unblock it and choose Retry. Avoid blocking write requests.
6. Repeat navigation and table checks as a student and recruiter. Check text at 200% zoom and with reduced motion enabled.

## Phase 16.5 — PlaceFlow

PlaceFlow is the portal's display name. API paths, email delivery, authorization and the in-memory session model are unchanged. The theme picker stores only a presentation preference in `placeflow.theme`. System mode follows the device setting. Typography uses available local fonts and makes no external requests.

1. Check the logo, favicon and split sign-in screen. Try Light, Dark and System using the icon near the top right. Reload before signing in to confirm the choice persists. On mobile the illustration is hidden.
2. Sign in as an administrator. Open Manage drives and View reports from the dashboard, then return. Filter by batch and branch. The overview and breakdown should update while Recent campus activity continues to cover all users. Compare the latest events with Audit logs.
3. Open Accounts or Students and expand Table view. Hide a column, toggle Compact rows, scroll vertically and restore defaults. The first and last columns remain accessible. These choices apply to the current mounted table only. Search for an unmatched value to see the empty state.
4. As a student, compare the same placement drive in Cards and List. Review an eligible and an ineligible drive. Reviewing a drive does not submit an application. Open My applications → Details → View selection rounds and compare the timeline with published results.
5. As a recruiter, check the dashboard, assigned drives, applicants, rounds and offers. Confirm that only assigned records are shown. Repeat at 360px width and with reduced motion enabled.
6. Use Tab, Enter and Escape to check theme selection, navigation and dialogs. Check that focus remains visible and status badges are readable in both themes.
