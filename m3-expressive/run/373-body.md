> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** The shell after this ticket:
- **Top bar:** one stock small `TopAppBar` (64dp, `titleLarge`) for every screen, tinting to `surfaceContainer` when content scrolls under it. Title at the start; the bell (stock `IconButton` in a `BadgedBox`) at the end on the four tab roots; back at the start on pushed screens. The separate `ScreenHeader` title row is gone. No menu icon, no flexible or large bars.
- **Bottom bar:** stock `NavigationBar` with the same five destinations, الرئيسية · الأشخاص · «+» تسجيل · الحركات · المتجر. The «+» is a stock `NavigationBarItem` «تسجيل» with the filled `add_circle` icon that opens Quick Add. Selected tabs show their fill-1 icon (from 217) on the `secondaryContainer` indicator. The المتجر sync badge stays, with pending and offline/stuck told apart by glyph as well as colour.
- **Snackbars:** one `SnackbarHostState` in the app Scaffold, above the bottom bar and the keyboard. Any screen can show a snackbar that survives navigation. The hand-built toasts (`SadadToastHost`, Trash's own toast) move onto it and are deleted.
- **Transitions,** set once on the `NavHost`. Push: fade plus a slide of about 10% of the width from inline-end (from the left in RTL), while the old screen fades slightly. Pop: the exact reverse. Specs come from `MaterialTheme.motionScheme` (expressive, fast spatial/effects, little bounce). Tab switch: fade-through of about 150 ms, no slide. Predictive back scrubs the pop transition; the manifest already enables it, so add no custom back code.

**Blocked by:** #416, #417

**Risk:** medium (every screen's top spacing, insets and navigation motion change)

**Priority:** p1

## Evidence

Read at `2361e4f`:
- `app/src/main/kotlin/com/sadad/app/ui/SadadApp.kt`: `SadadShell` Scaffold with `AppTopBar` and the hand-built `SadadBottomBar` (`TabItem`, `RecordItem`); `navigateTab` restores tab state; no enter or exit transitions.
- `ScreenHeader` is used by AuthScreens, NotificationsScreen, RecoveryScreen, TrashScreen and AppUpdateScreen. `SadadToastHost` lives in `ui/components/Blocks.kt`.
- The manifest has `android:enableOnBackInvokedCallback="true"`.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q3, Q5, Q27, Q28: same five destinations; the centre «+» is a stock item, not a FAB; one bar type; no drawer.
- Q37–Q40: light, clean motion, set in one place; no custom press-scale, stagger or count-up; the system "remove animations" setting is respected.
- This rewrite replaces the 2026-11-21 version of this ticket. The bar no longer scrolls away (it tints instead), and the «+» is no longer a raised button.
- Keep the tab switch in one function (`navigateTab`), so the keep-alive work (182–188) can still slot in.
- A screen's actions are passed to the shell (a slot or state), not drawn by each screen.

## Files

Files you may edit:
- `app/src/test/kotlin/com/sadad/app/feature/notifications/NotificationsScreenTest.kt`
- `app/src/main/kotlin/com/sadad/app/ui/SadadApp.kt`
- `app/src/main/kotlin/com/sadad/app/ui/AppTopBar.kt`
- `app/src/main/kotlin/com/sadad/app/ui/AppSnackbar.kt`
- `app/src/main/kotlin/com/sadad/app/ui/SyncDot.kt`
- `app/src/main/kotlin/com/sadad/app/ui/components/ScreenHeader.kt`
- `app/src/main/kotlin/com/sadad/app/ui/components/Blocks.kt`
- `app/src/main/kotlin/com/sadad/app/feature/history/HistoryScreen.kt`
- `app/src/main/kotlin/com/sadad/app/feature/settings/StoreScreen.kt`
- `app/src/main/kotlin/com/sadad/app/feature/trash/TrashScreen.kt`
- `app/src/main/kotlin/com/sadad/app/feature/auth/AuthScreens.kt`
- `app/src/main/kotlin/com/sadad/app/feature/notifications/NotificationsScreen.kt`
- `app/src/main/kotlin/com/sadad/app/feature/recovery/RecoveryScreen.kt`
- `app/src/main/kotlin/com/sadad/app/feature/updates/AppUpdateScreen.kt`
- `app/src/test/kotlin/com/sadad/app/ui/**`
- `app/src/test/kotlin/com/sadad/app/a11y/**`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values/strings_common.xml`

## Test first

- `NavigationTest`: the five items exist; «تسجيل» opens Quick Add; re-tapping the current tab returns to its root; tab state is kept.
- `AppTopBarTest`: tab roots show the title and the bell with a badge count; pushed screens show back.
- A snackbar shown on one screen is still visible after navigating (`SnackbarTestHost`).
- `SyncDotTest`: pending and offline differ by more than colour.

## Steps

1. Tests red.
2. Top bar and screen action slot; remove `ScreenHeader` from the screens that use it.
3. NavigationBar with the fill icons and the «تسجيل» item.
4. Shared snackbar host; move the toasts onto it; delete `SadadToastHost`.
5. NavHost enter, exit, popEnter and popExit plus the tab fade-through.
6. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] Stock TopAppBar and NavigationBar everywhere
- [ ] One snackbar host; no hand-built toasts left
- [ ] Push, pop and tab transitions in the NavHost only
- [ ] CI `ci-ok` green

## Out of scope

Screen bodies (the screen tickets); the keep-alive tab host (182–188).

## Stop and ask the human if

predictive back does not scrub the NavHost transition on 2.10 without custom code.

## Commit

`feat(app): stock Expressive shell with one snackbar host and screen transitions`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)

