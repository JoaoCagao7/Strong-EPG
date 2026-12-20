# StreamNova TV 1.8 performance preview

Keep 1.7.5 on the stable feed. The separate Android TV preview has its own login, settings and history. No public preview or stable rollout from this checklist.

- [x] Share one automatic profile across artwork, guide, motion, buffering and Multiview. Preserve full-screen quality and existing explicit playback preferences.
- [x] Show the effective profile, heap, trim count and artwork use in Settings → Performance. Limit manual requests when memory is constrained.
- [x] Avoid redundant artwork downloads and stale card updates. Bound the decoded cache and saved thumbnails.
- [x] Reuse eligible search candidates while typing. Keep remote Up from every first-row result to the active filter.
- [x] Coalesce rapid guide requests. Limit guide windows on lower-memory devices.
- [ ] Compare 1.7.5 with staged 1.8 using the same Android TV 9 fixture. Record cold process starts, memory and search. Check the saved login and favourites, VPN routing and profile changes.
- [ ] Exercise the isolated preview on Android TV 16 with the large guide, navigation, media, Multiview and upgrade fixtures.
- [ ] Check an older Fire TV Stick and an onn. 1080p stick with the same account and library as 1.7.5. Repeat cold starts, hold Down in the guide, return from playback and search during refresh. Check long-session memory and switching between apps.
- [ ] Check a SHIELD on Automatic and Premium. Compare art, repeated channel changes, full-screen UHD playback and concurrent streams on real hardware.
- [ ] Review any regressions and device results before approving rollout. Playback feature work and the visual redesign stay separate.

Timing from a synthetic provider measures local behaviour only. Android process launch, in-app Home preparation, and live provider latency are distinct measurements.
