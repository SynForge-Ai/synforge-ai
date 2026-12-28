# Development Log — Ayush (Web Client & E2E)

## 2026-12-28
- **Phase / task:** Phase 0 / A0-01, A0-02, A0-03
- **Status:** READY FOR INTEGRATION (A0-01, A0-02 complete; A0-03 using temporary `/me` mock until `contracts/openapi.yaml` merges)
- **Files changed:**
  - `apps/web/` (`index.html`, `vite.config.ts`, `tsconfig*.json`, `eslint.config.js`, `package.json`, `package-lock.json`, `.env.example`, `public/mockServiceWorker.js`)
  - `apps/web/src/index.css`, `vite-env.d.ts`, `test/setup.ts`
  - `apps/web/src/app/` (`main.tsx`, `providers.tsx`, `guards.tsx`, `RoutePlaceholder.tsx`, `router.tsx`, `router.test.tsx`)
  - `apps/web/src/layouts/` (`PublicLayout.tsx`, `AppLayout.tsx`, `MobileNav.tsx`)
  - `apps/web/src/shared/ui/` (`Button.tsx`, `Card.tsx`, `ConfirmDialog.tsx`, `EmptyState.tsx`, `StatusBadge.tsx`, `EvidenceBadge.tsx`, `index.ts`, `ui.test.tsx`)
  - `apps/web/src/shared/api/` (`client.ts`, `client.test.ts`, `mocks/{me.fixture,handlers,browser,server}.ts`)
  - `e2e/package.json`
  - `docs/devlog/ayush.md`
- **Work completed:**
  - **A0-01:** Configured Vite + React 19 + TypeScript + Tailwind v4 + ESLint 9 + Vitest/jsdom, added `test`/`test:watch` and fixed `typecheck`, implemented `PublicLayout`, `AppLayout`, `MobileNav`, pass-through auth/onboarding guards, all §12 routes with placeholder screens and 404 fallback, and created `e2e/package.json` with `eval` placeholder.
  - **A0-02:** Built `Button`, `Card`, `ConfirmDialog`, `EmptyState`, `StatusBadge`, and `EvidenceBadge` (Proven / Checked / Not verified with icons + text, escaped reason rendering).
  - **A0-03:** Added Axios `apiClient` (session cookies, `X-Workspace-Id`, `X-CSRF-Token` on mutations, caller-supplied `Idempotency-Key`, §14.4 `ApiClientError` mapping), `openapi-typescript` `generate:api` script, MSW browser + Node setup with `VITE_USE_MOCKS`, and temporary `GET /api/v1/me` mock.
- **Tests performed:**
  - `cd e2e && npm run eval -- --role software_engineer` → `Args: --role software_engineer`
  - `cd apps/web && npm run lint` → 0 errors, 0 warnings
  - `cd apps/web && npm run typecheck` → passed (0 errors)
  - `cd apps/web && npm test` → `Test Files  3 passed (3) | Tests  40 passed (40)`
  - `cd apps/web && npm run build` → `dist/index.html 0.44 kB`, `index-ljKjwLEU.css 17.30 kB`, `index-D3CcKrJI.js 364.30 kB` (`built in 4.10s`)
- **Issues:** `contracts/openapi.yaml` (K0-03, Kush) is currently 0 bytes, so `npm run generate:api` has not been run yet. Using a clearly marked local `me.fixture.ts` mock in the meantime; no blockers for Phase 1 (`A1-01`).
- **Next steps:** Open PR from `ayush` into `dev` for Phase 0; once `K0-03` merges, run `npm run generate:api` and swap `me.fixture.ts` to generated types; start Phase 1 (`A1-01` guards & `/me` bootstrap).
- **Hours spent / remaining estimate:** <fill in> / ~534 h remaining (provisional MVP total 563 h)