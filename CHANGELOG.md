# Changelog

What changed in each TubeCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/TubeCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.1.4 (2026-12-18)

### Added
- **Sync watch history with YouTube** (Settings › YouTube connection, only when you're signed in, off by default). When on, YouTube records what you watch here and how far, so you can continue on another device such as the YouTube app on a TV: reported shortly after a video starts, once a minute while it plays, when you pause and when you stop. Never for Shorts or live streams. A video opened from a list that shows how far you got on YouTube starts there, unless this phone has its own position for it.
- **YouTube's robot check explained.** When YouTube refuses a video with "Sign in to confirm you're not a bot", TubeCtrl now says so in plain words, and **What you can do** lists what helps: turn off or switch your VPN, another network, another player client, a newer client list or a fallback instance.

### Changed
- **If you are signed in: TubeCtrl no longer reports what you watch to YouTube unless you turn on the new switch.** Until now it did so whenever you were signed in and "Watch history" was on, although that switch said "on this phone only". Turn on "Sync watch history with YouTube" to keep your YouTube history and resume positions up to date.
- The player client that worked last is remembered across restarts, so a client YouTube refuses isn't tried first every time you open the app.

### Not in this version
- Fetching videos *with* your Google account (which would get around the robot check) is not possible yet: YouTube only accepts an account on clients whose video addresses have to be unscrambled with its own player code, which TubeCtrl can't run so far. Being signed in therefore doesn't lift the robot check.

## v0.1.3 (2026-12-17)

### Fixed
- **Shorts: no black flash after a swipe.** The still stays in front until the video's first picture is there, and the next Short is prepared while you watch, so it starts sooner.
- **Choosing a quality (or sound only, or another audio track) while paused** no longer starts playing by itself; also not after a connection problem.
- **1440p and 2160p are really played when you choose them.** They only exist in AV1, and TubeCtrl quietly kept 1080p. A phone without an AV1 chip may stutter there.
- When YouTube refuses a video's address (often when continuing halfway), TubeCtrl asks for a new one right away instead of retrying the old one: seconds less waiting, and no "Playback got stuck" after the first refusal.
- The screen stays on while a video plays in the mini player too.
- A switch's explanation is never cut short; stat tiles don't break words in two and are the same height; sideways, the tab names keep clear of the screen's edge; single-line texts end in an ellipsis or shrink instead of being cut off.

### Faster, easier on the battery
- While a video plays only the time and the seek bar are redrawn, not the whole page. A paused video no longer wakes the phone four times a second.

### Security
- Only TubeCtrl, Android itself and media controllers you allowed can control playback; other apps can't any more.
- The Google sign-in window only opens Google's and YouTube's own pages. A Google account that signs in through another company's page (work or school sign-in) can't be used there; signing in with a code still works.
- The sign-in screens never show in screenshots or screen recordings. A copied sign-in code leaves the clipboard after a minute, and copied text has no preview.
- The keyboard is asked not to learn from what you type in TubeCtrl. Words it already knows are still suggested.
- A library used for playback (Guava) is updated to a release without a known flaw; TubeCtrl was not affected by it.
- Releases are signed with APK Signature Scheme v3 as well as v2, with the same key: updates install as before.

## v0.1.2 (2026-12-15)

### Fixed
- **YouTube links opened from another app now always open**, also when Android had closed TubeCtrl in the background (it used to come back on the last tab without the video).
- **Picture-in-picture** now starts when you go home while a video plays (also with a swipe home), instead of the video pausing.
- A quick double tap on Back (or Back while a screen is still closing) no longer leaves an empty screen.
- **Sideways**, the screens keep clear of the navigation buttons and the camera cutout.
- With large text or display size, the tab bar no longer squeezes a tab out of sight; the label of the current tab gives way instead.
- The stat tiles on the You page no longer break a word in two ("SUBSCRIPTIO-NS"); a long word gets smaller instead.
- No empty line under a video's title when YouTube gives no details for it (Shorts in Explore).

### Changed
- The floating tab bar sits 16 dp lower, closer to the bottom edge, as in every Ctrl app.

## v0.1.1 (2026-12-15)

### Fixed
- **The screen no longer turns off while you watch Shorts:** it stays on while a Short plays (as on the watch page) and may turn off again when it's paused or you leave Shorts.
- **Shorts no longer play under the tab bar:** the video and its buttons end above the floating bar and below the status bar.

## v0.1.0 (2026-12-15)

The first Android version of TubeCtrl, the Ctrl series' YouTube app without ads (until now only on Linux phones).

### New
- **YouTube without ads**, through YouTube's own InnerTube API like NewPipe and yt-dlp: several player clients tried in turn, a newer client list loadable from a file, and an optional Piped or Invidious fallback.
- **Watch page** like YouTube's app: description with clickable times, links and hashtags, chapters, likes and dislikes, share, Watch later, save to a playlist, sound only, the channel with Subscribe, comments, the queue and related videos with Autoplay.
- **Player:** up to 1080p H.264 or 4K AV1 with separate limits on Wi-Fi and mobile data, dubbed audio tracks, speed, captions (also translated), sleep timer, resume, gestures, full screen, mini player, picture-in-picture, and background playback with the notification and lock-screen controls (off unless you turn it on).
- **SponsorBlock** per category with skip notice and Undo, highlight, markers on the seek bar, and the time it saved you; **Return YouTube Dislike**; **DeArrow** titles and thumbnails.
- **Shorts** in a full-screen vertical player; **Home** with continue watching, new from your subscriptions, "Because you watched" and Explore; **search** with suggestions and filters; **channels**, **playlists** and **comments**.
- **Your library** on the phone, encrypted: subscriptions with new-video notifications, history, playlists, Watch later, saved playlists; import from YouTube Takeout, NewPipe, FreeTube and LibreTube; export and restore (the same files as TubeCtrl for Linux).
- **Optional Google sign-in** (Google's page in TubeCtrl or a TV code) for your recommendations, feed, history, playlists, likes and subscriptions.
- **Settings backup** in the same format as TubeCtrl for Linux, the **app lock** with PIN and fingerprint, **Hide in screenshots** and **Hide in recent apps**.
- English, Dutch, French and German.
