# StreamNova TV roadmap

Approved December 28, 2026. Keep this release order unless the project owner explicitly changes it. The owner cancelled Kids profiles, parental controls and the catalogue dashboard. Continue with Web 1.0. Check the current release feed and project branches for implementation status before resuming work.

| Order | Release | Scope | Status at approval |
| --- | --- | --- | --- |
| 1 | Android 1.9.1 | Adult profiles and TV sync | Released |
| 2 | Web 1.0 | Customer web player | Next |
| 3 | Android 2.0.0 | Full Android TV redesign | Planned |
| 4 | Admin 1.0 | Private administration portal and remote diagnostics | Planned |

## 1.9.1 — Adult profiles and TV sync

Keep required adult profile setup, multiple adult profiles and the Single TV, Primary TV and Secondary TV choices. The primary manages shared settings and favourites. Viewing progress syncs both ways.

## Web 1.0 — Customer web player

Build this before the Android redesign. First verify direct provider playback on iPhone, iPad, Mac and desktop browsers. Test HLS, codecs, HTTPS and cross-origin access. Assess costs before committing to any intermediary streaming service.

Customers should be able to open a URL and use their existing login. Support responsive phone and desktop layouts, Home Screen access, adult profiles, Live TV with an interactive guide, movies, series, favourites, Continue Watching and cross-device sync. Offer fullscreen and picture-in-picture where supported. Establish the shared visual design here.

## 2.0.0 — Android TV redesign

Carry the web player's design language into the TV interface. Prioritize remote navigation and smooth performance on older Fire TV and Onn devices.

## Admin 1.0 — Private administration portal

Unify Overview, Devices, Diagnostics and Announcements. Include update tracking, buffering and crash reports, sync health and service monitoring with appropriate privacy controls. Keep subscription and credit management in the existing provider panel.

## Upgrade behaviour across releases

Offer the latest compatible release directly. Test upgrades that skip versions and preserve completed setup. Only require outstanding essential steps. Keep previous release notes available in What's New without replaying obsolete prompts.

## Project references

- [Android app branch](https://github.com/JoaoCagao7/Strong-EPG/tree/streamnova-tv-app)
- [Published update feed](https://github.com/JoaoCagao7/Strong-EPG/blob/streamnova-tv-app/updates/stable.json)

The roadmap records priorities. Release dates and deployment decisions are separate.
