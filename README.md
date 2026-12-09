# Arena Pilot

A professional Android companion app for [arena.ai](https://arena.ai) Agent Mode users.
It keeps the status of your agents in a persistent notification and shows their work as a chat-like
timeline — with quick replies straight from the notification shade.

> **Status:** Phase 1 (see [`docs/SPECYFIKACJA.md`](docs/SPECYFIKACJA.md) for the full product spec).
> This is an **unofficial, third-party** project. It is not affiliated with Arena.

## What it does

- **Live Agent Status notification** — grouped, ongoing, with step progress, elapsed time, estimated cost and actions (`Open`, `Mute 30 min`, `Mark for review`).
- **Reply from the notification** — `RemoteInput` queues your text and injects it into the chat input inside the embedded WebView.
- **Mission Control** — all sessions and 4 KPIs at a glance.
- **Chat / Timeline** — every plan step, tool call, file write, image, question and error as a message bubble, with local notes and search.
- **Embedded browser** — opens `arena.ai/agent` in a WebView and injects `arena_observer.js`, a defensive 3-layer observer (`MutationObserver` + status-phrase recognition + raw text parsing).
- **Always usable** — a realistic demo feed means the whole UI and notification engine work on first launch, with no login, no network and no account.
- **Privacy first** — no backend, no telemetry, no account; secrets are redacted before anything is stored; export / wipe everything in one tap.
- **Reliability** — foreground service, `START_STICKY`, boot receiver, WorkManager stall checks, quiet hours and a battery-saver mode.

## Getting the APK

The APK is built in CI (this sandbox has no Android SDK):

1. Push a commit to this branch.
2. Open **Actions → Build APK →** the latest run.
3. Download the `arena-pilot-debug-apk` artifact and install `app-debug.apk` on your phone
   (enable "Install unknown apps" for the file manager / browser).
4. Pushing a `v*` tag additionally attaches the APK to a GitHub **Release**.

To build locally instead: open the project in Android Studio (JDK 17) and run
`./gradlew assembleDebug` — output lands in `app/build/outputs/apk/debug/`.

## Tech

Kotlin 2.0 · Jetpack Compose + Material 3 · `StateFlow`/coroutines · `NotificationCompat`
(`MessagingStyle`, `RemoteInput`, channels, groups) · `WebView` + `JavascriptInterface` ·
WorkManager · local JSON event store · minSdk 26, targetSdk 35.

No Supabase, no Vercel, no Firebase, no cloud dependencies at runtime.

## Known limitations

- Arena may block login inside an embedded WebView; the demo mode and manual import remain fully functional in that case.
- Observing the page DOM is an unofficial integration and is sensitive to UI changes — the observer degrades instead of crashing. Please review Arena's [Terms of Use](https://arena.ai/terms-of-use) and [Privacy Policy](https://arena.ai/privacy-policy) before use.
- Live updates require the app process to be running. Push while completely closed would need FCM or a relay — deliberately out of scope for the zero-cloud build.
- Cost figures are estimates: Arena does not publish credit balances or per-task prices.

## Documentation

| File | Contents |
| --- | --- |
| [`docs/SPECYFIKACJA.md`](docs/SPECYFIKACJA.md) | Final specification, full feature catalogue, architecture, roadmap |
| [`docs/PROPOZYCJA_v2_ANDROID.md`](docs/PROPOZYCJA_v2_ANDROID.md) | Superseded — Android variants and decision analysis |
| [`docs/PROPOZYCJA_PRODUKTU.md`](docs/PROPOZYCJA_PRODUKTU.md) | Superseded — initial web-dashboard concept + research |
