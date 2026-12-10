# Arena Pilot

A professional Android companion app for [arena.ai](https://arena.ai) Agent Mode users.
It keeps the status of your agents in a persistent notification, shows their work as a
chat-like timeline, lets you reply straight from the notification shade — and updates
itself without ever making you download an APK by hand again.

> **Status:** Phase 1 + self-updater + brand redesign (see [`docs/SPECYFIKACJA.md`](docs/SPECYFIKACJA.md)).
> This is an **unofficial, third-party** project. It is not affiliated with Arena.

## What it does

- **Live Agent Status notification** — grouped, ongoing, `MessagingStyle` conversation with step progress, elapsed time, estimated cost and actions (`Open`, `Mute 30 min`, `Mark for review`).
- **Reply from the notification** — `RemoteInput` queues your text and injects it into the chat input inside the embedded WebView.
- **Mission Control / Chat / in-app Arena browser** — every plan step, tool call, file write, image, question and error as a message bubble, with local notes and search.
- **Embedded WebView monitor** — `arena_observer.js`, a defensive 3-layer observer (`MutationObserver` + status-phrase recognition + raw text parsing), heartbeat and deduplication.
- **Self-updater** — checks [GitHub Releases](https://github.com/rejson59/arena.ai-app/releases) on launch and every 12 h, downloads the new APK in the background (Wi-Fi only by default), and posts one notification with an `Install` action. One tap in Android's installer and you're done.
- **Always usable** — a realistic demo feed means the whole UI and notification engine work on first launch, with no login, no network and no account.
- **Privacy first** — no account, no telemetry by default, secrets redacted before storage, export / wipe everything in one tap.
- **Reliability** — foreground service, `START_STICKY`, boot receiver, WorkManager stall checks, quiet hours and a battery-saver mode.

## Visual language

The UI follows Arena's 2026 rebrand: weathered notebook paper (`#F5F0DC`) and worn-leather
darks (`#262622`), an academic serif for headlines, monospace for technical numbers, thin
vertical "measurement" lines (the pillar motif), and the five brand colours
(yellow `#F0B400`, red `#F0503C`, blue `#288CF0`, green `#3CB43C`, teal `#28B4B4`)
used as semantic status accents. The launcher icon is an original pillar/pedestal mark —
inspired by the design language, **not** a copy of Arena's logo. Two themes: **Paper**
(default) and **Leather** (dark), switchable in Settings.

## Getting the APK

The APK is built in CI (this sandbox has no Android SDK):

1. Open the **[latest Release](https://github.com/rejson59/arena.ai-app/releases/latest)**.
2. Download `ArenaPilot-vX.Y.Z.apk` and install it (enable "Install unknown apps").
3. Pushing a `v*` tag automatically rebuilds and attaches the APK. Every push also uploads an artifact in **Actions → Build APK**.

Local build: Android Studio (JDK 17) → `./gradlew assembleDebug`, output in
`app/build/outputs/apk/debug/`.

> ⚠️ **If you installed v0.1.0:** it was signed with a temporary CI debug key. v0.2.0+ uses a
> stable update key, so Android will reject it as an update. Uninstall v0.1.0 once, install
> v0.2.0 — from then on the in-app updater works without reinstalling. See "Signing" below.

## Self-updater and signing

Android only installs an update signed with **the same certificate** as the installed app.
Both `debug` and `release` builds therefore use the dedicated keystore
`app/signing/arena-pilot-update.p12` (PKCS#12, Java-compatible algorithms). This key signs
only this sideloaded app's APKs and grants no access to any service; the updater only ever
downloads from this repository's releases. If the repo becomes public and you want the key
out of Git, move it to GitHub Secrets and inject it via environment variables in the workflow.

Releasing a new version: bump `versionCode` / `versionName` in `app/build.gradle.kts`,
commit, then `git tag vX.Y.Z && git push origin vX.Y.Z`. CI builds and attaches the APK;
installed apps pick it up automatically.

Android always requires **one** confirmation in the system installer for apps from unknown
sources — that single tap is the only step the app cannot do for you. Fully silent
installation is not possible without device-owner/root privileges, and is deliberately
not implemented.

## Diagnostics (opt-in, off by default)

See [`docs/DIAGNOSTYKA.md`](docs/DIAGNOSTYKA.md) for the full data dictionary.

- A local ring buffer (max 500 redacted technical entries) is always available: export it,
  share it, or clear it from Settings → Diagnostics.
- Automatic upload is **off by default**. When you enable it and provide a Supabase project
  URL + publishable key, redacted reports are appended to an insert-only table (RLS).
- Connected to the existing **`rejson-widgets`** Supabase project (`eu-central-1`),
  table `arena_pilot_diagnostics`. Migrations applied: insert-only for the publishable
  key, SELECT reserved for the owner, extra grants revoked from `anon`.
  The project URL and public key are pre-filled in the APK — flipping the switch is enough.
- **Never collected:** prompt text, WebView page content, files, cookies, tokens, e-mails,
  clipboard, contacts, location.
- **No remote control.** The app has no remote-command, accessibility-service or remote-code
  capability. Reports let the maintainer fix bugs; they cannot control your device.

## Tech

Kotlin 2.0 · Jetpack Compose + Material 3 · `StateFlow`/coroutines · `NotificationCompat`
(`MessagingStyle`, `RemoteInput`, channels, groups) · `WebView` + `JavascriptInterface` ·
WorkManager · `HttpURLConnection` for updates and reports · `FileProvider` for installs ·
local JSON stores · minSdk 26, targetSdk 35.

No Supabase, Vercel, Firebase or other cloud dependency **at runtime by default**.

## Known limitations

- Arena may block login inside an embedded WebView; demo mode and manual import remain fully functional.
- DOM observation is an unofficial integration and is sensitive to UI changes — the observer degrades instead of crashing. Review Arena's [Terms of Use](https://arena.ai/terms-of-use) and [Privacy Policy](https://arena.ai/privacy-policy).
- Live updates require the app process to be running. Push while completely closed would need FCM or a relay — out of scope for the zero-cloud build.
- Cost figures are estimates: Arena does not publish credit balances or per-task prices.
- GitHub API unauthenticated rate limits (60/h per IP) are far above our 12 h check interval.

## Documentation

| File | Contents |
| --- | --- |
| [`docs/SPECYFIKACJA.md`](docs/SPECYFIKACJA.md) | Final specification, feature catalogue, architecture, roadmap |
| [`docs/DIAGNOSTYKA.md`](docs/DIAGNOSTYKA.md) | Diagnostics data dictionary and Supabase setup |
| [`docs/PROPOZYCJA_v2_ANDROID.md`](docs/PROPOZYCJA_v2_ANDROID.md) | Superseded — Android variants and decision analysis |
| [`docs/PROPOZYCJA_PRODUKTU.md`](docs/PROPOZYCJA_PRODUKTU.md) | Superseded — initial web-dashboard concept + research |
