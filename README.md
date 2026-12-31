# WizDroid

Shows everything on an Android phone as one map, so you can see at a glance what fills it.

Every file is a block, and the bigger the file, the bigger the block. Folders are framed and named, colours
stand for file types. Apps, Android itself and free space are on the same map, so it always adds up to
the full capacity of the phone.

- **Map:** tap a block for details, double-tap to go into a folder, pinch to zoom.
- **Folders:** the same data as a list, largest first.
- **Files:** the 500 largest files on the phone, with search.
- **Types:** what the colours mean, and how much space each type takes.
- **Clean up:** delete files and folders, or jump to an app's settings to clear its cache or uninstall it.

No ads, no paid version, no tracking. The app has no dependencies and does not ask for internet
access, so nothing it reads can leave the phone.

## Install

Download the APK from the [releases page](https://github.com/Byzz2077/WizDroid/releases). Android 11 or
later is required.

On first start the app asks for two permissions:

| Permission | Why |
| --- | --- |
| All files access | To measure files, and to delete the ones you choose |
| Usage access | Android only reveals the size of other apps to apps that have it |

If the switch for usage access is greyed out, open WizDroid's App info, tap the menu at the top right and
choose **Allow restricted settings**. Android asks for this with apps that do not come from an app store.

## What Android does not allow

No app can see all of the storage without root. WizDroid shows what it cannot look into instead of
leaving it out:

- **App data** is one block per app. Android reveals its size but not its contents.
- **Hidden data** is used space that Android does not explain. It can hold Samsung's Secure Folder, a
  work profile, other users and system data.
- **Android system** is the part of the storage that is reserved for Android itself.

Sizes are the space taken on disk, in decimal units (1 GB = 1,000,000,000 bytes) like in Android's own
settings. SD cards are not supported yet.

## Build

```sh
./gradlew assembleRelease
```

This needs JDK 17 or later and the Android SDK. The APK ends up in `app/build/outputs/apk/release`. See
[signing/README.md](signing/README.md) for signing it with your own key.

| Command | Runs |
| --- | --- |
| `./gradlew testDebugUnitTest` | Tests for the scanner, the size accounting and the map layout |
| `scripts/emulator-test.sh <apks> <results>` | Tests on a connected emulator. It adds sample files, so do not use it on your own phone |

The code is plain Java. `core` has no Android in it and can be tested anywhere, `scan` reads the phone,
and `ui` is the app itself.

## License

[GPL-3.0-or-later](LICENSE). WizDroid is an independent project and is not affiliated with WizTree.
