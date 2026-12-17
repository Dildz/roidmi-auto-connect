# Roidmi Auto-Connect

My Roidmi 3S Bluetooth FM transmitter never reconnects to my phone when I start the car. My old car's stereo and my Bluetooth headset always did, on the same phone, so the problem is the Roidmi. When it powers up it waits for the phone to connect, and Android phones don't keep looking for a device that went away. I used to connect it by hand every trip, then used a MacroDroid macro, which needed MacroDroid and its helper app running all the time.

This is a small Android app that does the one job. When you open an app you've picked (Google Maps, Spotify, anything), it checks whether the Roidmi is connected. If it isn't, it connects it. A Quick Settings tile covers the times you're already in an app when you get in the car: tap it to connect, tap again to disconnect.

It works with any paired Bluetooth audio device you pick in the app, so it should help with other transmitters that have the same habit. No ads, no tracking, no internet permission.

## What to expect

- In my car the Roidmi connects about 2 seconds after I open Maps or Spotify.
- If the Roidmi is off (you opened Spotify at home), the app tries once (about 13 seconds), then leaves it alone for 30 seconds.
- Tested on a Samsung Galaxy A36 5G with Android 17 (One UI 9). It needs Android 12 or newer. Other phones should work, but I haven't tried them.

## Install

1. Download `roidmi-auto-connect-vX.Y.Z.apk` from the [latest release](../../releases/latest).
2. Pause Play Protect. It blocks any app installed from a browser or file manager that uses an accessibility service, and shows "App blocked to protect your device". This app needs accessibility to see when Maps or Spotify opens, so it gets blocked. Open the **Play Store**, tap your profile picture > **Play Protect** > ⚙ > **Scan apps with Play Protect**, and choose **Pause**. Scanning turns itself back on after 24 hours.
3. Open the APK. Android asks you to allow installs from your browser or file manager the first time.
4. Updates install over the top of the old version and keep your settings. Play Protect only asks to scan an update first, so there's no need to pause it again.

### Checking the APK (optional)

Every release is built by [GitHub Actions](.github/workflows/release.yml) from the code in this repo, not on my PC. You can check that the file you downloaded came from that build:

- **Provenance:** with the [GitHub CLI](https://cli.github.com/), run `gh attestation verify roidmi-auto-connect-vX.Y.Z.apk -R Dildz/roidmi-auto-connect`.
- **Checksum:** compare the file's SHA-256 with the one in the release notes and `SHA256SUMS.txt`.
- **Signing key:** `apksigner verify --print-certs` should show the SHA-256 certificate digest `9f77adf58e2e4d7549952b81e145aa872bd13d5dba10be33614de21588b5c8ed`.

## Setup

1. Pair the Roidmi in Bluetooth settings first, with **Media audio** on. Leave Bluetooth on, because the app doesn't turn it on for you.
2. Open the app and tap **Allow Nearby devices**. Pick your transmitter from the paired devices list.
3. Tap **+ Add apps** and choose the apps that should trigger a connect.
4. Tap **Accessibility settings** in the app and find Roidmi Auto-Connect (on Samsung it's under **Installed apps**). The app uses accessibility only to see which app comes to the front. It doesn't read the screen.
5. It will be greyed out, because Android restricts accessibility for sideloaded apps. That's expected: tap it anyway and close the message ("App was denied access" on Samsung, "Restricted setting" on other phones).

   <img src="screenshots/1-restricted-setting.jpg" width="230" alt="Greyed-out entry and the App was denied access message">

6. Go to Settings > Apps > Roidmi Auto-Connect > ⋮ > **Allow restricted settings**. That menu item only appears after you've seen the message in step 5.

   <img src="screenshots/2-allow-restricted-settings.jpg" width="230" alt="App info menu with Allow restricted settings">

7. Go back to Accessibility, turn Roidmi Auto-Connect on and tap **Allow**.

   <img src="screenshots/3-allow-accessibility.jpg" width="230" alt="Allow full control prompt">

8. Tap **Allow unrestricted** under Battery and tap **OK**. On Samsung, also add the app to **Never sleeping apps** (Settings > Battery > Background usage limits), or One UI may freeze it.

   <img src="screenshots/4-battery-unrestricted.jpg" width="230" alt="Stop optimising battery usage prompt">

9. Tap **Add tile** and **Add** to put the Roidmi tile in Quick Settings. On One UI you can stretch it to 2x1 in the edit screen (pencil icon), so it shows "Connected" or "Not connected".

   <img src="screenshots/5-add-tile.jpg" width="230" alt="Add this button prompt for the Roidmi tile">

When everything is set up, the app looks like this:

<img src="screenshots/6-done.jpg" width="230" alt="Finished setup: service on, battery unrestricted, tile added">

Android's Advanced Protection Mode blocks accessibility services that aren't accessibility tools, so leave it off.

## How it works

- **Trigger:** an accessibility service that only gets told when one of your picked apps comes to the front. Android does the filtering, so the app doesn't poll and uses almost no battery. Clearing all apps from recents doesn't stop it.
- **Connect:** calls Android's hidden `BluetoothA2dp.connect()` through reflection. It needs only the Nearby devices permission, and works on Android 17 with a current targetSdk (37).
- **Retries:** none. Each failed attempt makes One UI show a "couldn't connect" popup, so the app tries once, then a 30 second cooldown for app triggers. The tile ignores the cooldown. The "connected" / "couldn't connect" popups are Samsung's own and an app can't hide them.
- **Log:** triggers, attempts, results and the Roidmi connecting or dropping go to `events.log`, capped at 128 KB. With USB debugging on you can read it with `adb pull /sdcard/Android/data/com.dildz.roidmiautoconnect/files/`.

## Building it yourself

You need JDK 17 and the Android SDK with platform 37.

```
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. A debug build is signed with your own debug key, so uninstall the release version before installing it.

## License

MIT, see [LICENSE](LICENSE).
