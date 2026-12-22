<p align="center">
  <img src=".github/hero.png" alt="AniSync, a native AniList client for Android" width="100%">
</p>

<p align="center">
  <a href="https://github.com/Marco-9456/AniSync/releases/latest"><img src=".github/badges/badge-github.png" height="35" alt="GitHub Releases"></a>&nbsp;
  <a href="https://f-droid.org/packages/com.anisync.android/"><img src=".github/badges/badge-fdroid.png" height="35" alt="F-Droid"></a>&nbsp;
  <a href="#download"><img src=".github/badges/badge-android.png" height="35" alt="Android 8+"></a>&nbsp;
  <a href="docs/CHANGELOG.md"><img src=".github/badges/badge-changelog.png" height="35" alt="Changelog"></a>&nbsp;
  <a href="https://hosted.weblate.org/engage/anisync/"><img src=".github/badges/badge-weblate.png" height="35" alt="Weblate"></a>&nbsp;
  <a href="LICENSE"><img src=".github/badges/badge-license.png" height="35" alt="GPLv3 License"></a>&nbsp;
  <a href="https://github.com/Marco-9456/AniSync/stargazers"><img src=".github/badges/badge-stars.png" height="35" alt="Star on GitHub"></a>
</p>

AniSync is a native Android client for [AniList](https://anilist.co), written in Kotlin with Jetpack Compose and Material 3 Expressive. It runs on Android 8.0 (API 26) and newer, is free and open source with no ads or trackers, and is not affiliated with AniList.

## Download

AniSync is officially available in two places:

- **[F-Droid](https://f-droid.org/packages/com.anisync.android/)**: Official F-Droid package with reproducible builds. Updates usually show up a few days after a GitHub release.
- **[GitHub Releases](https://github.com/Marco-9456/AniSync/releases/latest)**: APKs go up as soon as a release is tagged. Includes a built-in updater (stable and pre-release channels) and works with [Obtainium](https://github.com/ImranR98/Obtainium).

On GitHub, most modern Android phones use `arm64-v8a`. If you aren't sure what your device needs, install the `universal` APK. Avoid third-party APK mirror sites.

See [CHANGELOG.md](docs/CHANGELOG.md) or the [releases page](https://github.com/Marco-9456/AniSync/releases) for full release notes.

## Features

- Anime and manga tracking across all AniList statuses and custom lists, with one-tap progress buttons on cards, scores (including advanced scoring), volumes, rewatches, watch priority, notes, and bulk editing.
- Discovery and search for trending, seasonal, upcoming, and newly added titles, plus a weekly airing calendar and genre/tag filters.
- Media, character, staff, and studio pages with dub-language voice actor filtering, reviews, recommendations, streaming links, and opening/ending previews via [AnimeThemes](https://animethemes.moe).
- Following and global feeds, full AniList forums, direct messages, and follow requests, with rich-text formatting, spoiler tags, and image/GIF/video uploads.
- Profiles with activity heatmaps, browsable lists, and side-by-side list comparison with other users.
- Watch statistics, monthly and yearly story recaps generated locally on-device, and a Share Studio for exporting shareable cards.
- Five home-screen widgets (Up Next, Airing Today, Weekly Calendar, Trending, and Watch Progress) and grouped airing, social, and forum notifications.
- Multi-account switching, adaptive two-pane layouts on tablets and foldables, and optional app lock using your device's biometrics or screen lock.
- Material 3 Expressive theming with dynamic color, pure-black AMOLED mode, custom palettes, artwork and profile tinting, and Expressive or Standard motion.
- Data-usage controls for automatic refreshes, background polling intervals, and request pacing against AniList's rate limits.

<p align="center">
  <img src=".github/showcase.png" width="100%" alt="AniSync feature overview: library, artwork-tinted media details, discover, community and grouped notifications, profiles, stats and monthly recaps, and look and feel">
</p>

<p align="center">
  <img src=".github/share-cards.png" width="100%" alt="AniSync Share Studio customizer, exported Bento share card, and November monthly recap story slide">
</p>

## Translations

AniSync is translated by the community on [Weblate](https://hosted.weblate.org/engage/anisync/). You can pick an app language independently of your phone's system language under **Settings > General > App language**.

[![AniSync translation status on Weblate](https://hosted.weblate.org/widget/anisync/app/multi-auto.svg)](https://hosted.weblate.org/engage/anisync/)

To help translate or clean up wording, pick a language on [Weblate](https://hosted.weblate.org/engage/anisync/) and edit directly in the browser (no Git or coding setup needed). If your language isn't listed yet, request it in [GitHub Discussions](https://github.com/Marco-9456/AniSync/discussions).

## Contributing

Bug reports and feature requests belong in [GitHub Issues](https://github.com/Marco-9456/AniSync/issues). For questions or general discussion, use [GitHub Discussions](https://github.com/Marco-9456/AniSync/discussions).

If you want to contribute code or build the app from source, check [CONTRIBUTING.md](docs/CONTRIBUTING.md) for setup, style conventions, and PR guidelines. Building locally doesn't require any API keys; `./gradlew assembleStableDebug` produces a debug build (`com.anisync.android.debug`) that installs alongside the release app.

## Support

AniSync is free, ad-free, and developed in my spare time. Tips are completely optional, with no perks or locked features attached.

<p>
  <a href="https://ko-fi.com/marco_9456"><img src=".github/badges/support-kofi.png" height="96" alt="Support on Ko-fi - Leave a one-off tip"></a>&nbsp;&nbsp;
  <a href="https://github.com/sponsors/Marco-9456"><img src=".github/badges/support-github.png" height="96" alt="GitHub Sponsors - Tip through GitHub"></a>
</p>

Starring the repo, reporting bugs, or helping translate on Weblate helps just as much.

## FAQ

**Why isn't AniSync on the Play Store?**  
I need MONEY <img src="https://files.catbox.moe/uqa4ad.jpg" width="50" alt="Dutch van der Linde">, and rent or a new laptop comes before paying Google.

**Is it free? Are there ads or trackers?**  
Yes, completely free and open source under GPLv3. No ads, analytics, or telemetry.

**Is it safe to log in?**  
Sign-in goes through AniList's official OAuth page, so AniSync never sees your password. Your access token is encrypted locally with AES-256-GCM and is only sent to AniList's API.

**Will it come to iOS?**  
Probably not. I don't want to port it with Compose Multiplatform, and learning Swift and SwiftUI isn't in my plans right now, so it's staying Android-only.

**Why isn't AniSync on the AniList clients list?**  
I submitted it to be listed, and a moderator turned it down, initially over the release thread and later because they thought the app was vibecoded. I asked how they came to that conclusion and didn't hear back. If another mod reviews the repo down the line and changes their mind, great; if not, no hard feelings. I still love AniList.

## Acknowledgments

- [AniList](https://anilist.co) for its GraphQL API
- [AnimeThemes](https://animethemes.moe) for opening and ending theme data
- [Seal](https://github.com/JunkFood02/Seal) and [ReadYou](https://github.com/ReadYouApp/ReadYou) for UI inspiration
- [Weblate](https://hosted.weblate.org/engage/anisync/) and everyone who has contributed code, bug reports, or translations

## License

AniSync's source code is licensed under the [GNU General Public License v3.0](LICENSE).

While the source code is free to fork and modify under GPLv3, the **AniSync** name and branding are reserved. Forks and unofficial builds may not use "AniSync" as the name for an AniList client.
