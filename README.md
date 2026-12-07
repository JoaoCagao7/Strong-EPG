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
