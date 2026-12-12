# 225 (draft, owner approved the follow-up 2026-12-12): A pending Quick Add entry shows in the contact balance during its undo window

Status: draft, not published. Owner chose "follow-up ticket" over fixing in the M3 run.

## Evidence
- Ticket 203 (#374, merged to m3-expressive 9d01dcd): the Pending entry is a held outbox row (ticket 181) for the undo window.
- Held rows are not counted in balances, so after a save from a contact's page the page shows the old balance until the window ends. Spec (m3-expressive spec.md, Quick Add section) wants the new balance visible at once.
- Notes: .scratch/m3-expressive/run/notes/203.md.

## To decide before publishing
- Files: the person-ledger/summary read path that skips held rows (find it; memory says the phone summary already includes queued entries through one read path).
- Test first: save from a contact -> balance includes the held amount; undo -> balance returns.
- Skills: tdd, code-review, diagnosing-bugs.
