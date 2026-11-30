# Changelog

## 0.3.0
- Added a real OpenAI-compatible Brain Fusion adapter for saved providers and selected models.
- Added conservative local token estimation helpers; estimates are not represented as provider-reported usage.
- Added SQLite v1-to-v2 migration and local audit-event storage.
- Added FreeModel endpoint to the provider directory.
- Restricted Android cleartext network policy to configured local loopback domains.
- Updated implementation status and build instructions.

## 0.2.0
- Added Master Brain planning, local SQLite knowledge store, GitHub public repository analyzer, connector contracts and Supabase schema.

## 0.4.0 — 2026-11-29
- Hardened OpenAI-compatible Brain Fusion endpoint selection: uses the encrypted-store configured URL and rejects public cleartext HTTP (local bridge HTTP remains supported).
- Tightened task-record updates with an explicit state allowlist, bounded detail size, lookup, and removal operations.
- Added unit tests for context-budget estimation and external-action confirmation / URL policy.
- Reworked Android CI to run unit tests before APK assembly on pushes, pull requests, and manual dispatch.
- Removed automatic GitHub Release publishing and write permissions from CI; builds now produce a downloadable Actions artifact without mutating repository releases.
