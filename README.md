<div align="center">

# BananaKeyboard

**An Android keyboard for dual-screen handhelds. Type on the bottom screen, even when the app is on the top one.**

[![Release](https://img.shields.io/github/v/release/marlupatrocinio/BananaKeyboard)](https://github.com/marlupatrocinio/BananaKeyboard/releases/latest)
[![Android](https://img.shields.io/badge/Android-11%2B-3ddc84)](#requirements)
[![License](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

<img src="docs/img/both-screens.png" width="520" alt="A text field on the top screen, with the Retro keyboard filling the bottom screen">

</div>

Android normally opens the keyboard on the same screen as the text field, where
it covers half of your app. BananaKeyboard moves the keys to the bottom screen
and leaves the top one free. It needs no root.

## Features

* **Always on the bottom screen**, or on whichever screen you are using. One
  button on the keyboard switches between the two.
* **Two sizes on the bottom screen**: the lower part only, or the full screen
  with a number row.
* **Three themes**: Retro (the look of
  [BananaOS](https://github.com/Bananalinux/BananaLinux)), Android and Minimal.
  Android follows the device's light or dark mode.
* **Your own accent color** for each theme, with red, green and blue sliders or
  ready-made colors.
* **Type with the buttons**: choose keys with the D-pad or left stick. Your apps
  and games get the buttons back when the keyboard closes.
* **Five languages**: English, Portuguese, Spanish, French (AZERTY) and German
  (QWERTZ), with a key to switch.
* **Emoji, a clipboard and a number pad** for number, PIN and phone fields.
* **Fits the screen it opens on.** Keys are laid out for its size, with three
  heights to choose from.
* **Accents**: hold a letter and pick one. Double-tap Shift for capitals. Hold
  Space and slide to move the cursor.
* **Private**: the app has no internet permission, and does not store or log
  what you type. It saves your settings and the emoji you used last. The last 8
  texts you copied are kept in memory only, without those an app marks as
  sensitive.

| Retro, Android and Minimal, full screen |
|---|
| ![The three themes side by side](docs/img/themes.png) |

| Part of the bottom screen | On the top screen |
|---|---|
| ![The compact keyboard](docs/img/compact.png) | ![The keyboard below a text field on the top screen](docs/img/top-screen.png) |

| Accent color, with a live preview |
|---|
| ![The settings page, with ready-made colors and sliders](docs/img/accent.png) |

## Requirements

* Android 11 or newer.
* A second screen that Android reports as a presentation display. Without one,
  it works as a normal keyboard on the main screen.

Tested on the Anbernic RG DDS with Android 16. If you try another device, please
[tell us how it went](https://github.com/marlupatrocinio/BananaKeyboard/issues).

## Install

**Coming from 0.1?** Uninstall it first, then set the keyboard up again. 0.2 is
signed with a new key, so Android cannot install it over 0.1.

1. Download `BananaKeyboard-<version>.apk` from the
   [latest release](https://github.com/marlupatrocinio/BananaKeyboard/releases/latest)
   and open it on the device, or install it from a computer:

   ```bash
   adb install BananaKeyboard-<version>.apk
   ```

2. Open **BananaKeyboard** and tap the yellow buttons in order:
   1. **Turn on BananaKeyboard**
   2. **Allow it to show on the other screen**
   3. **Switch to BananaKeyboard**

   Each button disappears once its step is done. For step 2, Android asks for
   the "display over other apps" permission, which lets the keys appear on a
   different screen from the text field.
3. Try it in the **Type something** box at the end of the same page.

## Use

The buttons above the keys are, from left to right:

| Button | What it does |
|---|---|
| Smiley | opens the emoji; swipe sideways for more. Not in password and number fields |
| Clipboard | shows the texts you copied; tap one to paste it |
| Sliders | opens the settings |
| Two screens | switches between "Always bottom screen" and "Screen I'm using" |
| Arrow | closes the keyboard |

If the text field is itself on the bottom screen, the keyboard takes only the
lower part, so that it does not cover what you are typing.

### With the handheld's buttons

| Button | What it does |
|---|---|
| D-pad, left stick | choose a key |
| A | types it; hold for accents |
| B | deletes |
| Y | space |
| X | Shift |
| L | symbols |
| R | next language, or the emoji if only one is on |
| L2, R2 | move the cursor |
| START | Enter, Search, Next: whatever the key says |
| SELECT | closes the keyboard |

You can turn this off in the settings.

To go back to your old keyboard, tap the globe at the bottom of the screen with
the text field, or change it in Android's keyboard settings.

### Current limits

* No suggestions, autocorrect or swipe typing.
* Some apps, such as Android's Files, hide windows drawn over other apps. There
  the keyboard still opens on the bottom screen, but on some devices the app
  behind it turns black until you close the keyboard.
* While open, the keyboard covers whatever is on that part of the bottom screen.

## Build from source

You need the Android SDK (build-tools and a platform, API 34 or newer), a JDK 17
or newer, Python 3 and Bash. There is no Gradle and nothing else to download.
The script has been run on Windows with Git Bash, where it finds Android
Studio's SDK and JDK by itself. Elsewhere, set `ANDROID_HOME` and `JAVA_HOME`.

```bash
git clone https://github.com/marlupatrocinio/BananaKeyboard.git
cd BananaKeyboard
bash build.sh
adb install -r out/BananaKeyboard-*-test.apk
```

| Path | What it holds |
|---|---|
| [`KeyboardService.java`](src/dev/bananakeyboard/KeyboardService.java) | the keyboard service: which screen the keys open on, and typing into the app |
| [`KeyboardView.java`](src/dev/bananakeyboard/KeyboardView.java) | the keys: pages, drawing and touch |
| [`Buttons.java`](src/dev/bananakeyboard/Buttons.java) | typing with the handheld's buttons |
| [`Theme.java`](src/dev/bananakeyboard/Theme.java) | the themes' colors and the accent |
| [`Layout.java`](src/dev/bananakeyboard/Layout.java), [`Emoji.java`](src/dev/bananakeyboard/Emoji.java) | the languages' letters and accents; the emoji |
| [`SettingsActivity.java`](src/dev/bananakeyboard/SettingsActivity.java) | setup steps and settings |
| [`Prefs.java`](src/dev/bananakeyboard/Prefs.java) | saved settings and their defaults |
| [`build.sh`](build.sh) | test and release builds |

**How it works:** Android always puts a keyboard's own window on the screen of
the text field. BananaKeyboard leaves that window empty and draws the keys in an
overlay on the other screen, or in a presentation window when an app hides
overlays. That window never takes focus, so the text field
keeps it, and the keys type through the normal keyboard connection.

## Help

* Questions, bugs and ideas: [open an issue](https://github.com/marlupatrocinio/BananaKeyboard/issues).
  [What to include](CONTRIBUTING.md#reporting-a-bug).
* What changed in each version: [CHANGELOG.md](CHANGELOG.md).

## Contributing

Maintained by [@marlupatrocinio](https://github.com/marlupatrocinio). Reports
from other devices, new layouts and fixes are welcome: see
[CONTRIBUTING.md](CONTRIBUTING.md).

## License

[MIT](LICENSE). The Retro theme's font and design come from other projects: see
[THIRD_PARTY.md](THIRD_PARTY.md).
