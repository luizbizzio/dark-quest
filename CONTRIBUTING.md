# Contributing to DarkQuest

Thanks for helping! Bug reports, translation fixes and small, focused pull requests are all welcome.

## Reporting a bug

Open an issue with:

- what you did, what you expected and what happened;
- the text from **Copy diagnostics** (bottom of the app). It has the version, headset, Horizon OS build and recent events, and no keys, codes or addresses.

Security problems go through a private report instead: see [SECURITY.md](SECURITY.md).

## Building

- JDK 17, Android SDK 35, Gradle 8.9.
- `gradle :app:testDebugUnitTest :app:lintRelease :app:assembleRelease`
- Without the `DARKQUEST_KEYSTORE` variable the build uses the default debug key. A debug-signed APK cannot update the release version in place: uninstall it first (you will need to pair again).

CI runs the unit tests, lint (errors fail the build) and the release build on every push and pull request.

## Testing on a headset

CI cannot test headset behavior. Before opening a pull request that touches the connection, display or settings code, please check on a Quest:

- first pairing from a fresh install, with developer options off and on;
- **Turn displays off**, then lock and unlock to bring them back;
- the **Turn off after** delay and **Cancel**;
- a reboot, then turning the displays off again without pairing.

Say in the pull request which headset and Horizon OS build you used.

## Code guidelines

- Kotlin, no extra libraries unless really needed. The UI is built in code (no XML layouts).
- Keep the security limits described in [SECURITY.md](SECURITY.md): localhost only, fixed shell commands, nothing exported.
- Horizon OS redirects many generic `Settings.ACTION_*` intents to its own settings. Use explicit `com.android.settings` components or `setPackage("com.android.settings")`, and test on a headset.
- User-facing text goes in `res/values/strings.xml`, never hard-coded.

## Translations

DarkQuest ships in the 25 languages Meta Quest supports. Each one has its own `app/src/main/res/values-*/strings.xml` (`values` is English).

- To fix a translation, edit that language's file. Native speakers are very welcome.
- Use the names Android shows on the headset for settings screens (for example, *Wireless debugging*, *Build number*).
- When adding a new string, add it to `values/strings.xml` and, if you can, to the other languages. Missing ones fall back to English.
- Escape apostrophes as `\'` and keep placeholders like `%1$s` unchanged.

## Pull requests

- One topic per pull request, with a short description of what and why.
- Don't bump `versionName`/`versionCode`: releases are cut by the maintainer, and CI publishes a release whenever `versionName` changes.
- Never commit keystores, passwords or `local.properties`.

By contributing, you agree that your contribution is licensed under the [Apache License 2.0](LICENSE).
