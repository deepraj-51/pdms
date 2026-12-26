# PDMS frontend

Run from this folder with Node 22.12+ on the 22.x line or Node 24+. Use npm 11 if npm 10.9 fails while resolving dependencies. The lockfile pins the installed package tree.

```powershell
npx.cmd --yes npm@11 ci
npm.cmd run dev
```

Open http://localhost:5173. The dev server uses a fixed port to match Spring's CORS configuration. Stop it with Ctrl+C. The Phase 1 page runs independently of Spring.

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
- components/ui/ is reserved for shadcn/ui primitives and components/shared/ for cross-feature components. UI installation begins in Phase 2.
- api/ owns public configuration and future HTTP infrastructure. TanStack Query will own server data. stores/ is for shared client state. Promote hooks, types and utils only when reused.

The default public API URL is http://localhost:8080/api/v1. Optionally copy .env.example to .env.local and change VITE_API_BASE_URL for the [demo](../docs/DEMO.md). Restart Vite after changes. Browser configuration is public. Never put passwords, JWTs, signing keys or database credentials in VITE_ variables.

See the [backend integration contract](../docs/FRONTEND_INTEGRATION.md) for future authentication and role behavior.
