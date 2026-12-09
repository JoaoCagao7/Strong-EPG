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

### 1.0 release candidate

The candidate updates the preview package in place. Home opens without starting a stream. The seven destinations share remote navigation. Sports groups matching scheduled event titles and start times and retains channel browsing when the provider supplies no event schedule. Movies, series and search load Xtream catalogues on demand. Live playback uses Up for next, Down for previous and OK for the local clock and guide. Movie playback retains its normal seek controls. The Android TV fixture covers these flows with synthetic data. Physical Google TV validation and comparison with the approved designs precede customer rollout. Local clock-based recording and Go Live remain targeted for 1.1.

#### RC5 device preview

Movies and Series each have a horizontal category strip with a pinned **Browse all** shortcut. Use Left or Right and OK on the strip, or search the vertical category list. Favourites appear first. Settings → Manage categories stores visibility, names, order and favourites separately for live channels, movies and series. Settings also contains guide refresh, diagnostics and update information. Live TV uses the extra width for channel names and programme listings.

Sports prepares league and broadcast lists on a background thread. Guide refresh reads and writes compressed schedule snapshots incrementally, reuses parsed timestamps and hides progress immediately on completion. Sign-in uses the configured StreamNova service. Existing accounts keep their saved server. Movie and episode playback can try another decoder exposed by Android. An explicitly labelled HD alternative is offered when the catalogue contains one unambiguous title match. Episode fallback additionally requires the same season and episode number.

The RC5 test uses 15,004 synthetic channels, 120,032 programme records, and 150 categories per media catalogue. It exercises guide parsing, category search, live tuning and HD fallback from deliberately unplayable media. Final acceptance requires Sports and representative Strong 4K titles on the physical Google TV. The stable update feed continues to serve foundation v0.9.

#### RC6 Sports preview

Sports features a currently airing event, or the next scheduled event on a quiet day. On now, Later today and Tomorrow use horizontal event cards. Select a current event to choose a broadcast. Upcoming events show local airtime. Named provider event channels without a reliable time are marked separately. Filters include Portuguese Sports and competition filters within Soccer. The artwork represents the sport. Event titles and airtimes come from the guide. Grouping uses normalized matchup titles and equal start times. The stable customer feed continues to serve v0.9.

#### RC7 customer-release preview

Home opens with the match centre and the TV guide. Personal shelves appear after customers favourite or watch a channel. Settings → Manage categories offers bulk hide and restore for each catalogue. Selections survive filtering. Individual categories support Rename category and Restore original name.

Sports shows competition marks and matchups, with matchweek and the provider’s original listing in event details. Soccer includes the UEFA competitions. The app prepares the schedule in the background, reuses it when returning to Sports and restores it on restart. The private cache binds stream IDs to the active account, lineup and hidden categories. Timings in the emulator log distinguish rebuilding, disk restoration and opening an already prepared page.

Install RC7 over StreamNova Preview. Customer release approval follows remote and startup checks on the physical TV. The production package upgrade test installs over the signed 0.9 release and checks the saved account and category preference.

#### 1.1 playback preview

During full-screen live HLS playback, one worker downloads complete segments into an app-private rolling playlist. The player reads the local copy while the worker follows the live edge, including while paused. Settings → Playback selects Off, 10, 30 or 60 minutes. A 512 MB cap can shorten the available window. Channels using separate audio playlists, encryption, byte ranges or fragmented MP4 use direct playback in this preview. Leaving the player, entering Multiview or changing channels ends that recording session.

Open Multiview from the player controls and add up to three channels. Focus chooses the audible feed. OK expands a tile, and Back restores the grid. Live TV, Sports and Favourites filters use visible channels. Concurrent feeds depend on the account allowance and the device decoders.

Home includes a permanent favourites section and displays guide loading progress until completion. Category management opens with bulk actions above the list. The customer package checks the stable manifest on start and offers newer releases through the existing verified installer. The preview stays on its separate distribution channel.

#### 1.1.1 customer update

The live player displays the scheduled programme’s start and finish and marks the retained recording in red. Without a schedule it displays the local buffer’s clock range. Seeking stays within captured footage. Settings → Playback offers 5, 10 or 30 seconds per remote seek, with 10 seconds as the default.

Multiview’s channel picker shares the Live TV category list, including favourite channels, custom names, ordering and hidden groups. Settings → Help explains the player, Multiview, categories, guide and updates.

#### 1.2.0 customer update

Live TV scrolls continuously through the selected category. Hold OK on a channel to play it, toggle its favourite, or open the guide at that channel. The live player also has a favourite button.

Movies and Series have separate Favourites and Recently watched rows. Open a movie or season to choose playback. After partial playback, Resume shows the saved time and Start over begins at zero. Episode progress is independent. History and progress are local to the provider account on this installation. Removing a recently watched entry keeps its favourite and saved position. Opening Home starts no streams.

Universal search keeps the query when switching between All, Live TV, Series and Movies. Programme matches include the broadcaster and airtime. A future listing can open the currently live channel.

In Settings → Manage categories, choose a library and its sort order. Custom keeps the saved ordering within favourite and regular categories. Alphabetical uses the displayed names and Playlist order follows the provider. Choose Move to position to place a category directly. Hide multiple and Restore multiple retain selections across searches. Press Right from the list to reach the action buttons. Back offers to keep or discard pending selections.

#### 1.2.1 customer update

Remote focus uses a crimson fill and white outline on StreamNova controls. Movies and Series use a continuous five-column poster grid that recycles offscreen cards. Back from a title returns to the same poster. Search uses the same grid.

Settings → Manage categories opens a full-screen list. Choose Select multiple and press OK to mark categories. Press Right or use Actions above the list to move, hide or restore the selection. Choose Move together, then select the category to place the group above, or choose Move to end. The group retains its displayed order, including when its members are favourite categories. Placing it saves a custom order. Back from the destination picker keeps the selection, and leaving with pending changes offers a discard choice.

#### 1.2.2 customer update

In Movies and Series, press Left or Right to browse categories, OK to select, Up to return to the section tab and Down to enter the posters. Browse all still opens the searchable category list.

Settings → Manage categories lists the visible categories for each library. Open **Hidden categories** to find previously hidden entries and restore one or several. The number beside the shortcut is specific to Live TV, Movies or Series.

Sports → Soccer → **Liga Portugal** groups Portuguese league fixtures by airtime. The Portuguese channels row includes available Benfica TV, RTP 1 and 2, Portuguese DAZN and Sport TV feeds even when the guide has no match listed. Hiding a source category also hides its channels here.

#### 1.3.0 customer update

Live TV reads sports matchup or session details from the tuned station’s XMLTV listing while browsing. Programme titles, subtitles and clear descriptions can identify the event. Focus a channel to give its listing two lines. Listings with no identifiable competitors or session retain their guide title.

Under Settings → Manage categories, open Live TV, Movie or Series categories. Choose Select multiple, mark at least two visible source categories, then select Actions → Merge selected and enter a name. The merged list sorts its contents alphabetically using natural number order. Repeated provider IDs appear once and distinct feeds stay selectable. Select the merged category to rename it, edit its sources or unmerge it. The group belongs to this account and library on this device. Folding source categories into a group keeps their channels eligible for Sports. Hiding the group hides its sources until restored.

#### 1.4.0 customer update

Live channel labels omit recognized country and language prefixes such as `CA EN:` and `PT |`. The app keeps the full provider name for text search, EPG matching and classifying sports channels. City, station number and feed details remain visible.

Open **Settings → Manage categories**, choose a library and select **Choose what I see**. Start with the current selection or choose **Start empty**. Use a country filter or search, then tick individual categories or select the whole filtered list. **Other** includes unrecognized prefixes and mixed-country merged groups. Press Right from a category to review the full set and the number hidden. Save applies the selection to that library on this device. **Undo visibility** restores the previous selection. In the Live TV sidebar, hold OK on a provider or merged category to move it to the top or hide it.

Press OK during live, movie or episode playback to see the current video resolution alongside the controls. The badge uses the player's measured video dimensions and a quality label, including after switching to a lower-resolution feed. It disappears with the controls and stays hidden while dimensions are unknown.

#### 1.4.1 customer update

The TV guide is due for refresh two hours after its last successful download. StreamNova checks when you return to browsing and every 15 minutes while browsing. A stale fallback keeps the 30-minute retry delay. The channel list keeps its four-hour schedule. Use Settings → Guide & refresh → Refresh TV guide for an immediate check.

[Android TV upgrade and navigation tests for 1.4.1](https://github.com/JoaoCagao7/Strong-EPG/actions/runs/48229075060)

### Customer installation

Open Downloader on Google TV or Android TV and enter the stable APK address below.

https://github.com/JoaoCagao7/Strong-EPG/releases/latest/download/tv.apk

Existing v0.9 customers can choose **Check for updates** once. Versions 1.1 and later check when opened. Android asks the viewer to approve installation. Preview testers install the customer app once to join this update channel.
