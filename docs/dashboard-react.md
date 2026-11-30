# Dashboard on React: rules

The admin dashboard in `server/public/` renders with React 19, Tailwind v4 and shadcn (style `base-nova`, Base UI primitives, RTL). GitHub Pages cannot send headers, so the Content Security Policy is a meta tag that `vite.config.ts` adds at build time ([ADR 003](adr/003-dashboard-hosting.md)):

```
default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; font-src 'self';
connect-src <supabase>; base-uri 'none'; form-action 'none'
```

`style-src 'self'` has no nonce and no `'unsafe-inline'`, so any `<style>` element written at runtime is blocked. Read this page before you add a dependency or a component.

## The CSP gate

- Every e2e test imports `test` from `server/public/tests/e2e/fixtures.ts`, never from `@playwright/test`. Its automatic fixture records each `securitypolicyviolation` event and each console error, and fails the test at teardown when any exists.
- A test that breaks the policy on purpose (the control test in `csp.spec.ts`) sets `test.use({ cspGate: false })` and reads `window.__cspViolations` itself.
- e2e runs on the production build (`npm run build`, then `npm run e2e`), because the dev server injects `<style>` and has no CSP.
- Before you add a dependency, use it on a screen and run the gate. A dependency that fails it does not go in.

## Providers

`src/main.tsx` wraps the app like this; keep the order:

```tsx
<CSPProvider disableStyleElements>        {/* @base-ui/react/csp-provider */}
  <DirectionProvider direction="rtl">     {/* @base-ui/react/direction-provider */}
    <ControllerProvider controller={controller}>
      <App />
```

Without `disableStyleElements`, the shadcn Select (`alignItemWithTrigger`) writes a `<style>` and the CSP blocks it.

## State

The `Controller` (`src/controller.ts`) owns the model and every action, as before. React reads it through `useSyncExternalStore`:

- `useModel()` returns the current model; the component re-renders on every change.
- `useActions()` returns the controller, for its actions.
- Each `set` publishes a new model object. Do not mutate `model` in place; call an action.

## Banned

- Sonner (use the shadcn `toast`) and Vaul (use the shadcn `drawer`).
- Any `@radix-ui/*` Dialog or ScrollArea: both write `<style>`.
- The shadcn `chart` component: `ChartStyle` writes a `<style>`.
- NumberFlow's default build.
- Google Fonts or any font, icon or script CDN. Everything is served from the site (`font-src 'self'`).
- Any dependency that appends a `<style>` at runtime.

## Components

- Toast is the shadcn `toast` (Base UI Toast).
- Drawer is the shadcn `drawer` (Base UI Drawer). `swipeDirection` names the direction that dismisses it, so in RTL a drawer on the right edge needs `swipeDirection="left"`.
- cmdk only as the inline `Command` inside a Base UI Dialog (`src/components/ui/dialog.tsx`), never `Command.Dialog`: that one renders Radix.
- Sidebar, Calendar and Pagination are not migrated to RTL by the shadcn CLI. The Sidebar needs `side="right"`.
- Pass `dir="rtl"` to portaled Popover and Tooltip content.

## Styles and tokens

- `src/index.css` imports `tailwindcss`, `tw-animate-css` and `shadcn/tailwind.css`. The last one defines the `data-horizontal` variants; Tabs break without it.
- `body` has `position: relative` and the app root (`#app`) has `isolation: isolate`, for Base UI portals.
- Dark only: `color-scheme: dark` on `:root`, no light palette, no `.dark` class. The `dark` variant always matches, so base-nova's `dark:` utilities apply.
- The tokens come from the YAML front matter of [`DESIGN.md`](../DESIGN.md) and keep their names: `--ground`, `--surface`, `--raised`, `--hover`, `--active`, `--border`, `--border-strong`, `--rule`, `--text`, `--muted`, `--faint`, `--green`, `--amber`, `--red`, `--red-fill`, `--blue`, `--grey`, the radii `--r-tag`, `--r-control`, `--r-panel`, `--r-sheet`, `--r-palette`, `--r-pill`, and `--control`, `--gap`.
- The shadcn variables point at them: `--background` = ground, `--card` = surface, `--popover` = raised, `--primary` = white ink (`--text`), `--destructive` = red-fill, `--ring` = ink, `--radius` = 8px.
- Two names clash. The design `--muted` is a text colour, but shadcn's `bg-muted` wants a background: in `@theme`, `--color-muted` is `--raised` and `--color-muted-foreground` is `--faint`, and no shadcn `--muted` variable exists. Use `text-[var(--muted)]` for the design's muted text.
- The design tokens are also Tailwind colours: `bg-surface`, `bg-raised`, `text-ink`, `text-faint`, `bg-red-fill`, `text-green`, and so on.
- Status colours mean one thing each (DESIGN.md, The One Meaning Rule). White text sits only on `red-fill`, never on `red`.

## Fonts

- One stack: `"Inter Variable", "Tajawal", system-ui, sans-serif`, with `font-variant-numeric: tabular-nums` on `body`. Inter draws Latin and digits; Arabic falls through to Tajawal.
- Both are self-hosted from npm: `@fontsource-variable/inter` and `@fontsource/tajawal` (weights 400, 500, 700), imported in `main.tsx`. Vite copies the files into `_site/assets/`.

## Add a shadcn component

1. In `server/public/`, run `npx shadcn add <name>`. `shadcn` is a dev dependency, so this uses the pinned CLI.
2. The CLI may write `import { cn } from "cn"` and add the `cn` package. Change the import to `@/lib/utils` and remove `cn` from `package.json`. Re-pin any `^` version it wrote to an exact version.
3. Do not edit generated files in `src/components/ui/` beyond import fixes. Biome skips that folder (`biome.json`).
4. Use the component on a screen and run the CSP gate: `npm run build && npm run e2e`.
