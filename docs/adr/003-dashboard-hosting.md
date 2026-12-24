# ADR-003: Dashboard hosting stays on GitHub Pages

## Context

The rebuilt dashboard (`server/public/`, Vite + TypeScript; React 19 since ticket 196, lit-html before) is a static site. It signs in with Supabase Auth and calls only `/v1/admin/*` on the `api` function. `docs/ARCHITECTURE.md` C6 records that GitHub Pages cannot send response headers: no `Content-Security-Policy` header, no `frame-ancestors`, no HSTS, and no control over `Cache-Control`. Cloudflare Pages can send them from a `_headers` file, but it needs a new account, a new deploy token in the repository secrets, and a DNS or `*.pages.dev` address that admins would have to switch to.

## Decision

Keep GitHub Pages (`https://abdalrahman-py.github.io/sadad/`, built by `.github/workflows/admin-pages.yml`). Cover the missing headers in the page itself:

- **CSP as a meta tag**, added at build time by `server/public/vite.config.ts`: `default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; font-src 'self'; connect-src https://vhftjmiltqfwmrszdtgf.supabase.co https://api.github.com; base-uri 'none'; form-action 'none'`. The GitHub origin serves the app versions on the tasks page (public releases api); the Sentry ingest origin joins `connect-src` only when the build has a DSN. No inline script or style; Vite emits external hashed files and `assetsInlineLimit: 0` keeps fonts and images off `data:` URLs. The Playwright smoke runs against the production build, so the policy is enforced in the test.
- **Clickjacking:** `frame-ancestors` cannot be set from a meta tag. `src/main.tsx` refuses to render when the page is framed (`window.top !== window.self`). A frame with scripts disabled shows an empty page with nothing to click.
- **XSS:** React escapes every interpolated value; no screen uses `dangerouslySetInnerHTML`. A Vitest case renders a store name containing `<img onerror>` and checks it stays text.
- **Session:** Supabase Auth keeps the session in `sessionStorage` (closing the tab signs out), never in `localStorage`.
- **Referrer:** `<meta name="referrer" content="no-referrer">`.
- **Caching:** Vite puts a content hash in every asset name, so a new `index.html` never loads an old script. How long Pages caches `index.html` itself is «غير محقّق».
- **Publishing is manual.** The workflow checks every push and pull request, but deploys only on `workflow_dispatch`. A merge to `main` therefore never switches the live dashboard to a backend that is not deployed yet. Ticket 27 publishes it once the `api` function is live.

## Consequences

- No HSTS header. `github.io` should be on the browsers' HSTS preload list, which would still enforce HTTPS for this address («غير محقّق»). A custom domain would not have that and should move to a host that sends headers.
- A framed copy cannot be blocked by the browser before scripts run. The JS guard is weaker than `frame-ancestors`, and that is accepted for an internal admin tool.
- Moving to Cloudflare Pages later needs no code change: copy the same CSP into a `_headers` file with `frame-ancestors 'none'` and HSTS, point the workflow at it, and drop the meta tag. Revisit if the dashboard gets a custom domain, or if a security review asks for real headers.

## Dashboard rules

The dashboard renders with React 19, Tailwind v4 and shadcn (style `base-nova`, Base UI primitives, RTL). `style-src 'self'` has no nonce and no `'unsafe-inline'`, so any `<style>` element written at runtime is blocked. Read this section before you add a dependency or a component.

### The CSP gate

- Every e2e test imports `test` from `server/public/tests/e2e/fixtures.ts`, never from `@playwright/test`. Its automatic fixture records each `securitypolicyviolation` event and each console error, and fails the test at teardown when any exists.
- A test that breaks the policy on purpose (the control test in `csp.spec.ts`) sets `test.use({ cspGate: false })` and reads `window.__cspViolations` itself.
- e2e runs on the production build (`npm run build`, then `npm run e2e`), because the dev server injects `<style>` and has no CSP.
- Before you add a dependency, use it on a screen and run the gate. A dependency that fails it does not go in.

### Providers

`src/main.tsx` wraps the app like this; keep the order:

```tsx
<CSPProvider disableStyleElements>        {/* @base-ui/react/csp-provider */}
  <DirectionProvider direction="rtl">     {/* @base-ui/react/direction-provider */}
    <ControllerProvider controller={controller}>
      <App />
```

Without `disableStyleElements`, the shadcn Select (`alignItemWithTrigger`) writes a `<style>` and the CSP blocks it.

### State

The `Controller` (`src/controller.ts`) owns the model and every action, as before. React reads it through `useSyncExternalStore`:

- `useModel()` returns the current model; the component re-renders on every change.
- `useActions()` returns the controller, for its actions.
- Each `set` publishes a new model object. Do not mutate `model` in place; call an action.

### Banned

- Sonner (use the shadcn `toast`) and Vaul (use the shadcn `drawer`).
- Any `@radix-ui/*` Dialog or ScrollArea: both write `<style>`.
- The shadcn `chart` component: `ChartStyle` writes a `<style>`.
- NumberFlow's default build.
- Google Fonts or any font, icon or script CDN. Everything is served from the site (`font-src 'self'`).
- Any dependency that appends a `<style>` at runtime.

### Components

- Toast is the shadcn `toast` (Base UI Toast).
- Drawer is the shadcn `drawer` (Base UI Drawer). `swipeDirection` names the direction that dismisses it, so in RTL a drawer on the right edge needs `swipeDirection="left"`.
- cmdk only as the inline `Command` inside a Base UI Dialog (`src/components/ui/dialog.tsx`), never `Command.Dialog`: that one renders Radix.
- Sidebar, Calendar and Pagination are not migrated to RTL by the shadcn CLI. The Sidebar needs `side="right"`.
- Pass `dir="rtl"` to portaled Popover and Tooltip content.

### Styles and tokens

- `src/index.css` imports `tailwindcss`, `tw-animate-css` and `shadcn/tailwind.css`. The last one defines the `data-horizontal` variants; Tabs break without it.
- `body` has `position: relative` and the app root (`#app`) has `isolation: isolate`, for Base UI portals.
- Dark only: `color-scheme: dark` on `:root`, no light palette, no `.dark` class. The `dark` variant always matches, so base-nova's `dark:` utilities apply.
- The tokens come from the YAML front matter of [`DESIGN.md`](../../DESIGN.md) and keep their names: `--ground`, `--surface`, `--raised`, `--hover`, `--active`, `--border`, `--border-strong`, `--rule`, `--text`, `--muted`, `--faint`, `--green`, `--amber`, `--red`, `--red-fill`, `--blue`, `--grey`, the radii `--r-tag`, `--r-control`, `--r-panel`, `--r-sheet`, `--r-palette`, `--r-pill`, and `--control`, `--gap`.
- The shadcn variables point at them: `--background` = ground, `--card` = surface, `--popover` = raised, `--primary` = white ink (`--text`), `--destructive` = red-fill, `--ring` = ink, `--radius` = 8px.
- Two names clash. The design `--muted` is a text colour, but shadcn's `bg-muted` wants a background: in `@theme`, `--color-muted` is `--raised` and `--color-muted-foreground` is `--faint`, and no shadcn `--muted` variable exists. Use `text-[var(--muted)]` for the design's muted text.
- The design tokens are also Tailwind colours: `bg-surface`, `bg-raised`, `text-ink`, `text-faint`, `bg-red-fill`, `text-green`, and so on.
- Status colours mean one thing each (DESIGN.md, The One Meaning Rule). White text sits only on `red-fill`, never on `red`.

### Fonts

- One stack: `"Inter Variable", "Tajawal", system-ui, sans-serif`, with `font-variant-numeric: tabular-nums` on `body`. Inter draws Latin and digits; Arabic falls through to Tajawal.
- Both are self-hosted from npm: `@fontsource-variable/inter` and `@fontsource/tajawal` (weights 400, 500, 700), imported in `main.tsx`. Vite copies the files into `_site/assets/`.

### Add a shadcn component

1. In `server/public/`, run `npx shadcn add <name>`. `shadcn` is a dev dependency, so this uses the pinned CLI.
2. The CLI may write `import { cn } from "cn"` and add the `cn` package. Change the import to `@/lib/utils` and remove `cn` from `package.json`. Re-pin any `^` version it wrote to an exact version.
3. Do not edit generated files in `src/components/ui/` beyond import fixes. Biome skips that folder (`biome.json`).
4. Use the component on a screen and run the CSP gate: `npm run build && npm run e2e`.
