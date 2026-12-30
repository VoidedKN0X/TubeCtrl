# TubeCtrl

**YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow built in.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/TubeCtrl?label=download)](https://github.com/VoidedKN0X/TubeCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) ![Ad-free](https://img.shields.io/badge/ads-none-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

TubeCtrl talks to YouTube's own InnerTube API, the way NewPipe, yt-dlp and rustypipe do, and plays the video's own streams with Android's Media3 player. It never requests or plays an advert: the ad parts of YouTube's answers are never read. No Google account is needed; signing in is optional. Your library (subscriptions, history, playlists, Watch later) stays on your phone.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks. It's the Android version of [TubeCtrl for Linux phones](https://github.com/VoidedKN0X/TubeCtrl-Linux), with the same features where Android allows, and the same settings and library files.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/TubeCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Screenshots

<p>
<img src=".github/assets/screenshots/1-player.png" width="200" alt="Player">
<img src=".github/assets/screenshots/2-search.png" width="200" alt="Search">
<img src=".github/assets/screenshots/3-subscriptions.png" width="200" alt="Subscriptions">
<img src=".github/assets/screenshots/4-library.png" width="200" alt="Library">
</p>

## Features

**Watching**
- **Watch page** laid out like YouTube's app: the video stays on top; below it one scrolling page with the title, views and date (**...more** opens the description with clickable times, links and hashtags, and the chapters), likes and (Return YouTube Dislike's) dislikes, share, Watch later, save to a playlist, sound only, open on youtube.com, the channel with **Subscribe** and the bell, comments, the queue and related videos (Shorts in a shelf) with **Autoplay**
- **Quality** up to 1080p (H.264, decoded by the phone's hardware) or 4K (AV1), separate limits on Wi-Fi and mobile data. Picture and sound come as separate DASH streams that play in sync (TubeCtrl writes the manifest, like NewPipe), so seeking is quick and fetches only what it needs
- **Dubbed audio tracks**, **playback speed** 0.25×-3×, **captions** (real or auto-generated, or YouTube's translation into your language) in the size you set, a **sleep timer** (minutes or at the end of the video), and **resume** where you left off
- **Live streams** and premieres; **Shorts** in a full-screen vertical player (swipe up for the next, down on the first one for new ones, tap to pause, like and dislike, the description, comments, share, subscribe), and **Auto-scroll Shorts** if you like: the next one comes by itself when one ends
- **Mini player** above the tab bar on every screen (tap to go back, × or a swipe down stops), **picture-in-picture** when you leave TubeCtrl while a video plays, and **sound only**
- **Background playback** with the notification, lock-screen and headset controls (off unless you turn it on: without it, leaving TubeCtrl pauses, like YouTube without Premium)
- **Gestures:** double-tap a side to skip, drag sideways to seek, swipe down to minimise, swipe up for full screen; full screen by button or by turning the phone
- **Never an endless spinner:** expired stream addresses are renewed by themselves, a stuck start is retried (then with fresh addresses), a hardware decoder that gives up is replaced by a software one

**SponsorBlock** (sponsor.ajay.app), like Morphe/ReVanced: per category (sponsor, unpaid/self promotion, interaction reminder, intro, endcards, preview/recap, non-music, filler, highlight, exclusive access) skip automatically, skip once, show a skip button, only mark it on the seek bar, or ignore it; mute segments; **Jump to highlight**; whole-video labels; coloured segments and chapter gaps on the seek bar; a skip notice with **Undo**; minimum length; optional anonymous skip counting; your own server; the time SponsorBlock saved you on the You page. Asked privately: only the first four characters of the video ID's SHA-256 are sent.

**Return YouTube Dislike** counts, and **DeArrow** titles and thumbnails (both off until you turn them on; looked up by the same hash prefix, but the thumbnails' picture server gets the video's ID).

**Browsing**
- **Pull down to refresh** every list that comes from YouTube; what was there stays until the new list is in
- Tabs **Home**, **Shorts**, **Subscriptions** and **Library** on the floating Ctrl tab bar; the You page behind your profile picture; search on Home
- **Home:** continue watching, your recommendations (signed in), new from your subscriptions, "Because you watched …" and **Explore** (YouTube's Music, Gaming, News, Sports and Live topic channels, in your region) with topic chips; under them the page goes on as you scroll: signed in with YouTube's own Home feed for as long as it has more, signed out with more like what you watched, more from your subscriptions and more of Explore (and it says where those end)
- **Search** with suggestions, your recent searches and YouTube's filters (type, upload date, length, live/HD/4K/subtitles/Creative Commons, sort order); a pasted link opens directly
- **Channels:** banner, picture, handle, subscribers, about, Subscribe, and the Videos, Shorts, Live and Playlists tabs; **playlists** with Play all and Save to your library; **comments** (top/newest, replies, pinned and creator hearts), read-only
- Endless lists everywhere (the next page loads as you scroll)

**Your library**, on this phone and encrypted at rest: subscriptions (feed from the channels' RSS feeds, newest first), watch history with resume positions, your own playlists (rename, reorder, delete), Watch later, saved YouTube playlists, searches. **Import** from YouTube Takeout (subscriptions.csv, watch-history.json, playlist CSVs), NewPipe, FreeTube, LibreTube or a TubeCtrl library file; **export and restore** the library (the same file as TubeCtrl for Linux). **New-video notifications** for channels you ring the bell for (checked every 30 minutes, also with TubeCtrl closed).

**Signing in with Google (optional):** Google's own sign-in page inside TubeCtrl, or a code entered at google.com/device on another device (the YouTube TV app's sign-in). Signed in, Home shows your recommendations, Subscriptions your account's feed and channels, Library your history, Watch later, liked videos and playlists; like/dislike, subscribe and add to (or create) playlists act on your account. Two switches under Settings › YouTube connection, both off unless you turn them on: **Fetch videos with my account** (videos are asked for as you, which gets around YouTube's "Sign in to confirm you're not a bot" on VPNs; YouTube then sees which videos you play, as in its own app) and **Sync watch history with YouTube** (both ways: what you watch here goes into your YouTube history with how far you got, and what you watched on other devices shows in History here, with its position; removing an entry, clearing or pausing the history asks whether to do the same on YouTube). Ads stay off. TubeCtrl never sees your password; the cookies or token are kept encrypted on your phone and deleted by Sign out.

**Links:** youtube.com, youtu.be, m.youtube.com, music.youtube.com, /shorts/, /live/, /@handle, /channel/, /playlist and vnd.youtube: links open in TubeCtrl (from other apps, Share, or a link on the clipboard).

**When YouTube changes something** (it changes InnerTube often): every answer is parsed by walking it for the item shapes TubeCtrl knows wherever they sit; the streams come from several player clients tried in turn (as in yt-dlp 2026.12), each checked with one small range request, the one that worked tried first next time; a bot check gets a new visitor ID and one more try; a newer client list (TubeCtrl for Linux's `innertube.json`) can be loaded in Settings without a new version; and an optional **Piped or Invidious** instance is asked when every client fails. **Save playback diagnostics** (off by default) keeps a technical playback log for bug reports.

**Ctrl series:** Ctrl look (following your phone's dark theme, "Colour from wallpaper", Reduce transparency), short vibrations on tabs, switches and the PIN (Android's own touch feedback, which has its setting in Android), **app lock** with PIN and fingerprint, **Hide in screenshots** / **Hide in recent apps**, **settings backup** in the same format as TubeCtrl for Linux, English, Dutch, French and German.

## Requirements

- Android 15 or newer, on a 64-bit ARM phone
- An internet connection (it's a YouTube app)
- **Google-free and de-Googled:** no Google Play services, Firebase or ML Kit, and nothing of Google's besides YouTube itself (and google.com/device or Google's sign-in page only if you choose to sign in). The player is AndroidX Media3, which brings Guava (a plain Apache-2.0 Java library), as in the other Ctrl media apps. It works the same on de-Googled phones (GrapheneOS, CalyxOS, /e/OS, LineageOS without Google apps)

## Install

1. Open the [latest release](https://github.com/VoidedKN0X/TubeCtrl/releases/latest) on your phone, scroll down to **Assets** and tap the file that ends in `.apk` (for example `TubeCtrl-v0.1.0.apk`). The "Source code" files are not the app.
2. Open it on your phone. Android may ask you to allow installing apps from your browser or file manager.
3. Updates install over the old version. Your library and settings are kept.

**Automatic updates:** tap one of the buttons above ([Obtainium](https://github.com/ImranR98/Obtainium), or the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) in F-Droid, Droid-ify or Neo Store). If the Obtainium button doesn't open the app, add `https://github.com/VoidedKN0X/TubeCtrl` in Obtainium by hand.

**Make it open YouTube links:** Settings > Links > **Use as default for YouTube links** opens Android's "Open by default" page for TubeCtrl; turn on its supported links there.

## Is it safe to install?

- **Open source.** All of TubeCtrl's code is in this repo, under the GPL-3.0 licence.
- **Built by GitHub, not on a personal computer.** Every release is built by [the build workflow](.github/workflows/build.yml) on GitHub Actions, straight from this repo. Each build runs the unit tests and checks the app's permissions and that it has no Google Play services, Firebase or ML Kit. One job builds the APK without any secrets; a separate job that runs no code from this repo signs it and checks the signature against the fingerprint below.
- **Always signed with the same key.** The SHA-256 fingerprint of TubeCtrl's signing certificate is:

  ```
  AA:B8:B4:A6:09:EC:1A:34:4A:7E:D1:08:F4:5B:F5:F1:2F:87:10:26:BA:8C:36:D4:BD:34:B6:39:47:1D:63:09
  ```

  Advanced users can check it with [AppVerifier](https://github.com/soupslurpr/AppVerifier).

**Check a download.** The release notes end with the APK's **SHA-256** checksum (`sha256sum TubeCtrl-vX.Y.Z.apk`), and each release APK has a signed **build provenance attestation**: `gh attestation verify TubeCtrl-vX.Y.Z.apk -R VoidedKN0X/TubeCtrl`.

**Permissions.**

| Permission | What TubeCtrl uses it for |
| --- | --- |
| Full network access | YouTube, and as you set them SponsorBlock, Return YouTube Dislike, DeArrow and a fallback instance. |
| View network connections | Whether you're on mobile data, for its own quality limit. |
| Run foreground service, media playback | The media session: playback with the notification and lock-screen controls. |
| Prevent phone from sleeping | Keeps the CPU and Wi-Fi awake while a video plays with the screen off. |
| Show notifications | New-video notifications for channels with the bell on (asked when you ring the first bell). |
| Run at startup | Keeps the new-video check scheduled after the phone restarts (only scheduled while a bell is on). |
| Use biometric hardware | Optional fingerprint unlock for the app lock. |
| Hide other apps' floating windows | Over the lock and PIN screens and destructive confirmations only. |
| App-internal broadcasts (`com.vknxworks.tubectrl.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) | Added by AndroidX so only TubeCtrl can send to its own receivers. |

No camera, microphone, storage, location or contacts permission. Imports and backups go through Android's file picker.

## Getting started

- **Home** fills up once you watch something or subscribe; Explore works straight away. The search button is at the top.
- **Subscribe** on a channel's page, or import your subscriptions (Library > Import, or Subscriptions > Manage). The bell next to Subscribe turns on new-video notifications.
- **Watching:** tap the video to show the controls; ⚙ has quality, speed, audio track, sleep timer and sound only; CC the captions. Swipe the video down to keep it playing in the mini player.
- Every video's **⋮** (or a long press) has Play next, Add to queue, Watch later, Save to playlist, Play as audio only, Share and Go to the channel.

Settings, SponsorBlock, your YouTube account and About are behind your profile picture at the top right of every tab.

## App lock

Turn it on under **Settings > Privacy and security > App lock**. Its own PIN of at least 6 digits (stretched with PBKDF2 and a key in the phone's secure hardware, never stored), optional fingerprint unlock (strong biometrics; turning it on asks for the PIN first, and the PIN is still needed after a restart and every 72 hours), waits after wrong PINs, and **Lock again** as soon as you leave or after 1, 5, 15 minutes or 1 hour, or only on restart. A video that's already playing carries on while TubeCtrl is locked, with its controls on the lock screen; anything new needs an unlock. **Forgot your PIN?** It can't be recovered: TubeCtrl offers to delete your library and the YouTube sign-in (what the lock protects), reset the settings and turn the lock off, after your phone's own screen lock.

## Privacy

**Telemetry-free.** No analytics, crash reporting or tracking.

- **What YouTube sees:** the requests any signed-out browser makes (with a visitor ID asked for once per start and never saved, and another one for each new list of Shorts), or, signed in, your account's for the lists and actions above. Which video you play is only tied to your account when you turned on "Fetch videos with my account" or "Sync watch history with YouTube": with both off, a video's streams and its watch page (details, comments, related videos) are asked for without the sign-in. TubeCtrl sends nothing about you anywhere else.
- **YouTube's player code** (only with "Fetch videos with my account"): the clients that accept an account scramble their stream addresses, and only YouTube's own player JavaScript unscrambles them. As yt-dlp does, TubeCtrl downloads that public file and runs it with yt-dlp's solver ([yt-dlp/ejs](https://github.com/yt-dlp/ejs), public domain) in Android's JavaScript sandbox: an isolated process with no network, no files, no page and no cookies, with a memory and a time limit. It gets the player code and the scrambled values, never anything of your account. No captcha is solved and no device attestation is faked.
- **SponsorBlock and DeArrow** are asked with only the first four characters of a video ID's hash; **Return YouTube Dislike** gets the video ID. With **DeArrow thumbnails** on, DeArrow's picture server gets the video's ID too. Each can be turned off; DeArrow's titles and thumbnails are off until you turn them on.
- Pictures come from YouTube's picture servers without cookies.
- Your library, the subscriptions feed and the sign-in are stored encrypted on the phone (AES-256-GCM with a key protected by the phone's secure hardware). So are the IDs of the last 500 Shorts you were shown, which keep them from coming first again; they aren't kept while Watch history is off, and Clear watch history erases them. Settings are an ordinary file and hold nothing about what you watch.
- TubeCtrl is left out of Android's cloud backup and phone-to-phone transfer.

## Security

Found a security problem? Please don't open a public issue: [report it privately](https://github.com/VoidedKN0X/TubeCtrl/security/advisories/new). [SECURITY.md](SECURITY.md) says what counts, which versions get fixes and how releases are built and protected.

## What TubeCtrl can't do on Android

- **Sign-in with your browser:** on Linux TubeCtrl can take the youtube.com cookies from Firefox or Chromium; Android doesn't let one app read another app's cookies. Use Google's page inside TubeCtrl (Google sometimes refuses it with "This browser or app may not be secure") or a code at google.com/device.
- **Theme choice:** like every Ctrl app on Android, TubeCtrl follows your phone's dark theme; the Linux theme setting is kept in backups but not offered.
- **Web links for every site:** on Android each app declares the sites it opens, so TubeCtrl only takes YouTube's own links ("Web links too" on Linux isn't needed).
- **Not done on either platform:** downloads (streaming only), writing comments, live chat, memberships, YouTube Music, and age-restricted or members-only videos (they need a signed-in web player YouTube guards with "proof of origin" tokens). YouTube's terms don't allow third-party clients, so signing in is at your own risk, and more so with "Fetch videos with my account": in rare cases YouTube restricts an account used by an unofficial app. Signing in, liking, account-based fetching and history sync were built and tested with made-up answers, against a local stand-in for YouTube (with YouTube's real player code). That a liked Short reaches YouTube has been seen on a phone with a real account; the rest is for you to check with yours.

## How TubeCtrl is made

TubeCtrl is a one-person project by VoidedKN0X (VKNXWorks). Much of the code is written with the help of AI (Claude, by Anthropic). I decide what the app does, review the changes and use the app myself. Every change is listed in the [changelog](CHANGELOG.md).

## Build from source

You need [Android Studio](https://developer.android.com/studio), or JDK 17 and the Android SDK.

```bash
git clone https://github.com/VoidedKN0X/TubeCtrl.git
cd TubeCtrl
./gradlew assembleDebug testDebugUnitTest
```

`TUBECTRL_LIVE=1 ./gradlew testDebugUnitTest` also runs read-only checks against the real YouTube, SponsorBlock and Return YouTube Dislike (public videos, no account).

**Dependency verification.** Every library and plugin download is checked against `gradle/verification-metadata.xml`; when you change a dependency, run the **Dependency verification metadata** workflow and commit the file it prints.

## Support the project

TubeCtrl is free and open source. If it's useful to you, you can support development on [GitHub Sponsors](https://github.com/sponsors/VoidedKN0X). Please report bugs and ideas with the [issue forms](https://github.com/VoidedKN0X/TubeCtrl/issues/new/choose). Found a security problem? See [SECURITY.md](SECURITY.md).

## The Ctrl series

Native apps for self-hosted services and everyday tools, all with the same design. Most of them exist for Android and for Linux phones (postmarketOS / Phosh). The Android apps install from their Releases page or the [CtrlF-Droid](https://github.com/VoidedKN0X/CtrlF-Droid) F-Droid repo, the Linux apps with apk from the [Ctrl apk repository](https://github.com/VoidedKN0X/ctrl-apk).

| App | What it's for | Android | Linux |
| --- | --- | --- | --- |
| AdCtrl | Control your AdGuard Home DNS server | [AdCtrl](https://github.com/VoidedKN0X/AdCtrl) | [AdCtrl-Linux](https://github.com/VoidedKN0X/AdCtrl-Linux) |
| ArrCtrl | Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app | [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) | [ArrCtrl-Linux](https://github.com/VoidedKN0X/ArrCtrl-Linux) |
| AskCtrl | Chat with Claude, OpenAI and your own AI servers, with your own keys | [AskCtrl](https://github.com/VoidedKN0X/AskCtrl) | [AskCtrl-Linux](https://github.com/VoidedKN0X/AskCtrl-Linux) |
| AuthCtrl | Offline two-factor authenticator with an encrypted vault | [AuthCtrl](https://github.com/VoidedKN0X/AuthCtrl) | [AuthCtrl-Linux](https://github.com/VoidedKN0X/AuthCtrl-Linux) |
| BeamCtrl | TV remote for phones with an IR blaster | [BeamCtrl](https://github.com/VoidedKN0X/BeamCtrl) | – |
| BinCtrl | Waste collection calendar for Belgium, with reminders | [BinCtrl](https://github.com/VoidedKN0X/BinCtrl) | [BinCtrl-Linux](https://github.com/VoidedKN0X/BinCtrl-Linux) |
| CallCtrl | Phone app: dialer, call history and in-call screen | [CallCtrl](https://github.com/VoidedKN0X/CallCtrl) | – |
| CameraCtrl | Private camera with RAW (DNG) on every lens | [CameraCtrl](https://github.com/VoidedKN0X/CameraCtrl) | [CameraCtrl-Linux](https://github.com/VoidedKN0X/CameraCtrl-Linux) |
| ChatCtrl | Matrix chat client for matrix.org and self-hosted Synapse | [ChatCtrl](https://github.com/VoidedKN0X/ChatCtrl) | [ChatCtrl-Linux](https://github.com/VoidedKN0X/ChatCtrl-Linux) |
| ClockCtrl | Alarms, timers, stopwatch and world clock | [ClockCtrl](https://github.com/VoidedKN0X/ClockCtrl) | [ClockCtrl-Linux](https://github.com/VoidedKN0X/ClockCtrl-Linux) |
| ContactCtrl | Contacts: browse, edit, import and export | [ContactCtrl](https://github.com/VoidedKN0X/ContactCtrl) | – |
| CordCtrl | Unofficial, native Discord client | [CordCtrl](https://github.com/VoidedKN0X/CordCtrl) | [CordCtrl-Linux](https://github.com/VoidedKN0X/CordCtrl-Linux) |
| CraftyCtrl | Manage Minecraft servers on Crafty Controller | [CraftyCtrl](https://github.com/VoidedKN0X/CraftyCtrl) | [CraftyCtrl-Linux](https://github.com/VoidedKN0X/CraftyCtrl-Linux) |
| DateCtrl | Calendar for the calendars on your phone and your accounts | [DateCtrl](https://github.com/VoidedKN0X/DateCtrl) | [DateCtrl-Linux](https://github.com/VoidedKN0X/DateCtrl-Linux) |
| DiagCtrl | Offline phone tests and reports | [DiagCtrl](https://github.com/VoidedKN0X/DiagCtrl) | – |
| DocCtrl | Private, offline viewer for PDFs, e-books and comics | [DocCtrl](https://github.com/VoidedKN0X/DocCtrl) | [DocCtrl-Linux](https://github.com/VoidedKN0X/DocCtrl-Linux) |
| FilesCtrl | File manager with NFS, SMB, SFTP, FTP and WebDAV | [FilesCtrl](https://github.com/VoidedKN0X/FilesCtrl) | [FilesCtrl-Linux](https://github.com/VoidedKN0X/FilesCtrl-Linux) |
| FluxCtrl | Native Fluxer chat client with voice and video calls | [FluxCtrl](https://github.com/VoidedKN0X/FluxCtrl) | [FluxCtrl-Linux](https://github.com/VoidedKN0X/FluxCtrl-Linux) |
| FrigateCtrl | Watch and review your Frigate NVR cameras | [FrigateCtrl](https://github.com/VoidedKN0X/FrigateCtrl) | [FrigateCtrl-Linux](https://github.com/VoidedKN0X/FrigateCtrl-Linux) |
| GalleryCtrl | Private, offline gallery with an encrypted vault | [GalleryCtrl](https://github.com/VoidedKN0X/GalleryCtrl) | [GalleryCtrl-Linux](https://github.com/VoidedKN0X/GalleryCtrl-Linux) |
| HomeCtrl | Native app for your Home Assistant | [HomeCtrl](https://github.com/VoidedKN0X/HomeCtrl) | [HomeCtrl-Linux](https://github.com/VoidedKN0X/HomeCtrl-Linux) |
| ImmichCtrl | Photos and backup for your Immich server | [ImmichCtrl](https://github.com/VoidedKN0X/ImmichCtrl) | [ImmichCtrl-Linux](https://github.com/VoidedKN0X/ImmichCtrl-Linux) |
| JellyCtrl | Movies, shows, music and Live TV from Jellyfin | [JellyCtrl](https://github.com/VoidedKN0X/JellyCtrl) | [JellyCtrl-Linux](https://github.com/VoidedKN0X/JellyCtrl-Linux) |
| LijnCtrl | Live De Lijn bus and tram departures | [LijnCtrl](https://github.com/VoidedKN0X/LijnCtrl) | [LijnCtrl-Linux](https://github.com/VoidedKN0X/LijnCtrl-Linux) |
| LinkCtrl | Connect your phone and computer (KDE Connect) | [LinkCtrl](https://github.com/VoidedKN0X/LinkCtrl) | [LinkCtrl-Linux](https://github.com/VoidedKN0X/LinkCtrl-Linux) |
| LumenCtrl | Private, offline photo and video editor | [LumenCtrl](https://github.com/VoidedKN0X/LumenCtrl) | [LumenCtrl-Linux](https://github.com/VoidedKN0X/LumenCtrl-Linux) |
| MailCtrl | Email for Gmail and Proton Mail | [MailCtrl](https://github.com/VoidedKN0X/MailCtrl) | [MailCtrl-Linux](https://github.com/VoidedKN0X/MailCtrl-Linux) |
| MapsCtrl | Private, offline maps and navigation | [MapsCtrl](https://github.com/VoidedKN0X/MapsCtrl) | [MapsCtrl-Linux](https://github.com/VoidedKN0X/MapsCtrl-Linux) |
| MemoCtrl | Notes on your Memos server | [MemoCtrl](https://github.com/VoidedKN0X/MemoCtrl) | [MemoCtrl-Linux](https://github.com/VoidedKN0X/MemoCtrl-Linux) |
| NaviCtrl | Music player for Navidrome servers | [NaviCtrl](https://github.com/VoidedKN0X/NaviCtrl) | [NaviCtrl-Linux](https://github.com/VoidedKN0X/NaviCtrl-Linux) |
| NtfyCtrl | Shared ntfy push service for the Ctrl apps, with topics and history | – | [NtfyCtrl-Linux](https://github.com/VoidedKN0X/NtfyCtrl-Linux) |
| PaperCtrl | Scan and browse documents on Paperless-ngx | [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) | [PaperCtrl-Linux](https://github.com/VoidedKN0X/PaperCtrl-Linux) |
| PrintCtrl | Bambu Lab printers through Bambuddy, and Spoolman spools | [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl) | [PrintCtrl-Linux](https://github.com/VoidedKN0X/PrintCtrl-Linux) |
| ProxCtrl | Manage your Proxmox VE server | [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) | [ProxCtrl-Linux](https://github.com/VoidedKN0X/ProxCtrl-Linux) |
| RecorderCtrl | Private, offline voice recorder | [RecorderCtrl](https://github.com/VoidedKN0X/RecorderCtrl) | [RecorderCtrl-Linux](https://github.com/VoidedKN0X/RecorderCtrl-Linux) |
| ReelCtrl | Video and music player for the files on your phone and network streams | [ReelCtrl](https://github.com/VoidedKN0X/ReelCtrl) | [ReelCtrl-Linux](https://github.com/VoidedKN0X/ReelCtrl-Linux) |
| RideCtrl | Offline maintenance, fuel and mod log for your vehicles | [RideCtrl](https://github.com/VoidedKN0X/RideCtrl) | [RideCtrl-Linux](https://github.com/VoidedKN0X/RideCtrl-Linux) |
| SeerrCtrl | Request movies and shows on Seerr / Jellyseerr | [SeerrCtrl](https://github.com/VoidedKN0X/SeerrCtrl) | [SeerrCtrl-Linux](https://github.com/VoidedKN0X/SeerrCtrl-Linux) |
| SendCtrl | Send files and text to nearby devices with LocalSend | [SendCtrl](https://github.com/VoidedKN0X/SendCtrl) | [SendCtrl-Linux](https://github.com/VoidedKN0X/SendCtrl-Linux) |
| ShutterCtrl | Remote control and photo transfer for Canon cameras | [ShutterCtrl](https://github.com/VoidedKN0X/ShutterCtrl) | – |
| SkyCtrl | Weather, air quality, pollen and warnings for your places | [SkyCtrl](https://github.com/VoidedKN0X/SkyCtrl) | [SkyCtrl-Linux](https://github.com/VoidedKN0X/SkyCtrl-Linux) |
| SoundCtrl | JBL headphones and speakers, without the account | [SoundCtrl](https://github.com/VoidedKN0X/SoundCtrl) | – |
| SumCtrl | Offline calculator, unit converter and work tools | [SumCtrl](https://github.com/VoidedKN0X/SumCtrl) | [SumCtrl-Linux](https://github.com/VoidedKN0X/SumCtrl-Linux) |
| SynapseCtrl | Administer your Matrix Synapse server | [SynapseCtrl](https://github.com/VoidedKN0X/SynapseCtrl) | [SynapseCtrl-Linux](https://github.com/VoidedKN0X/SynapseCtrl-Linux) |
| TalkCtrl | Cardo intercom settings, radio and updates | [TalkCtrl](https://github.com/VoidedKN0X/TalkCtrl) | – |
| TapoCtrl | Tapo plugs, bulbs and cameras on your home network | [TapoCtrl](https://github.com/VoidedKN0X/TapoCtrl) | [TapoCtrl-Linux](https://github.com/VoidedKN0X/TapoCtrl-Linux) |
| TextCtrl | Private SMS and MMS messaging | [TextCtrl](https://github.com/VoidedKN0X/TextCtrl) | – |
| TrueCtrl | Monitor and manage your TrueNAS server | [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) | [TrueCtrl-Linux](https://github.com/VoidedKN0X/TrueCtrl-Linux) |
| **TubeCtrl** (this app) | YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow | [TubeCtrl](https://github.com/VoidedKN0X/TubeCtrl) | [TubeCtrl-Linux](https://github.com/VoidedKN0X/TubeCtrl-Linux) |
| VaultCtrl | Bitwarden and Vaultwarden password manager | [VaultCtrl](https://github.com/VoidedKN0X/VaultCtrl) | [VaultCtrl-Linux](https://github.com/VoidedKN0X/VaultCtrl-Linux) |
| WakeCtrl | Keep the screen awake, per app or while charging | [WakeCtrl](https://github.com/VoidedKN0X/WakeCtrl) | – |
| WrtCtrl | Manage your OpenWrt router | [WrtCtrl](https://github.com/VoidedKN0X/WrtCtrl) | [WrtCtrl-Linux](https://github.com/VoidedKN0X/WrtCtrl-Linux) |

## License

TubeCtrl is licensed under the [GNU General Public License v3.0](LICENSE). © VKNXWorks

TubeCtrl uses your phone's own fonts. Not affiliated with YouTube or Google; YouTube is a trademark of Google LLC.
