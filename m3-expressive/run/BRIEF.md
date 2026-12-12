# Implementer brief (M3 Expressive run, 2026-12-12)

Pointers (absolute; .scratch is not in worktrees):
- Spec: /home/jade/sadad/.scratch/m3-expressive/spec.md
- Decisions (win over spec): /home/jade/sadad/.scratch/m3-expressive/GRILL.md
- Ticket: GitHub issue on Abdalrahman-py/sadad (`gh issue view N --repo Abdalrahman-py/sadad`). Its "Files you may edit", "Test first", "Steps", "Done when" rule.
- Repo rules: AGENTS.md in your worktree. GLOSSARY.md for terms.
- Notes from earlier tickets: /home/jade/sadad/.scratch/m3-expressive/run/notes/ (read any that exist; add one short <ticket>.md with facts the next ticket needs).

Base: the integration branch `m3-expressive` (local ref; the parent tells you its sha). SDK platform 37.1 is installed locally. Worktrees have no local.properties: export ANDROID_HOME=/home/jade/Android/Sdk for Gradle.

Rules:
1. Work only in your given worktree. Confirm `git merge-base --is-ancestor <base> HEAD`; if not, `git reset --hard <base>` (fresh worktree only).
2. Call the Skill tool with `tdd` to build the ticket.
3. NEVER run ./tools/check.sh (any section). Only single-class tests: `./gradlew ... --tests <Class>`. 7 GB laptop: wrap every Gradle run in `flock /home/jade/sadad/.scratch/m3-expressive/run/gradle.lock ./gradlew ...`. Robolectric needs JDK 21 (see AGENTS.md / docs). Heavy suites run in CI.
4. Edit only files the ticket allows. If you need another file, stop and report it; do not edit it.
5. No PR, no issue edits. You may push only your own ticket branch (`git push -u origin ticket-NNN`). Commit on your branch (conventional message, end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`).
6. Before reporting done, merge the base branch tip into your branch (`git fetch` not needed; local ref) and fix conflicts.
7. Report in 5 lines max: branch, head sha, tests run and result, files outside scope needed (if any), open risks.

## CI as the test runner (from 2026-12-12 afternoon)
- Local Gradle is slow under the lock. Use it sparingly: the red run and the green run of your own new test class, nothing more.
- For everything else, push your branch and run CI on it: `gh workflow run android-ci.yml --repo Abdalrahman-py/sadad --ref ticket-NNN`, then find the run (`gh run list --repo Abdalrahman-py/sadad --branch ticket-NNN --workflow android-ci.yml --limit 1`) and wait with `gh run watch <id> --repo Abdalrahman-py/sadad --exit-status` in the background.
- CI runs every unit test, so it catches tests outside your list that your change breaks. Report those as file:line plus the fix; do not edit them.
- Report done only with a green `android` job on your final head, or with the failing test names.
