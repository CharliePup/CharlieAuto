<p align="center"><img src="docs/logo.svg" width="120" alt="CharlieAuto logo"></p>
<h1 align="center">CharlieAuto</h1>

Streaming sites, live TV, your own media, games and lyrics on the Android Auto screen while you're parked.
CharlieAuto is a personal fork of [Layby](https://github.com/macchinina/layby) 5.0.0 (MIT License).

## What's different from Layby

- **Nothing is locked.** Games, the retro console, every cockpit, lyrics and music videos, and My media (Plex, Jellyfin, Emby, Kodi) are always on. There is no Premium, no invite codes and no reminders.
- **No tracking.** Usage statistics and crash reports are removed. A crash is only saved on the phone.
- **Nothing uses the original developer's server.** Online games, world high scores, "where to watch" and Italian fuel prices are gone. Podcast search asks Apple's directory directly, and weather asks Open-Meteo directly.
- **Retro games by folder.** Pick a folder on the phone and every supported game in it is added.
- Its own app ID, so it installs next to Layby, and updates from this repository's releases.

The picture is still hidden while the car is moving. That can't be turned off.

## Install

Android Auto only lists apps that look like they came from an app store, so see the [install guide](docs/INSTALL.md).

## Build

`./gradlew assembleRelease` with JDK 17, after building the VPN library in `wg/` (see `.github/workflows/build.yml`).
GitHub Actions builds every push. See [docs/RELEASING.md](docs/RELEASING.md) for releases and
[UPSTREAM.md](UPSTREAM.md) for following Layby.

## Credits and licences

Made from [Layby](https://github.com/macchinina/layby), © 2026 The Layby authors, [MIT License](LICENSE).
Third-party parts, including the GPL emulators, are listed in [NOTICE.md](NOTICE.md).
Weather data by [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0). Icons: Material Symbols (Apache 2.0).
