# StreamNova TV roadmap

Approved December 28, 2026. Keep this release order unless the project owner explicitly changes it. The owner cancelled Kids profiles, parental controls and the catalogue dashboard. On December 29, 2026, the owner cancelled Web 1.0. Android 1.9.2 maintenance is released. The 2.0.0 redesign is in private preview. Check the current release feed and project branches for implementation status before resuming work.

| Order | Release | Scope | Status |
| --- | --- | --- | --- |
| 1 | Android 1.9.1 | Adult profiles and TV sync | Released |
| 2 | Android 1.9.2 | Playback and reliability | Released |
| 3 | Android 2.0.0 | Full Android TV redesign | Private preview |
| 4 | Admin 1.0 | Private administration portal and remote diagnostics | Planned |

## 1.9.1 — Adult profiles and TV sync

Keep required adult profile setup, multiple adult profiles and the Single TV, Primary TV and Secondary TV choices. The primary manages shared settings and favourites. Viewing progress syncs both ways.

## 1.9.2 — Maintenance

Keep VPN use optional. Preserve automatic routing with and without a VPN. Never require a VPN for sign-in or playback. Address prolonged Live TV stalls, rewind cleanup, subtitle preferences, SHIELD voice search and sensitive connection errors. Verify the update from 1.9.1 without resetting profiles or TV sync.

## 2.0.0 — Android TV redesign

Use a black and red palette, translucent surfaces, crisp type, cinematic artwork, an expanding floating sidebar and restrained red focus highlights. Cover sign-in, loading and errors, profile selection, Home, the guide, player controls, sports, search, Movies, Series, settings, dialogs and launcher branding. Keep the guide layout. Make discovery rows relevant to the active profile.

Prioritize remote navigation and smooth performance on older Fire TV and Onn devices. Test the separate preview on physical TVs before any stable release. The isolated overlay lives in preview-v2 on the app branch. The production package and update feed remain on 1.9.2 until approval.

## Admin 1.0 — Private administration portal

Unify Overview, Devices, Diagnostics and Announcements. Include update tracking, buffering and crash reports, sync health and service monitoring with appropriate privacy controls. Keep subscription and credit management in the existing provider panel.

## Upgrade behaviour across releases

Offer the latest compatible release directly. Test upgrades that skip versions and preserve completed setup. Only require outstanding essential steps. Keep previous release notes available in What's New without replaying obsolete prompts.

## Project references

- [Android app branch](https://github.com/JoaoCagao7/Strong-EPG/tree/streamnova-tv-app)
- [Published update feed](https://github.com/JoaoCagao7/Strong-EPG/blob/streamnova-tv-app/updates/stable.json)

The roadmap records priorities. Release dates and deployment decisions are separate.
