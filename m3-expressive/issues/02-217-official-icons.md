# 217: Every app icon is an official Material Symbols Rounded file

Labels: ready-for-agent, priority:p2

> This issue is the ticket. Status is in the labels; how to claim, branch, test and open the PR: [`docs/agents/cloud-sessions.md`](https://github.com/Abdalrahman-py/sadad/blob/main/docs/agents/cloud-sessions.md). Written from the owner's M3 Expressive grill on 2026-12-09. Spec: `.scratch/m3-expressive/spec.md`; decisions: `.scratch/m3-expressive/GRILL.md` (Q-numbers below point there).

**What to build:** All icons come from Google's official Material Symbols set (Rounded style), committed unchanged, and none is drawn or edited by hand. A small repo script fetches an icon by name and fill (0 or 1) into `res/drawable`. It records each icon in a manifest: drawable name, symbol name, fill, and source URL. Every current `ic_*` drawable is replaced by its nearest Symbol under the **same drawable name**, so no Kotlin caller changes. Each bottom-bar tab also gets a fill-1 version for its selected state (the shell ticket wires these in). A style-scan test fails on any `ic_*` drawable missing from the manifest. AGENTS.md gains the rule.

**Blocked by:** None (can start immediately)

**Risk:** low (asset swap; same names)

**Priority:** p2

## Evidence

Read at `2361e4f`:
- 43 drawables in `app/src/main/res/drawable`, of unknown origin: `ic_activity`, `ic_alert` … `ic_whatsapp`, plus the logo and launcher files.
- `app/src/test/kotlin/com/sadad/app/ui/StyleScanTest.kt` is the existing source-scan seam.

## Context

Decisions already made by the owner (do not reopen them; stop and ask if one looks wrong):
- Icons come only from original libraries, nothing drawn (Q7, Q9): option (a), the Material Symbols Rounded Android XML from Google, with no new dependency.
- Source: the official `google/material-design-icons` repo (`symbols/android/<name>/materialsymbolsrounded/<name>_24px.xml`, and `_fill1_` for filled). Check that path first. If it differs, use the official fonts.google.com Android download.
- The WhatsApp icon is not in Material Symbols. Use WhatsApp's official brand glyph unchanged, and record its source in the manifest.
- Launcher icons and `sadad_logo*` are outside this rule and stay.
- Keep the drawable names. Directional icons (back, chevrons) must mirror in RTL as today (`autoMirrored`).

## Files

Files you may edit:
- `tools/icon.py`
- `tools/test_icon.py`
- `tools/icons.tsv`
- `app/src/main/res/drawable/ic_*.xml`
- `app/src/test/kotlin/com/sadad/app/ui/StyleScanTest.kt`
- `AGENTS.md`

## Test first

- `tools/test_icon.py`: the script builds the right URL for name and fill, writes the file under the drawable name, and appends one manifest row. Use a fake fetch, no network in tests.
- `StyleScanTest`: a new test fails when an `ic_*` drawable has no manifest row. Red first, by adding the test before the manifest.

## Steps

1. Tests red.
2. `tools/icon.py <drawable-name> <symbol-name> [--fill 1]` downloads, writes the file and appends to `tools/icons.tsv`.
3. Map each current `ic_*` to a Symbol and put the mapping table in the PR body for the owner to check. Fetch them all.
4. Fetch fill-1 versions for the four tabs (`ic_home_fill`, `ic_people_fill`, `ic_activity_fill`, `ic_store_fill`) and `ic_add_circle_fill`.
5. Add an AGENTS.md rule: "Icons: only through `tools/icon.py`; never draw or edit vector path data."
6. Green.

## Skills

- `tdd`; `code-review` with this ticket as the spec.

## Done when

- [ ] Every ic_* file is byte-identical to its official source (the manifest URL)
- [ ] Script, manifest, style-scan rule and AGENTS.md rule present
- [ ] Symbol mapping table in the PR
- [ ] CI `ci-ok` green

## Out of scope

Wiring the fill variants into the nav bar (202); new icons for new UI (each screen ticket fetches its own with the script).

## Stop and ask the human if

no Symbol is close to a current icon, or the official WhatsApp glyph cannot be sourced.

## Commit

`feat(app): every icon is an official Material Symbols Rounded file`

---
🤖 Generated with [Claude Code](https://claude.com/claude-code)
