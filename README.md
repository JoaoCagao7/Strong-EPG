# StreamNova TV

Android TV and Google TV development lives on `streamnova-tv-app`. Production guide automation lives on `main`. The Android build extracts the original project and applies the versioned patches in workflow order.

## Changelog

- **0.7 test** introduced the HLS-first live player and fallback. The owner confirmed smooth live playback on Google TV.
- **0.8 test** added EPG loading percentage, category hiding and restoration, renaming, reordering, favourites and persistent preferences.
- **0.9.0 foundation** includes those changes and adds a signed APK update feed, certificate and checksum validation, and update checks from the sign-in screen and live TV sidebar. Track the release validation and installation procedure in [Signing and releases](SIGNING-AND-RELEASE.md).

## Roadmap

- **1.0** redesigns the homepage and remote navigation and adds a grid guide, search, movies, series, sports and event discovery. Preserve startup caching, fast channel switching and the existing player during the redesign.
- **1.1** adds a bounded rolling on-device buffer for the channel already playing, wall-clock seeking, a Go Live control and configurable storage duration. Reuse the active provider connection. Test channel changes, disconnects, storage exhaustion and recovery on TV hardware.
- Apple TV and iOS follow the Android TV foundation.

### Private 1.0 preview 1

The preview layers a quiet Home screen, favourite and recently watched shelves, and a two-hour grid with category and time navigation onto the v0.9 project. Press Up with the player controls hidden, Guide, or Menu to browse while watching. Back closes the guide. The existing live browser retains its stars, category tools and refresh controls.

The standalone package is `net.streamnova.tv.preview`. It has separate login and preferences and no stable-feed update button. The CI artifact contains an encrypted unsigned build, for private signing and delivery to the owner. The matching private delivery key stays outside Git. Sports aggregation, search, VOD and timeshift are later milestones.

### 1.0 release candidate

The candidate updates the preview package in place. Home opens without starting a stream. The seven destinations share remote navigation. Sports groups matching scheduled event titles and start times and retains channel browsing when the provider supplies no event schedule. Movies, series and search load Xtream catalogues on demand. Live playback uses Up for next, Down for previous and OK for the local clock and guide. Movie playback retains its normal seek controls. The Android TV fixture covers these flows with synthetic data. Physical Google TV validation and comparison with the approved designs precede customer rollout. Local clock-based recording and Go Live remain targeted for 1.1.
