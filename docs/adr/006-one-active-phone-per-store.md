# ADR-006: One active phone per Store

Status: accepted, not built (2026-12-28)

A Store has one login and one active phone. Signing in on another phone, confirmed by an SMS code, moves recording to it at once, with no admin approval. The replaced phone sends every entry it holds, then signs out; a phone reported stolen is blocked completely. The server stays able to allow more than one phone, but no screen offers it.

## Why

About nine in ten real stores use one phone. Admin approval blocked a paying store on 2026-12-28 and counted one physical phone twice when it installed the Play app. Per-worker accounts and phone permissions were rejected as work no store asked for.
