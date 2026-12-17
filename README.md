<div align="center">

<img src="assets/logo.svg" width="112" alt="DarkQuest logo">

# DarkQuest

**Listen with the displays off on Meta Quest 3.**

The panels really go dark (backlight off, not a black image) while your music, podcast or video keeps playing.

[![Latest release](https://img.shields.io/github/v/release/luizbizzio/dark-quest?label=download&color=F4B860)](https://github.com/luizbizzio/dark-quest/releases/latest)
[![License](https://img.shields.io/github/license/luizbizzio/dark-quest?color=9AA3B2)](LICENSE)

<img src="assets/screenshot-ready.png" width="260" alt="DarkQuest ready to turn the displays off">
&nbsp;&nbsp;
<img src="assets/screenshot-setup.png" width="260" alt="DarkQuest one-time setup">

</div>

## ✨ What it does

1. Start audio in any app that keeps playing in the background.
2. Open DarkQuest and tap **Turn displays off**.
3. The screens go dark and the sound keeps going. **Lock and unlock** the headset to bring them back.

No computer, no cable, no account. Free and open source.

## 📥 Install

Everything happens on the headset:

1. In the Quest browser, open the [latest release](https://github.com/luizbizzio/dark-quest/releases/latest) and download `DarkQuest-vX.Y.Z.apk`.
2. Open the **Files** app on the Quest, go to **Downloads** and tap the APK.
3. Confirm the installation. DarkQuest appears in the App Library under **Unknown sources**.

To update, do the same with the new version: it installs over the old one and keeps the pairing.

## 🔗 First-time setup (about a minute)

DarkQuest pairs once with the headset's own **Wireless debugging**. That is what lets it switch the panels off; see [why](#-why-wireless-debugging) below.

1. **Connect to Wi-Fi.** Internet is not needed, but Android only runs wireless debugging on Wi-Fi.
2. Tap **Open Wireless debugging**.
   - **Developer options off?** DarkQuest opens the app info of *Android Settings*. Tap **Open**, go to **About** and tap **Build number** 7 times. Then come back to DarkQuest and tap the button again.
   - **Developer options on:** the Wireless debugging screen opens. Turn it on and choose **Pair device with pairing code**.
3. **Type the 6-digit code** shown by Android into DarkQuest. Pairing starts by itself on the last digit.

The status turns to **Ready**. You won't need to do this again, even after a reboot (as long as Horizon OS lets DarkQuest turn wireless debugging back on; the app tells you if it can't).

## 🕹️ Everyday use

| To… | Do this |
| --- | --- |
| **Turn the displays off** | Start your audio, open DarkQuest, tap **Turn displays off**. |
| **Turn them back on** | Press the power button to lock, then unlock. Or tap **Turn displays on** in the notification. |
| **Turn off later** | Tap **Turn off after** and pick 15 to 120 minutes. The displays go dark when the time is up; the audio never stops. Tap **Cancel** to give up. |
| **Change the language** | DarkQuest follows the headset language. Tap the pill in the top-left corner to pick any of the 25 languages Meta Quest supports. |

Stay seated while the displays are off, and restart the headset if anything ever gets stuck.

## ❓ Questions

**Does it drain the battery?**
Faster than sleep: the headset stays awake (tracking and audio keep running), only the panels are off. A session ends by itself after eight hours at most.

**Does it break other apps that use wireless debugging?**
No. DarkQuest turns wireless debugging on when it needs it and never turns it off.

**It says "Setup needed" again.**
The headset forgot the pairing (for example, after *Revoke debugging authorizations*). Pair again with a new code.

**Something doesn't work.**
Tap **Copy diagnostics** at the bottom of the app and paste it in an [issue](https://github.com/luizbizzio/dark-quest/issues). It has the version, headset and recent events, and no keys, codes or addresses.

## 🔒 Why wireless debugging?

Turning a panel off while the headset stays awake needs Android's shell identity (`cmd display power-off`). A normal app can't get it: brightness zero only dims the screen, and locking the headset puts it to sleep, which stops most audio.

So DarkQuest connects to the headset's own wireless debugging on `127.0.0.1`. It runs a few fixed commands and nothing else. Nothing leaves the headset. Details in [SECURITY.md](SECURITY.md).

## 🤝 Contributing

Bug reports, translation fixes and pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md).

## 📄 License

By Luiz Bizzio. [Apache License 2.0](LICENSE). Third-party components are listed in [NOTICE](NOTICE).
