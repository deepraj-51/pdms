# PDMS frontend

Run from this folder with Node 22.12+ on the 22.x line or Node 24+. Use npm 11 if npm 10.9 fails while resolving dependencies. The lockfile pins the installed package tree.

```powershell
npx.cmd --yes npm@11 ci
npm.cmd run dev
```

Open http://localhost:5173. The dev server uses a fixed port to match Spring's CORS configuration. Stop it with Ctrl+C. The component preview uses local sample data and runs independently of Spring.

## Checks

- `npm.cmd test` runs Vitest once. Use `npm.cmd run test:watch` during development.
- `npm.cmd run typecheck` checks strict TypeScript types without emitting files.
- `npm.cmd run build` checks types and generates the production bundle in dist/.
- `npm.cmd run preview` serves the built files locally. Its default origin differs from the backend's allowed development origin.

## Architecture

- index.html loads src/main.tsx, which mounts app/App.tsx under React StrictMode. Tailwind is compiled by the Vite plugin.
- Use @/ for imports from src/. Both TypeScript and Vite resolve this alias.
- app/ owns composition and future providers. routes/ and layouts/ are reserved for navigation and page shells.
- features/ groups business code by workflow. Keep pages, feature-specific hooks, schemas and tests alongside the code they support.
- components/ui/ contains local primitives. components.json maps shadcn/ui aliases. The button uses typed variants and the dialog wraps Radix. Review registry changes before replacing local components.
- components/shared/ composes primitives into state views and controlled pagination. Pass zero-based page numbers like those in the server response. The parent handles page changes.
- Use the semantic tokens in src/index.css and the cn utility for conditional Tailwind styles. Avoid hardcoding brand colors in feature screens.
- api/ owns public configuration and future HTTP infrastructure. TanStack Query will own server data. stores/ is for shared client state. Promote hooks, types and utils only when reused.

The default public API URL is http://localhost:8080/api/v1. Optionally copy .env.example to .env.local and change VITE_API_BASE_URL for the [demo](../docs/DEMO.md). Restart Vite after changes. Browser configuration is public. Never put passwords, JWTs, signing keys or database credentials in VITE_ variables.

See the [backend integration contract](../docs/FRONTEND_INTEGRATION.md) for future authentication and role behavior.

## Browser checks

1. Switch between Foundations and Components. Inspect colors, type and focus outlines with Tab.
2. Click Validate with a blank name. Enter a name, select a branch and validate again. The error clears and the toast disappears after five seconds. Check manual dismissal too.
3. Click Delete and cancel. The name should remain. Confirm Delete input to clear it. Saving and Disabled should ignore clicks.
4. Open View using Enter. Tab stays inside the dialog. Escape returns focus to the original View button.
5. Move to page two. Expect rows 4–5 and a disabled Next button. Select Loading, Empty and Error from Table state. Retry restores the current page.
6. Use Reset preview to restore initial sample state. Check at 390px and desktop widths. Only the wide table should scroll horizontally.
