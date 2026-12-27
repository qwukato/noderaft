<div align="center">

<img src="docs/logo.svg" width="120" alt="noderaft logo">

# Noderaft

**Design interfaces on your phone. Finish them on your desktop.**

A free design editor for Android, iPhone, Windows and Linux, in the spirit of Figma, built with Material 3.

[![Download](https://img.shields.io/github/v/release/qwukato/noderaft?label=download&color=684DAB&style=for-the-badge)](https://github.com/qwukato/noderaft/releases/latest)
[![Telegram](https://img.shields.io/badge/telegram-@noderaft-9A82DB?style=for-the-badge&logo=telegram&logoColor=white)](https://t.me/noderaft)

**[Download](https://github.com/qwukato/noderaft/releases/latest)** &nbsp;·&nbsp; **[Telegram channel](https://t.me/noderaft)** &nbsp;·&nbsp; **[What’s new](CHANGELOG.md)**

<br>

<img src="docs/images/hero.png" width="100%" alt="noderaft on desktop and phone">

</div>

<br>

<table>
<tr>
<td width="33%" valign="top">

### Made for touch

Pinch, pan and long-press work the way you expect on a phone. Hold a layer to see every action, and swipe up on the toolbar to open its properties.

</td>
<td width="33%" valign="top">

### Feels like Figma

You get frames, auto layout, components, constraints, boolean operations and point editing. The keyboard shortcuts are the ones you already know.

</td>
<td width="33%" valign="top">

### Ready for hand-off

Export PNG and SVG, or copy a layer as CSS. Dev mode turns any frame into a responsive web page that you can edit.

</td>
</tr>
</table>

<div align="center">
<img src="docs/images/phones.png" width="100%" alt="Files, editor, properties and layers on a phone">
</div>

## What’s inside

| | |
|---|---|
| **Draw** | Frames, shapes, text, pen and pencil, images and photo fills, plus a library of shapes and icons |
| **Edit vectors** | Points and handles, snapping magnets, booleans, flatten, outline stroke, text to vector |
| **Lay out** | Auto layout, constraints, Figma-style alignment, smart guides, tidy up, fixed-size layers in groups |
| **Style** | Solid and gradient fills, stacked effects, blend modes, reusable styles and a style library |
| **Share** | Preset packs that send your styles and palettes to a friend as one file or a short code |
| **Extend** | Plugins written for Figma, or your own: write one in the app or have an AI write it ([how](docs/plugins.md)) |
| **Hand off** | PNG (1×–4×) and SVG export, SVG import and paste, CSS for any layer, HTML pages with a live preview |
| **Stay current** | The app tells you when a new version is out and installs it in one tap |

Your designs stay on your device. noderaft needs no account and works offline.

## Download

| Platform | File |
|---|---|
| **Android** 8.0 and newer | [`noderaft.apk`](https://github.com/qwukato/noderaft/releases/latest) |
| **Windows** 10 and newer | [`noderaft-setup.exe`](https://github.com/qwukato/noderaft/releases/latest) |
| **Linux**, any distribution | [`noderaft-x86_64.AppImage`](https://github.com/qwukato/noderaft/releases/latest), or `.deb`, `.rpm`, `.tar.gz` |
| **iPhone and iPad**, iOS 15 and newer | [`noderaft.ipa`](https://github.com/qwukato/noderaft/releases/latest) |

Once you have it installed, updates come to you inside the app: look under **Settings → Update**.

<details>
<summary><b>Linux</b>: which file to take</summary>

- **Debian, Ubuntu, Mint**: `sudo apt install ./noderaft-amd64.deb`
- **Fedora, openSUSE**: `sudo rpm -U noderaft-x86_64.rpm`
- **Anything else**: make `noderaft-x86_64.AppImage` executable and run it. Nothing gets installed.

ARM computers have their own files (`arm64`, `aarch64`). The app follows the desktop's dark mode and accent colour (GNOME, KDE).

</details>

<details>
<summary><b>iPhone</b>: how to install the .ipa</summary>

Noderaft isn’t in the App Store, so the file comes without a signature. A sideloading tool signs it with your own Apple ID:
[AltStore](https://altstore.io), [SideStore](https://sidestore.io) or [Sideloadly](https://sideloadly.io).
With a free Apple ID the signature lasts seven days; AltStore and SideStore renew it by themselves.

The first time you open **Phone ⇄ Computer**, allow access to the local network: without it the iPhone can’t see your other devices.

</details>

## Keyboard

| | | | |
|---|---|---|---|
| `V` Move | `F` Frame | `R` Rectangle | `O` Ellipse |
| `T` Text | `P` Pen | `Shift P` Pencil | `L` Line |
| `Ctrl G` Group | `Ctrl D` Duplicate | `Ctrl E` Flatten | `Shift A` Auto layout |
| `Shift 1` Zoom to fit | `Shift 2` Zoom to selection | `Shift X` Swap fill and stroke | `1`…`0` Opacity |

The full list is under **⋮ → Keyboard shortcuts** in the app.

## Community

- News and previews: [**@noderaft**](https://t.me/noderaft) on Telegram
- Author: [**@qwukato**](https://t.me/qwukato)
- Found a bug? [Open an issue](https://github.com/qwukato/noderaft/issues/new)

## Build from source

noderaft is one Kotlin codebase built with [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/). Almost all of it lives in `composeApp/src/commonMain`.

```bash
./gradlew :composeApp:run                  # run on desktop
./gradlew :composeApp:assembleRelease      # Android APK
./gradlew :composeApp:packageMsi           # Windows installer
./gradlew :composeApp:createDistributable && installer/linux/package.sh 1.0.0   # Linux packages
iosApp/package.sh 1.0.0                    # iPhone .ipa (on a Mac)
./gradlew :composeApp:desktopTest          # tests and screenshots
```

You need JDK 17 and the Android SDK (API 35). For the iPhone also a Mac with Xcode 16: open `iosApp/iosApp.xcodeproj`, choose your team and run.

<br>

<div align="center">
<img src="docs/mark.svg" width="28" alt="">
<br>
<sub>noderaft · made with Kotlin and Material 3</sub>
</div>

## License

Noderaft is free software under the **GNU General Public License v3.0 only** (`GPL-3.0-only`) with additional
terms under section 7 — see [`LICENSE`](LICENSE) and [`NOTICE.md`](NOTICE.md).

- Any distributed fork or app that uses this code must publish its **full source code under GPL-3.0** — no
  closed-source copies.
- Keep the copyright notices and the line *"Based on Noderaft by qwukato"* in the About screen.
- The name **Noderaft** and its logo are not licensed: forks must use their own name and logo.

Copyright (C) 2026 qwukato and the Noderaft contributors. Third-party parts: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

