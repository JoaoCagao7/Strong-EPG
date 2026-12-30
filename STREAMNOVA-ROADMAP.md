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

### Remaining Android 2.0 timeline

Revised December 30, 2026. Preview 6.2 is the baseline. Preview 6.1 introduced Sports Hub and Preview 6.2 added provider-dependent Trending rows in Movies and Series. Week ranges are planning estimates from the start of the next development cycle. Allow extra time if physical device testing uncovers regressions.

| Target | Milestone | Work and acceptance checks |
| --- | --- | --- |
| Week 1 | Preview 7 · Live TV | Measure time to first picture, stalls and recovery, especially during the first five minutes on Onn 4K Pro. Compare rewind on and off. Tune buffering, retry stalled streams and offer verified alternate broadcasts of the same event. Check quick switching, recent channels and player controls. |
| Week 2 | Preview 7.1 · Live rewind | Test pause, resume, seeking through the buffered part of the current channel and Go Live. Show the actual available window. Keep the session while browsing the guide. Clear it on channel change and clean up temporary files on exit. Fall back to live playback if storage runs low or the stream cannot support rewind. |
| Week 3 | Preview 8 · Settings and Search | Finish settings, grouped search results, profile management, dialogs, loading, errors and notifications. Check voice search, subtitles, focus and Back behaviour. Refine startup, artwork transitions, service branding, clock, progress and buffering indicators. Respect reduced motion. |
| Week 4 | Preview 8.1 · Home and libraries | Personalize Home per profile. Improve next-episode countdowns, collections and Continue Watching controls including individual removal and clear all with confirmation. Refresh catalogues in the background, limit cache use and measure large-library performance. |
| Week 5 | Preview 8.2 · Sports and Multiview | Extend the calendar where guide data permits. Test two to four streams within account and device limits. Check active audio, expanding, returning and replacing feeds. Protect single-stream playback if extra streams fail. |
| Week 6 | Preview 9 · Release candidate | Run physical device tests, regression checks and upgrade rehearsals from 1.9.2 and earlier supported builds. Verify profiles, sync, favourites, history and settings survive. Test failed updates and recovery before requesting approval. |
| After approval | Android 2.0 stable | Publish only after playback and upgrade checks pass. Admin 1.0 follows. |

### Live TV release checks

- Compare 1.9.2 and the candidate using the same channels and network. Include a high-bitrate sports broadcast, repeated channel changes, a controlled interruption and at least one uninterrupted hour per target device. Prioritize Onn 4K Pro, the Onn 1080p stick and older Fire TV hardware.
- Record startup time, stall count and total stalled seconds, recovery time, audio sync and storage use. Investigate every repeatable player-caused stall. Separate upstream outages from app failures with privacy-safe diagnostics.
- Rewind stores only what the TV has buffered since tuning in. Test the existing 10, 30 and 60 minute targets against the storage cap and verify the oldest available point, pause, repeated seeks and return to live. Strong has no provider catch-up.
- Keep watched titles available for replay. Removing a progress entry must leave the title in its library. Exclude automatic watched-title hiding, a sleep timer, provider catch-up and external live scores. Keep guide-based live indicators.

## Admin 1.0 — Private administration portal

Unify Overview, Devices, Diagnostics and Announcements. Include update tracking, buffering and crash reports, sync health and service monitoring with appropriate privacy controls. Keep subscription and credit management in the existing provider panel.

## Upgrade behaviour across releases

Offer the latest compatible release directly. Test upgrades that skip versions and preserve completed setup. Only require outstanding essential steps. Keep previous release notes available in What's New without replaying obsolete prompts.

## Project references

- [Android app branch](https://github.com/JoaoCagao7/Strong-EPG/tree/streamnova-tv-app)
- [Published update feed](https://github.com/JoaoCagao7/Strong-EPG/blob/streamnova-tv-app/updates/stable.json)

The roadmap records priorities. Release dates and deployment decisions are separate.
