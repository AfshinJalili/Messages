# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

The app is native Android (Kotlin, Jetpack Compose). The marketing and download site in `site/` is static web (no build step, no external CDN).

## Users

Persian-speaking Android users whose SMS inbox is flooded with promotional texts. They want their inbox back for people and the codes they need, without signing up for anything and without handing their messages to a server. The website speaks to them in Persian only (`lang="fa"`, RTL).

## Product Purpose

Messages (پیام‌ها) is a private SMS/MMS client for Android. It replaces the phone's default SMS app, quietly moves promotional texts (Persian or English) to Spam without notifying, and keeps everything on the device. Success: a visitor installs the APK, makes it the default SMS app, and stops seeing ads in their inbox.

## Positioning

A Persian-aware spam filter that works with no internet permission at all. No account, no cloud, no ads, free and open source (GPL-3.0). Neighbouring SMS apps either need the network, are not tuned for Persian promotional SMS, or carry ads.

## Operating Context

- Distributed as an APK from GitHub Releases, not Google Play. The site's download page walks through sideloading (unknown sources, Play Protect warning, set as default SMS app).
- Stable, nightly and debug builds install side by side; the site's download page offers stable and nightly.
- Settings → Check for updates opens `download.html?v=<versionName>`.
- Release data reaches the site through `site/release.json`, written at deploy time.

## Capabilities and Constraints

- Spam: built-in rule-based filter for Persian and English promotional SMS; blocked senders and phrases; optional "unknown numbers to spam"; one-tap restore from Spam. Spam does not notify.
- Undo after delete, then a 30-day recycle bin.
- App lock with PIN or fingerprint.
- Local backup file for moving phones; no cloud.
- Gregorian or Jalali calendar, chosen in Settings.
- Android 8 or newer.
- Site: static HTML/CSS/JS in `site/`, Vazirmatn and Lalezar self-hosted, a hand-written WebGL scene, no external CDN or third-party scripts.

## Brand Commitments

- Name: Messages (English launcher), پیام‌ها (Persian). AFSH is the product and design-system name.
- Marketing name on the website: هیسمس (Hissmes), from «هیس» and «اسمس». The app itself is still called پیام‌ها.
- Website mark: a sleeping white message bubble in front of an orange one.
- App icon: two soft 3D bubbles, white in front of light blue, on a blue plate. Three more to choose from in Settings → Appearance: red, a single bubble, and white.
- App palette: Material 3 tokens in `commons/src/main/res/values/colors.xml` (primary cobalt `#0B57D0`). With a red or white icon the app turns coral.
- Official character illustration system in `docs/illustrations.md`: matte-gouache protagonist with GM3 prop accents (cobalt, sky, cyan, mint) or, in the coral palette, crimson, blush and amber ones, with light and dark variants in `app/src/main/assets/illustrations/`. Illustrations never contain text.
- Voice: plain, warm, conversational Persian; short answers; no hype.

## Evidence on Hand

- Character illustrations (blue and coral, light and dark WebP, 448×448): welcome, spam calm, calendar, privacy, permissions, search, archive, starred, unread, inbox.
- App icon in `graphics/`.
- No user testimonials, download counts, press or benchmarks exist; do not invent them.

## Product Principles

- The inbox is for people. Everything else is quietly out of the way, never lost.
- Nothing leaves the phone.
- Show the app doing its job instead of claiming it.
- Plain Persian, short sentences, no marketing inflation.

## Accessibility & Inclusion

Persian text takes no letter-spacing. Honour `prefers-reduced-motion` and `prefers-color-scheme`. Pages must work on low-end Android phones over slow connections.
