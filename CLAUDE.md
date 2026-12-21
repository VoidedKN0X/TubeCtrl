# TubeCtrl

YouTube client without ads, with SponsorBlock, Return YouTube Dislike and DeArrow, in the VKNXWorks Ctrl series. The Android port of TubeCtrl-Linux (Rust/GTK, `~/TubeCtrl-Linux` on the dev PC): same approach (a native InnerTube client, not a WebView wrapper), features, strings and file formats (settings backup `tubectrl-settings` v1, library JSON, `innertube.json`) where Android allows. Kotlin, Jetpack Compose, Material 3, manual DI (`AppContainer`), Media3 ExoPlayer. Template: DocCtrl.

## Layout

- `data/yt/` is pure Kotlin (JVM-tested), a port of TubeCtrl-Linux's `src/yt`: `Json.kt` (serde-like helpers), `Text.kt`, `Models.kt` (field names as Linux's serde), `Parse.kt` (walks answers for known renderer shapes, never ads), `Clients.kt` (player clients, overrides, `YtConfig` for app settings and the `Auth` hook), `InnerTube.kt`, `Player.kt` (streams, client fallback, reachability check), `Dash.kt` (stream choice and DASH manifest), `Watch`, `Search`, `ChannelApi` (+ playlists, Shorts), `Feed` (RSS), `Comments` (+ `Links`, `Captions`), `Me` (signed-in calls, playback reports), `History` (the account's history page: entries, remove/clear/pause tokens), `PlayerJs` (YouTube's player code for account-based fetching: download, cache by version id, yt-dlp/ejs solver script, address rewriting; runs through `JsRunner`), `Fallback` (Piped/Invidious), `Http.kt` (`HttpEngine`, swappable in tests).
- `data/ext/`: SponsorBlock, Return YouTube Dislike, DeArrow. `data/library/`: the library model and ops, imports, the subscriptions feed, the sealed repository. `data/account/`: account, SAPISIDHASH, TV device sign-in, sealed store. `data/settings/`: `AppSettings` (Linux key names) and backups.
- `player/`: `PlayerController` (queue, SponsorBlock, captions, sleep timer, watchdog, resume), `PlaybackService` (media session), `Diag` (opt-in log).
- `work/Notifier.kt`: JobScheduler job for new-video notifications.
- `ui/`: `nav` (tabs Home/Shorts/Subscriptions/Library, watch overlay, mini player), `common` (cards, menus, paged lists, images), `watch`, `shorts`, `subs`, `library`, `search`, `channel`, `playlist`, `settings` (You, Settings, SponsorBlock, sign-in, backups), plus the shared Ctrl `theme`, `components` and `lock`.

## Rules

- `player/JsSandbox.kt` is the `JsRunner` (androidx.javascriptengine: isolated process, no network); the solver is in `assets/solver` (yt-dlp/ejs, hashes as in yt-dlp's vendor list). YouTube's player JS is never committed: `AccountFetchTest.realSolverOnThePinnedPlayer` runs with `TUBECTRL_PLAYER_JS=<pinned file>` and deno. Debug builds read `files/mock.json` (`DebugHooks`) to point the API at a local stand-in with a made-up account.
- Never sign in with a real Google account in tests; live checks (`TUBECTRL_LIVE=1`) use public videos only.
- Rows: pass `onClick =` by name to `GroupRow` (its trailing lambda is `trailing`).
- Strings: `~/ctrl-android-tools/tubectrl-strings.py` + `android-strings.py`; translations from TubeCtrl-Linux's `data/i18n`.
