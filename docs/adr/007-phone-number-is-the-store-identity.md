# ADR-007: The owner's phone number is the Store identity

Status: accepted, not built (2026-12-28)

Owners sign in with their phone number and a one-time SMS code; there is no password. The code is needed only to sign up and to move to a new phone, because a signed-in phone stays signed in. The number, not the first phone, holds authority over the Store. Owners sign up by themselves and get a 14-day trial. Existing stores keep working, add a phone number at next open, and keep the old username login until then. Rejected: a password besides the code (the code is required on a new phone anyway), and a privileged first phone (it can break or be stolen). This changes the identity in ADR-002 from a username chosen by the Sadad team.

## Why

Team-issued usernames and temporary passwords make the team a gate for every new store and every forgotten password. The costs are a dependency on SMS delivery, and that whoever holds the number holds the Store; the Sadad team can change a store's number after checking who is asking.
