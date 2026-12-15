# Security policy

Thank you for helping keep TubeCtrl and its users safe.

## Reporting a problem

**Please don't report security problems in a public issue.** Report them privately instead:

1. Go to the [Security tab](https://github.com/VoidedKN0X/TubeCtrl/security) of this repo.
2. Click **Report a vulnerability** and describe what you found, how to reproduce it, and which version of TubeCtrl you used.

Only the maintainer can see the report. I'll reply as soon as I can, work on a fix, and credit you in the changelog if you'd like.

## Supported versions

Only the latest release gets security fixes. Please update before reporting, and check the [changelog](CHANGELOG.md) to see whether it's already fixed.

## What counts

TubeCtrl has no server of its own: it talks to YouTube, and only as you set them to SponsorBlock, Return YouTube Dislike, DeArrow and a fallback instance. So these count:

- Any way for TubeCtrl to send your library, history or sign-in anywhere other than where this README says, or to send more to SponsorBlock, DeArrow or Return YouTube Dislike than a hash prefix or a video ID
- An answer from YouTube or a link that makes TubeCtrl run code, open something you didn't ask for, or crash or hang in a way that could be abused
- Your YouTube cookies or token being readable by another app, ending up in logs or backups, or surviving Sign out
- Ways around the app lock, or protected screens showing up in screenshots when they shouldn't
- Another app on the phone being able to make TubeCtrl do something you didn't ask for (its links, its media session)
- Weaknesses in the app lock PIN

## How releases are protected

Every release is built from this repo by GitHub Actions and signed with the same release key. Its SHA-256 certificate fingerprint is:

```
AA:B8:B4:A6:09:EC:1A:34:4A:7E:D1:08:F4:5B:F5:F1:2F:87:10:26:BA:8C:36:D4:BD:34:B6:39:47:1D:63:09
```

The key never meets the build: the job that runs Gradle (and with it every plugin and library) has no secrets and produces an unsigned APK. A separate job that checks out nothing and runs no build code signs that APK, then refuses to pass it on unless it is signed by exactly this certificate and its contents are unchanged.

The [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) only accepts APKs signed with this key.
