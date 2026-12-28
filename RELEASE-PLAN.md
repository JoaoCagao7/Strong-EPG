# StreamNova TV 1.9.1 — Household sync

The primary TV controls category order and visibility, favourites and shared playback preferences. A mirrored TV can send watch progress back. Its original local setup is retained for restoration. Sync is opt-in.

This preview has its own application ID to protect existing installs. It is based on the last household build before Kids. The regular release stays on 1.9.0. Profile selection, Kids controls, catalogue export and the review integration are reserved for 1.9.2.

## Verification

The Android TV job builds the app before injecting the test activity. It uses two isolated TV stores and a temporary local service. Verify service access from a TV without browser sign-in before testing with real accounts. The staging host is private.

Before rollout, verify a primary and a mirror on physical devices, including older Fire TV and Onn hardware. Check restart, offline recovery, movie and episode resume in both directions, category changes, favourites, local playback settings, disconnect and restoration. No automatic publication from this branch.
