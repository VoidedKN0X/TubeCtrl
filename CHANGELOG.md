# Changelog

What changed in each TubeCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/TubeCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.3.5 (2027-01-01)

Checked before this release was published, without any videos, with builds that can't use the network and are shrunk like the released one, and without a crash. **On a Samsung Galaxy S9:** updated from 0.3.4 with the app lock on, where a wrong PIN was refused and the right one opened the app. Also there: the list "Default speed", in six text sizes on its side and in three upright: opened, an entry tapped, scrolled to its last line and closed with Back. Not tried: real videos and a real fingerprint.

### Fixed
- **A panel that fills almost the whole screen reacts to taps.** In two of the Ctrl apps, such a panel took no tap and didn't close with Back, with the phone on its side or with large text. TubeCtrl has the same kind of panel; a narrow strip above it stays free now.

## v0.3.4 (2026-12-30)

Checked before this release was published, with builds shrunk like the released ones that can reach nothing but a made-up YouTube on a computer, and without a crash. **On a Samsung Galaxy S9:** updated from 0.3.3 with the app lock on, the PIN still worked and a wrong one was refused; a video opened from a link and played; full screen left with Back, with the button and with Back again, each time upright on the video's page with the video playing on, and one more Back made it small; "Newest" chosen while the top comments were still loading: 0.3.3 ended with the top ones on the screen, this version doesn't. **On an Android emulator:** the pages in German and French with the largest text, upright and on their side, among them the buttons of a playlist and the pages of Shorts and a channel that didn't load; a wrong PIN there too. Long titles of videos can still end in dots in lists. **Not tried again,** because nothing in them changed: turning the lock off and on, the fingerprint, likes, exports, sound in the background and the light theme. **Not tried:** the real YouTube and the community services.

### Fixed
- **Back in full screen** turns the video back upright, as the full-screen button does. It stayed on its side, and a second Back left the video's page.
- Comments: choosing "Newest" while the top ones are still loading no longer ends with the top ones on the screen.
- With large text, more of the names and explanations in the settings is shown, and page titles and buttons take a second line instead of being cut off.
- With large text, the buttons above a playlist go on to a new line. One was squeezed to a syllable per line, and Share was pushed off the page.
- With large text and the phone on its side, "Try again" can be reached when Shorts or a channel didn't load.

## v0.3.3 (2026-12-29)

Checked before this release was published, on a Samsung Galaxy S9 with test builds shrunk like the released ones, made-up videos on a computer, and without a crash. **Update:** from 0.3.2 with the app lock on; the PIN still worked and a wrong one was refused. **A video** opened from a link and played. **The texts** about the community services were seen to their last word in English, Dutch, French and German with the largest text. **Questions:** "Forgot PIN?" with the largest text in German and English could be read to its last letter, upright and on its side. **Not tried again,** because nothing in them changed: turning the lock off and on, the fingerprint, Shorts, likes, exports, sound in the background and the light theme. **Not tried:** the real YouTube, and the community services themselves.

### Changed
- The texts about the community services in Settings (such as SponsorBlock and DeArrow) say exactly what those get: a video's ID, or just the first characters of its hash. DeArrow's picture server gets the ID.

### Fixed
- With large text, a question's title and words scroll together, so the end can be reached.

## v0.3.2 (2026-12-29)

Checked before this release was published, with made-up videos on a computer and test builds shrunk like the released one, without a crash of TubeCtrl.

On a Samsung Galaxy S9: the update from 0.3.1 with the app lock on, where the PIN and a playlist were kept, also after a restart; a wrong PIN, the PIN page on its side in English, German and Dutch, Cancel and Back while the lock is saved, and the lock off and on again. A video: playing, pause, 10 seconds on and back, full screen, the small window, and sound in the background, stopped and started from outside TubeCtrl. Like and dislike on Shorts and on a video's page: given, changed, taken back, tapped twice quickly, refused by the server, cut off, and signed out. A Short's description to its last line, light and dark, with large text and on its side. A channel's picture on Home. Auto-scroll: Shorts one after the other, also ones of 2.5 seconds; it waited with the comments open, paused, with a finger on the page and behind the app lock; turned off or swiped during the move, no Short was skipped. A video afterwards ended as before, with Autoplay on and off.

On an Android emulator: auto-scroll with a Short that can't be played, without a connection, at the end of the list, behind Home, and with the screen turned during the move; a like still shown after a restart with "Fetch videos with my account" on. The damaged settings file with "Try again" and "Start over", the exports that fail, the notification for a new video, also after the update, and the PIN before the fingerprint, there with a stand-in for the finger. The Shorts and the new Settings rows in German, French and Dutch with large text.

**Not tried:** the real YouTube with a real account, a real fingerprint, TalkBack itself, and a phone that is really full.

### New
- **Auto-scroll Shorts:** on to the next Short by itself when one ends. Off until you turn it on, with the "Auto" button on a Short or in Settings under Autoplay. It waits while a sheet or question is open, while you touch the page, and while TubeCtrl isn't in front; with TalkBack it doesn't move by itself. Without a connection the Short repeats.

### Fixed
- **You can like and dislike Shorts.** The two buttons were there, but did nothing. They now work as on a video's own page: tap again to take it back, and if YouTube refuses it, the button goes back and says why. Tapped twice quickly, the last tap counts. Signed out, both pages say that you need to sign in.
- **A Short's description can be read:** tap its title, or "...more" under it.
- The buttons beside a Short stand in two columns when the screen is too low for one.
- **Tapping a channel's picture opens the channel,** on the videos in Home and Subscriptions and in Shorts. On a video it opened the video.
- TalkBack says what the like and dislike buttons do, and whether you tapped one.
- The explanation of "Fetch videos with my account" now says that TubeCtrl only shows earlier likes with that on, or with the history sync.
- **Settings that can't be read are no longer lost.** TubeCtrl took a damaged settings file for a new one: the standard settings counted without a word, "Hide in screenshots" was off, and the next change saved over the damaged file. TubeCtrl now says so and saves nothing over it. Until then, everything that hides something is on, and the background checks, SponsorBlock, Return YouTube Dislike and both histories are off. Nothing you saved is deleted because of that. "Try again" reads the file again; "Start over" begins with the standard settings and keeps the damaged file.
- No settings backup is made, and none is restored, while your settings can't be read. The backup would have held the standard ones.
- **An export leaves no empty or half-written file behind,** and never deletes a file that was there before with something in it.
- A new video is only announced once TubeCtrl has noted it. When that failed, for example on a full phone, the same videos could be announced again at every check.
- Leaving TubeCtrl right after opening it no longer stops the checks for new videos until the next time.
- TalkBack reads what the field in a dialog is for.
- **Turning on fingerprint unlock asks for your app PIN first.** Before, somebody who got hold of the unlocked phone and could add a fingerprint to it could keep a way into TubeCtrl.
- **The PIN page fits a phone on its side**, with the digits next to the dots. The keys no longer lose their background after a wrong PIN, and a long message that goes away doesn't move them. While a PIN is being saved the page says so, and Cancel and Back wait for it.
- A setting that can't be saved, for example on a full phone, says so, and that it only counts until TubeCtrl closes.
- In Settings, the rows with a switch have the same icon tile as the other rows.
- A long name of a setting isn't cut off after two lines any more with large text.
- A question whose words don't fit on the screen, with large text or the phone on its side, scrolls. The end of it was cut off. With the phone on its side its title scrolls along with the words, and the question is wider. Long buttons stand under each other.

### Security
- The note of which video was the newest per channel, kept for channels you get notifications from, is encrypted now, like your library. An older one is encrypted at the first start.

## v0.3.1 (2026-12-26)

Checked before this release was published, on a Samsung Galaxy S9 with test copies that could only reach a local stand-in for YouTube, with made-up sign-ins and playlists. In builds shrunk like the released one: updating from 0.3.0 with a PIN and a sign-in, a wrong PIN, and the lock off and on again with a restart after each. In test builds with made-up failures of the secure keys, a made-up fingerprint and a made-up screen lock: a lost PIN key, and the way back in by fingerprint or by the reset; a library and a sign-in whose key didn't answer or was lost, and came back; a sign-in that 0.3.0 had put away, used again and deleted; a readable sign-in from 0.3.0 encrypted at the first start; the library and sign-in files damaged, one and both copies of the library; signing out; export and restore, also with a damaged library; the phone turned while a playlist was being named. **Only read in the code or covered by tests on a computer, not tried on a phone:** the answers to likes, subscriptions and playlist changes, redirects, a YouTube sign-in that is renewed several times at once, a damaged app lock file, the settings backup, and a full phone. **Not tried at all:** the real YouTube, a real account, a real fingerprint, a real screen lock, and a phone that really lost its keys. This repair of the PIN, as released in MemoCtrl 0.16.1, brought one phone with this fault back in.

### Fixed
- **A like, subscription or playlist change only counts as done when YouTube says so.** Some web pages could be taken for "done", and so could a playlist answer without a result. When no answer comes, TubeCtrl says that it isn't known, so you can look before you make a second playlist.
- As a precaution, nothing that TubeCtrl sends follows a redirect to another address any more. If a like, subscription or playlist change is sent on, TubeCtrl says that it wasn't carried out.
- **The newest YouTube sign-in is the one that is saved.** YouTube renews parts of a sign-in often, and when several arrived at once an older one could be saved last. That could sign you out at a later start.
- **A sign-in or library that the phone can't open for a moment is no longer lost.** It stays where it is and comes back when it opens again. A sign-in that an earlier version put away like that is offered on the You page: use it again, or delete it. What you saved in the library meanwhile is added to it; signing in again replaces the old sign-in. The You page says when the sign-in can't be opened.
- **"Wrong PIN" for the right PIN after a phone update.** The PIN is checked with a key in the phone's secure hardware, and after a system update some phones can't use that key any more. TubeCtrl now asks the hardware itself. If the key is lost, the lock screen says so, your fingerprint opens it, and you choose a PIN again. Without a fingerprint, the phone's screen lock lets you reset the lock and keep your library, sign-in and settings. If the secure storage only didn't answer, it says that instead of counting a wrong try.
- After a fingerprint was added on the phone, fingerprint unlock turns itself off once the PIN has opened the app, instead of saying so at every lock. Turn it on again in Settings.
- **Turning the phone keeps the page you were on,** with what you typed. It started again when the phone was turned on its side or back.
- **A damaged library or sign-in file is no longer taken for an empty one.** The next subscription would then have replaced your subscriptions, playlists and history. TubeCtrl now keeps a second, equally encrypted copy on the phone and uses it when the file is damaged. If both are, the You page says so and the files are kept. Signing out and "Forgot PIN?" delete the copies too.
- **While your library can't be opened, no export is made.** The export said "Library exported", but the file held only what was added since, or nothing, and restoring it later would have replaced your library.
- A restored or imported library, and restored settings, only count once they are saved. On a full phone TubeCtrl said "restored" although they weren't. Now it says so, and nothing is changed.
- A save that fails halfway no longer costs the last good copy of the file.
- **Signing out only counts when the sign-in is gone from this phone.** Otherwise TubeCtrl says that you're still signed in. Google is told after that, no longer before.
- **A damaged file can no longer turn the app lock off.** Android reads such a file as empty, and TubeCtrl then took it for "no PIN was ever set". The lock now has a second copy. If neither can be read, TubeCtrl stays locked and offers the reset with the phone's own screen lock.
- **Turning the app lock off only counts once that's saved.** If it can't be saved, for example on a full phone, the lock stays on with the same PIN and says so. Before, its keys could be gone while the lock was still there, and no PIN would have opened it.

### Security
- **Your library and YouTube sign-in are never saved unencrypted any more.** When the phone's secure storage gave no key, TubeCtrl saved them readable in its own private folder, which other apps can't open. It no longer does that, and files like that are encrypted at the first start that has a key.
- New keys for the PIN and for what TubeCtrl keeps are no longer made in the separate security chip but in the phone's ordinary secure hardware, and a key that still works moves over by itself. This gives up some protection against someone who takes the phone apart, for keys that survive a phone update.
- The PIN's key is only replaced after the new copy was read back and opened, and nothing is deleted before that.

## v0.3.0 (2026-12-23)

Checked before this release was published: debug builds of this code on a Samsung Galaxy S9, without an account, against a local stand-in for YouTube with made-up videos (half an hour away was shortened to 30 seconds there), plus one short check of Shorts against the real YouTube: another first Short at the first opening, after swiping down and after a restart. Seen with real swipes: new Shorts after closing TubeCtrl, after time away, on a swipe down and on a tap on the open tab; the place kept after a look at another tab, at another app and behind the app lock; pull to refresh on Home, one topic, Subscriptions, all four tabs of a channel, a playlist and search results; the message when YouTube doesn't answer, in all four languages up to the largest text, dark and light. While TubeCtrl was in the background it asked YouTube for nothing. Updating from 0.2.2 with the app lock on kept a subscription and the history. **Not tested:** everything signed in (Home, Subscriptions, Shorts, the account's lists, and pulling History and Library down), and a real half hour away.

### Fixed
- **Shorts no longer start with the same ones each time.** YouTube starts a visitor's Shorts with the same few, and TubeCtrl asked with one visitor ID for as long as Android kept it running, which is often long after you close it. Each new list of Shorts now has a visitor ID of its own.
- Shorts you were already shown don't come first again. TubeCtrl remembers the IDs of the last 500, encrypted on your phone. They aren't kept while Watch history is off, and **Clear watch history** and **Forgot PIN?** erase them. When YouTube only sends Shorts you've seen, they come after all, longest ago first.

### Added
- **New Shorts when you want them:** swipe down on the first Short, or tap the open Shorts tab. Further down the list, that tap first takes you back to the first Short. After half an hour away, or after closing TubeCtrl, Shorts starts with a new list by itself.
- **Pull down to refresh** in every list that comes from YouTube: Home and its topics, Subscriptions, each tab of a channel, playlists, search results and, signed in, your account's lists. History and Library have it when history sync is on. The old list stays until the new one is there. When that fails, it stays too and a short message says so.

### Changed
- **A quick look at another tab or app keeps your place in Shorts.** Before, leaving the tab threw the list away.
- Pulling Home down, or its Refresh button, gives another selection. Without an account YouTube often sends the same videos again; the ones Home already showed then go to the back, and "Because you watched" moves on to the next of your last five videos. Subscriptions stay newest first.
- When Home can't be refreshed, the page stays as it was instead of going empty.
- Subscriptions keeps its list and your place for half an hour when you switch tabs.
- Starting on Home asked YouTube for a visitor ID once for every topic at the same moment; now it asks once.

## v0.2.2 (2026-12-23)

Checked before this release was published: debug builds on a Samsung Galaxy S9 without a screen lock, with a made-up library, no sign-in, and the internet blocked for the test app. Updating from 0.2.1 with the app lock on kept a subscription, a history entry and a changed setting (checked just before the second question was added). A reset asked twice; closed right after confirming, no file of TubeCtrl was left and the lock was off. Not tried: confirming with a phone's screen lock, and a reset while signed in to YouTube.

### Fixed
- **"Forgot PIN?" now lets Android erase TubeCtrl's storage in one go**: library, sign-in, cached pictures, settings and the lock together. Before, they were deleted one after another, partly in the background, so closing the app at that moment could leave something behind without a lock. A reset that was cut off is finished at the next start. TubeCtrl closes when it's done.
- TubeCtrl asks a second time before it erases, and the page now names its settings too.
- The page now says that your sign-in may still be listed in your Google account when Google can't be told, for example without internet or after signing in with cookies.

## v0.2.1 (2026-12-22)

### Fixed
- **Home no longer stops after a few dozen videos.** Home was a fixed selection: at most 24 recommendations (signed in), 6 videos from your subscriptions, 8 like the last one you watched and 4 per Explore topic, about 50 videos in all, and then the page simply ended. Now it goes on as you scroll. Signed in, YouTube's own Home feed continues under the page ("More recommendations") for as long as YouTube has more. Without an account YouTube has no Home feed to give, so the page continues with what TubeCtrl can honestly offer ("More to watch"): more videos like the last five you watched, the rest of the newest from your subscriptions and the rest of Explore. That is a long list but not an endless one, and where it runs out the page says so instead of just stopping.
- **Subscriptions goes on too.** Signed in, it showed only the first page of YouTube's subscriptions feed; it now loads the next pages as you scroll. Signed out, it shows everything the channels' own feeds give (it was cut at 300) and says at the end that those feeds only list each channel's newest videos.
- **Lists no longer end without a word.** Search results, a channel's videos, Shorts and playlists, playlists, your account's lists and the related videos under a video ended for good when one page failed to load, when YouTube sent a page with nothing in it, and could stall when a page only repeated videos already shown. Now a failed page leaves **Try again** at the end of the list, pages with nothing to show are skipped (after three in a row the list waits for **Load more**), repeats are left out, and **That's all for now** only appears when YouTube really has no more.
- The next page is asked for a screen or two before you reach the end, so scrolling doesn't run into a spinner.

### Changed
- **Coming back keeps your place.** Going from Home to a channel, a search or another tab and back no longer loads Home again from the top: the page and where you were in it stay. The same for search results, playlists, a channel's lists and your account's lists when you come back to them.
- **Tapping the tab you're already on goes back to the top** (Home, Subscriptions and Library, also on the side rail). A second tap at the top does nothing. Shorts is a player, so nothing happens there.
- Nothing is fetched unless a list is on screen and you scroll near its end: no loading ahead in the background.

### Tested
- Unit tests for every shape YouTube sends "more" in, an empty page in the middle, repeated pages, a failing page, the real end and a looping token.
- On a Galaxy S9 against a local stand-in for YouTube (no real account may be used for testing): Home scrolled through 420 videos in 20 pages to "That's all for now", including a page that failed (Try again), an empty page, a page of repeats and four empty pages in a row (Load more). Janky frames while pages arrived: 2.2 to 3.0 % on a release-like build. Memory stayed level (54 MB at the start, between 86 and 173 MB while scrolling, 74 MB at the end: pictures are let go as they scroll away). In the background for 60 s: no requests. Home kept its place across tabs and after coming back from the background. Signed out against the real YouTube, Home ended with the note that explains why.
- **Not tested with a real account.** That YouTube's signed-in Home and Subscriptions feeds really continue the way the stand-in does is for the first real use to show.

## v0.2.0 (2026-12-22)

### Added
- **Fetch videos with my account** (Settings › YouTube connection, only when you're signed in, off by default). TubeCtrl then asks YouTube for videos as you instead of as an anonymous visitor, which gets around "Sign in to confirm you're not a bot" on a VPN. Be aware: YouTube then sees which videos you play, as in its own app, and YouTube doesn't allow unofficial apps: in rare cases it restricts an account that uses one. If a video can't be fetched with your account, TubeCtrl goes on without it, as before; "Last video" under the switch says which way the last one came, and so does the playback log.
- **The robot-check screen offers it.** When YouTube refuses a video with its robot check and you're signed in, **Fetch with my account** explains the above and, if you agree, turns the switch on and tries again.
- **Watch history in both directions** (the existing switch "Sync watch history with YouTube"). Until now TubeCtrl only told YouTube what you watched here. Now History also shows what you watched on your other devices (the TV, youtube.com), merged with what you watched here, and a video continues where you left it elsewhere, unless you watched further on this phone since. It is read when you open TubeCtrl (at most every 15 minutes) and when you open History, never in the background.
- **Removing, clearing and pausing ask about YouTube.** With history sync on, removing a video from History, clearing the history and turning "Watch history" off or on ask whether to do the same in your YouTube account. Nothing changes on YouTube unless you choose "On YouTube too".
- **Open-source parts** on the You page: the software built into TubeCtrl and its licences.

### Changed
- **Signed in with both switches off, YouTube is no longer told which video you open.** The watch page (details, comments, related videos) was asked for with your sign-in; it now goes out without it unless one of the two switches is on. Your own like or dislike of a video is then not shown (the buttons still work).
- With "Fetch videos with my account" on, a video starts about a second later than without (measured on a Galaxy S9: 1.1 s), and the first video after YouTube brings out a new player takes a few seconds more unless TubeCtrl could prepare it when you opened the app. With the switch off nothing changed: a cold start straight into a video took 3.9 to 4.4 s before and takes 3.9 to 4.2 s now.

### How it works, and what was tested
- The YouTube clients that accept an account scramble their video addresses; only YouTube's own player code unscrambles them. As yt-dlp does, TubeCtrl downloads that public code and runs it with yt-dlp's solver in Android's JavaScript sandbox: a separate, isolated process with no network, no files, no page and no cookies, with a memory and a time limit. Nothing of your account goes in. No captcha is solved and no device check is faked. A phone whose system WebView is too old for the sandbox says so on the switch.
- **Not tested with a real account** (none may be used for testing). Account-based fetching, both directions of the history, removing, clearing, pausing and the robot-check offer were tested on a Galaxy S9 against a local stand-in for YouTube that serves YouTube's real player code and refuses any address that isn't unscrambled correctly. Whether YouTube accepts all of it from your account is for the first real use to show: if something doesn't work, turn the switch off and please report it.
- Signing in "with a code" uses the YouTube TV sign-in, which other open clients say YouTube no longer accepts for fetching videos; if "Last video" says it was fetched without your account, sign in with Google's page instead.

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
