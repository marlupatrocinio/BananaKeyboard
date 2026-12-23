# Contributing

## Reporting a bug

[Open an issue](https://github.com/marlupatrocinio/BananaKeyboard/issues) with:

* the device, Android version and BananaKeyboard version;
* the app you were typing in, and which screen it was on;
* your settings: where the keyboard opens, size and theme;
* what happened, and what you expected.

A log helps. It says which screen the keys opened on, never what you typed:

```bash
adb logcat -d -s BananaKeyboard AndroidRuntime
```

Other apps' crashes can appear in it too, so read it before you post it.

## Changing the code

1. Build and install a test version:
   [Build from source](README.md#build-from-source).
2. Keep each pull request to one change. The app has no dependencies; please
   keep it that way.
3. Never log or store what is typed.
4. Try it on a device, and say which one. Check the keyboard with the text field
   on each screen, in both sizes and in all three themes.

## Making a release

Android accepts an update only if it is signed with the same key as the version
already installed. **Keep the key and its password backed up, and out of this
repository.** If they are lost, nobody can update without uninstalling first.

1. Once only, make the key. It asks for a password:

   ```bash
   keytool -genkeypair -keystore bananakeyboard.jks -alias bananakeyboard -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=BananaKeyboard"
   ```

2. Raise `versionCode` and `versionName` in
   [AndroidManifest.xml](AndroidManifest.xml), and update
   [CHANGELOG.md](CHANGELOG.md).
3. Build, which asks for the password and prints the file's SHA-256:

   ```bash
   KEYSTORE=/path/to/bananakeyboard.jks bash build.sh
   ```

4. Install `out/BananaKeyboard-<version>.apk` on a device and test it. Test
   builds use another key, so uninstall those first.
5. Tag the commit `v<version>` and attach that same APK to the GitHub release.
