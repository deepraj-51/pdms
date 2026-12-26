# PDMS frontend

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
2. Collapse the sidebar and select an icon. Check the highlighted destination, then return to the dashboard. Business sections are placeholders. Dashboard links provide navigation only.
3. Open the avatar menu. Try Escape, My account, Refresh account and Change password. Cancel to return to the account.
4. In a fresh tab sign in as an administrator, click Students and sign out from the avatar menu while on Students. In that same tab sign in as a student and use browser Back once. The saved admin dashboard path should lead to /unauthorized with a 403 message. Return home opens the student dashboard. A full page reload clears memory and exercises the signed-out guard instead.
5. Try /missing to see the 404 page. Unknown routes and role denials are client-side pages. They do not imply an HTTP error from Spring.
6. At 390px wide open the navigation drawer. Tab should stay inside. Escape and choosing a destination should close it.
7. Deploy the frontend with SPA fallback to index.html for frontend routes. Preserve API routes separately.

## Component preview checks

Open /components in development.

1. Switch between Foundations and Components. Inspect colors, type and focus outlines with Tab.
2. Click Validate with a blank name. Enter a name, select a branch and validate again. The error clears and the toast disappears after five seconds. Check manual dismissal too.
3. Click Delete and cancel. The name should remain. Confirm Delete input to clear it. Saving and Disabled should ignore clicks.
4. Open View using Enter. Tab stays inside the dialog. Escape returns focus to the original View button.
5. Move to page two. Expect rows 4–5 and a disabled Next button. Select Loading, Empty and Error from Table state. Retry restores the current page.
6. Use Reset preview to restore initial sample state. Check at 390px and desktop widths. Only the wide table should scroll horizontally.
