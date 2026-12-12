> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** Upgrade the Compose BOM from 2026.09.00 to 2026.12.00, which pins `androidx.compose.material3:material3` 1.5.0 stable (checked on Google Maven on 2026-12-09). Other Compose libraries move with the BOM. The app looks and behaves the same; only the library versions and any forced compile fixes change. Every redesign ticket builds on this one.

**Blocked by:** None (can start immediately)

**Risk:** medium (every Compose library moves; deprecations can break the build or tests)

**Priority:** p1

## Evidence

Read at `2361e4f`:
- `gradle/libs.versions.toml`: `composeBom = "2026.09.00"`; material3 resolves 1.4.0 (`dependencyInsight`).
- BOM 2026.11.01 and 2026.12.00 both pin material3 1.5.0.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- The owner approved this dependency change (Q10, Q16). Upgrade only the BOM. Do not pin material3 apart from it, and do not add any library.
- Opt in to `ExperimentalMaterial3ExpressiveApi` at the call sites that need it, not module-wide. This ticket needs none, because it adds no Expressive call.
- No visual change in this ticket.

## Files

Files you may edit:
- `gradle/libs.versions.toml`
- `tools/cloud-setup.sh`
- `.github/workflows/android-release.yml`
- `.github/workflows/team-release.yml`
- `app/build.gradle.kts`
- `tools/apk-budget.txt`
- `app/src/main/kotlin/com/sadad/app/ui/**`
- `app/src/main/kotlin/com/sadad/app/feature/**`
- `app/src/test/kotlin/com/sadad/app/**`

## Test first

- No new behaviour. The existing unit, Robolectric and a11y suites are the check. Do not change them, except where a new API forces a mechanical change.

## Steps

1. Bump `composeBom`.
2. Fix compile errors and deprecations caused by the upgrade, with the smallest change each. Leave a deprecation warning for the redesign tickets when fixing it would change the look.
3. If the APK budget check fails only because the library grew, update `tools/apk-budget.txt` and give the new size in the PR.
4. CI green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.
- Context7 (laptop-only) for any material3 1.5.0 API you are not sure of.

## Done when

- [ ] BOM 2026.12.00; material3 1.5.0 on the release runtime classpath
- [ ] No screen changed its look
- [ ] Edits outside the version files are forced compile fixes only
- [ ] CI `ci-ok` green

## Out of scope

Any Expressive API use, theme or colour change (218).

## Stop and ask the human if

the upgrade forces a visible change, or a test needs a behaviour change rather than a mechanical one.

## Commit

`build(app): compose BOM 2026.12.00 with material3 1.5.0`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)