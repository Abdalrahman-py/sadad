> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** Home, top to bottom:
1. **Offline banner**, only when offline: `secondaryContainer` with a `cloud_off` icon, never a money colour.
2. **Hero box** (219): the label for what customers owe, the total in `displayMedium`, then one line «عليك» with what the store owes. No gradient, no shadow, no inner panel.
3. **Month card**: `surfaceContainer`, 20dp corners. Title = this month's Arabic name. One Row with two figures: month debts, and month collection with the payment count. A trailing chevron. The whole card is tappable and opens the Statement on this month (route argument from 204).
4. **Follow-ups** as a segmented list (219).
The empty start replaces 2–4 when the store has no entries. Loading uses the stock Expressive `LoadingIndicator`. The collection percentage is **deleted**: the state field, its string, and the bar.

**Blocked by:** #373, #418, #375

**Risk:** low

**Priority:** p2

## Evidence

Read at `2361e4f`:
- `app/src/main/kotlin/com/sadad/app/feature/home/HomeScreen.kt`: `HeroCard` (gradient, `softShadow`, `HeroPanel`, `CollectionBar`, hard-coded `HeroInk` etc.), `OfflineBanner` on `creditSoft`, `FollowUpSection`, `EmptyStart`.
- `HomeViewModel`: `collectionPercent` and its helper.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Q12, Q17, Q18, Q19, Q20, Q30: simpler and less cluttered; no progress bar or percentage; no custom shadow; neutral offline banner.
- This rewrite replaces the earlier "today's hub" version of 210; its today-totals idea is not in this redesign.

## Files

Files you may edit:
- `tools/icons.tsv`
- `app/src/main/res/drawable/ic_cloud_off.xml`
- `app/src/test/kotlin/com/sadad/app/ui/EdgeToEdgeTest.kt`
- `app/src/main/kotlin/com/sadad/app/feature/home/**`
- `app/src/main/res/values/strings_home.xml`
- `app/src/main/kotlin/com/sadad/app/ui/SadadApp.kt`
- `app/src/test/kotlin/com/sadad/app/feature/home/**`
- `app/src/test/kotlin/com/sadad/app/a11y/HomeA11yTest.kt`

## Test first

- `HomeScreenTest`: the hero shows the total and the store-owes line; the month card shows debts, collection and count, and no percentage text; tapping it calls the open-statement callback with this month; the offline banner and the empty start.
- `HomeViewModelTest`: the state has no percentage; the month figures are unchanged.

## Steps

1. Tests red. 2. Hero and month card; delete `HeroCard`, `CollectionBar`, the hero colours and the Home `softShadow` use. 3. Offline banner, LoadingIndicator. 4. Segmented follow-ups. 5. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] No gradient, shadow, bar or percentage on Home
- [ ] Month card opens the Statement on this month
- [ ] No Color(0x…) left in HomeScreen
- [ ] CI `ci-ok` green

## Out of scope

Today totals; analytics.

## Stop and ask the human if

the Arabic month name needs a format the existing date helpers lack.

## Commit

`feat(home): flat hero, month card and segmented follow-ups`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)

