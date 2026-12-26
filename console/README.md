# ClassGuard web console

React 19 + TypeScript, built with Vite, routing with React Router (ADR-003, D-148). UI: Tailwind CSS v4 with
shadcn/ui tokens and primitives (`src/components/ui/`), framer-motion, lucide-react icons and the bundled Inter font;
light and dark theme (follows the system, choice kept only in memory). The content policy forbids inline `<style>`
elements, so libraries that add one (for example Radix Dialog, sonner) are not used. The server delivers the built
files from its own HTTPS origin, so the console uses the server's session cookie, exact-Origin rule and content
policy unchanged. Nothing is stored in localStorage or sessionStorage.

## Commands

```bash
npm ci                 # exact versions from package-lock.json; install scripts are off (.npmrc)
npm run typecheck      # TypeScript, strict
npm test               # unit and component tests (Vitest, jsdom); no server needed
npm run build          # writes dist/
npm run dev:build      # rebuilds dist/ on every change
```

Serve `dist/` with the server by adding `--classguard.console.directory=/absolute/path/to/console/dist`. Without
that setting the console routes answer 404; with a wrong directory the server refuses to start.

## Structure

| Path | Content |
|---|---|
| `src/api/` | `client.ts` (the one HTTP client, errors), `endpoints.ts` (every route once), `types.ts` (contracts of `api/openapi.yaml`) |
| `src/auth/` | Current user from `GET /api/v1/me`, sign-in, sign-out, protected routes, permission checks |
| `src/components/` | Layout (sidebar, theme), dialogs, toasts, loading/empty/error states, badges, pager |
| `src/components/ui/` | shadcn/ui-style primitives (button, card, badge, input, label, avatar, skeleton, separator) |
| `src/pages/` | Devices, device details (history, audit trail, ownership, revoke, retire), groups, group details (members, assigned policies), policies, policy details (draft, versions, assignment, archive), enrollment tokens (create with one-time display, list, cancel) |
| `src/test/` | Test helpers: a recording stand-in for the server (unit tests only) |
| `e2e/` | Browser checks against a real running server (Playwright) |

## End-to-end checks

`npm run e2e` drives a real server (the insecure-test build on a test-marked database). It needs:

- `CLASSGUARD_E2E_ACCOUNTS`: a directory with `owner-password`, `admin-password` and `reader-password` (mode 600,
  outside the repository), and `other-password` for the owner `other@e2e.test` of a second organization
  `e2e-other`, which `policies.spec.ts` and `group-policies.spec.ts` use for the cross-organization checks;
- optionally `CLASSGUARD_E2E_URL` (default `https://localhost:8443`), `CLASSGUARD_E2E_ORG` (default `e2e-school`) and
  `CLASSGUARD_E2E_CHROMIUM` (an installed Chromium).

Without `CLASSGUARD_E2E_ACCOUNTS` the tests are skipped. The procedure and the last results are in
`docs/implementation/M3_CONSOLE_E2E.md`, `docs/implementation/POLICY_E2E.md` and
`docs/implementation/GROUP_POLICY_INTEGRITY.md` and `docs/implementation/M4_0_ENROLLMENT_TOKENS.md`. With
`CLASSGUARD_E2E_EVIDENCE` (a private directory outside the repository) `enrollment-tokens.spec.ts` writes the token
values it saw there, so that the server log and a database dump can be searched for them; delete the file afterwards.
