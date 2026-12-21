# StreamNova TV 1.8 performance preview

1.8.0 (code 39) is approved for stable rollout through the signed updater. The separate preview remains private. Physical device checks remain open.

- [x] Share one automatic profile across artwork, guide, motion, buffering and Multiview. Preserve full-screen quality and existing explicit playback preferences.
- [x] Show the effective profile, heap, trim count and artwork use in Settings → Performance. Limit manual requests when memory is constrained.
- [x] Avoid redundant artwork downloads and stale card updates. Bound the decoded cache and saved thumbnails.
- [x] Reuse eligible search candidates while typing. Keep remote Up from every first-row result to the active filter.
- [x] Coalesce rapid guide requests. Limit guide windows on lower-memory devices.
- [x] Compare 1.7.5 with staged 1.8 using the same Android TV 9 fixture. Record cold process starts, memory and search. Check the saved login and favourites, VPN routing and profile changes.
- [x] Exercise the isolated preview on Android TV 16 with the large guide, navigation, media, Multiview and upgrade fixtures.
- [ ] Check an older Fire TV Stick and an onn. 1080p stick with the same account and library as 1.7.5. Repeat cold starts, hold Down in the guide, return from playback and search during refresh. Check long-session memory and switching between apps.
- [ ] Check a SHIELD on Automatic and Premium. Compare art, repeated channel changes, full-screen UHD playback and concurrent streams on real hardware.
- [ ] Review regressions and device results after rollout. Playback feature work and the visual redesign stay separate.

Timing from a synthetic provider measures local behaviour only. Android process launch, in-app Home preparation, and live provider latency are distinct measurements.

## Preview 1 results · December 20, 2026

[Android TV validation run](https://github.com/JoaoCagao7/Strong-EPG/actions/runs/50598158559) passed at revision `f53eb715dc21c347f5b9baec3d88ec3e65f6ea3c`. Preview 1 uses version code 38. The production variant, code 39, was staged solely for in-place upgrade testing. The stable version at the time of testing was 1.7.5, code 37.

### Android TV 9

Same emulator, local provider with 33,000 films and 12,000 series, baseline first. Search timing covers the UI interaction through the expected result. The UI probe polls at 200 ms intervals. Treat small timing differences as inconclusive.

| Measurement | Public 1.7.5 | Staged 1.8.0 |
| --- | ---: | ---: |
| Median process start, 3 launches | 175 ms | 190 ms |
| Home memory, PSS | 32,876 KB | 33,201 KB |
| Series while movies were blocked | 752 ms | 755 ms |
| Refine a title | 273 ms | 276 ms |
| Search after restart with saved catalogues | 556 ms | 531 ms |
| Open movie poster results | 273 ms | 268 ms |
| Search memory, PSS | 76,017 KB | 56,824 KB |
| Requests for one shared image on six posters | 6 | 1 |

Memory after search fell by 25% in this run. Startup took 15 ms longer and Home used 325 KB more. Recheck both on physical devices. A [prior comparison](https://github.com/JoaoCagao7/Strong-EPG/actions/runs/50597550646) with the same app code saw 521 vs 326 ms for saved search and 69,351 vs 56,167 KB for search memory. That run stopped when an automated screen tap failed in Settings. The successful run uses remote navigation to select the mode, restarts the app, confirms Lightweight persisted and restores Automatic.

The signed upgrade preserved the login and favourite. VPN connect and disconnect selected the expected routes. Each first-row poster returned to the active filter with Up. Search recovered a truncated response without redownloading the saved library after restart.

### Android TV 16

The isolated test installation exercised 15,004 channels, 120,032 programmes and 150 categories per catalogue. It passed guide navigation, remote scrolling, live channel changes, rewind, Multiview, watch history, episode autoplay, recap markers and account isolation. A local 3840 × 2160 HEVC Main video rendered. The staged upgrade retained the account, favourite category and app UID. The simulated update prompt supported postponement.

The preview APK was signed separately with the StreamNova signing identity. The emulator used the same preview build with a disposable test signature. Live service latency, physical decoder limits, memory pressure over a full session and thermal behaviour remain unverified.

## Device trial

Start with Automatic in Settings → Performance and note the active profile. Use the same network, channel list and query on both versions. Record three launches, time to the first playable result, and any missed remote presses. Repeat scrolling and channel changes after 30 minutes of playback. Check the app heap and artwork use before and after leaving the app. Separate provider delays from slow screen changes. Repeat a problem on Lightweight to check whether it is sensitive to resource limits.
