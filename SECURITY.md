# Security policy

## Supported versions

Only the latest release receives fixes. Pre-releases and the old `0.1.0-alpha.*` builds are not supported: update to the latest version first.

| Version | Supported |
| ------- | --------- |
| Latest 1.x | Yes |
| Older releases | No |

## Reporting a vulnerability

Please **do not open a public issue** for security problems.

Report it privately through GitHub: open the repository's **Security** tab and choose **Report a vulnerability**. Include:

- DarkQuest version, headset model and Horizon OS build (the first lines of **Copy diagnostics** have them);
- what an attacker can do and what they need (another app on the headset, someone on the same Wi-Fi, physical access...);
- steps to reproduce, or a proof of concept.

You can expect a first answer within 7 days. Once a fix is released, the report can be made public, with credit if you want it.

## How DarkQuest is built to be safe

DarkQuest uses the headset's own **wireless debugging** to get the Android shell identity, which is powerful. These are the limits it keeps:

- **Localhost only.** It only connects to `127.0.0.1` on the headset itself. Discovered services on other addresses are ignored.
- **Fixed commands.** It only runs a fixed set of shell commands (display power on/off, a self-check, granting itself `WRITE_SECURE_SETTINGS`). No command is built from user input or network data.
- **Its own pairing key.** The ADB key is generated on the headset, stored encrypted with an AES key held in the Android Keystore, and excluded from cloud backup and device transfer.
- **Nothing exposed to other apps.** The service is not exported, and the notification actions use immutable intents.
- **No network access beyond the headset.** No analytics, no accounts, no data sent anywhere. Diagnostics stay on the device until you copy them, and they contain no keys, codes or addresses.

## Known trade-offs (not vulnerabilities)

- **Wireless debugging stays on.** DarkQuest turns it on when needed and never turns it off, so other apps that rely on it keep working. Anyone else still needs a pairing code shown on the headset to connect.
- **The key is in memory while the app runs.** The Android Keystore protects it at rest; libadb needs the raw RSA key to sign, so a rooted device could read it from memory.
- **Release signing.** Releases are signed by CI with a key kept in GitHub Secrets. Only install APKs from this repository's releases, and check that updates install in place: an APK signed with a different key will not.
