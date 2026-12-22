# Ryadom

[English](README.md) · [Русский](README.ru.md) · [简体中文](README.zh-CN.md)

A family phone prototype for Android. A child picks Mom or Dad, records a voice or video note up to 20 seconds long and reviews it before saving or sending. By default, recordings stay on the phone and calls are simulated.

<img src="docs/home-en.png" alt="Ryadom in English" width="210"> <img src="docs/home-ru.png" alt="Рядом на русском" width="210"> <img src="docs/home-zh.png" alt="在身边简体中文版" width="210">

## Try it on an emulator

Build with JDK 17 and Android SDK 36. Run `./gradlew assembleDebug` to create `app/build/outputs/apk/debug/app-debug.apk`. This debug APK runs on Android 10 or newer and has no external runtime libraries.

Use `adb devices` to find your test emulator. Replace `emulator-5582` in all examples with its ID.

```sh
adb -s emulator-5582 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5582 shell am start -n io.wotori.family/.MainActivity
```

An adult should set up the PIN and try recording before letting a child explore the demo. You can do this without a SIM or a Telegram account. On an unmanaged device the PIN protects parent settings only. The child can still leave the app.

## Language and parents

Tap the lock and enter a six-digit PIN twice on first use. Keep it safe. Five failed attempts trigger a 30-second wait. There is no PIN recovery in this prototype.

Open the lock, enter the PIN and choose **Language → English, Русский or 简体中文 → Save**. The initial setting follows the device language, with English as the fallback. All three languages work offline.

## Calls and contacts

Tap a round avatar at the bottom. The green ring marks the parent used for both calls, recordings and the message list. The selection survives restarts.

1. Open **Numbers and calls**. Enter both international numbers starting with +. Voice and video calls are simulated until individually enabled.
2. **Call** uses SIM by default. You can select Telegram for voice calls. **Video call** uses Telegram. Save your changes. Failed calls never switch providers automatically.
3. Sign in to Telegram on Android, add both parents as contacts and include Telegram in the system VPN. Test both contacts with an adult. Incoming calls are unfiltered. Keep another emergency calling option available.

**Outside kiosk mode**, the [Android client](https://github.com/DrKLO/Telegram/blob/master/TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java) opens its full interface, including all chats. Verify the contact before confirming. Telegram may match the last seven digits or prompt to add a contact. Support depends on the client version. Ryadom checks for VPN connectivity but cannot enforce another app’s routing. [Telegram calls](https://core.telegram.org/method/phone.requestCall) require a user account. The bot only handles notes.

Kiosk mode supports simulated calls and the message relay.

## Kiosk mode

Use a disposable emulator without accounts or personal data. Installing the APK alone leaves the Android home screen accessible. After installing, grant Device Owner on the test emulator only.

```sh
adb -s emulator-5582 shell dpm set-device-owner io.wotori.family/.FamilyAdmin
```

Unlock parent settings, tap **Set up kiosk mode** and confirm. Only Ryadom is allowed. Calls remain simulated because the system dialer is unavailable in kiosk mode. To restore the normal launcher, unlock settings and tap **Exit kiosk mode**. Device Owner stays active. Discard the emulator to fully undo provisioning. Never try this on your everyday phone.

## Voice and video notes

Grant microphone and camera permissions when prompted, then tap the recording button again. Tap **Stop** or wait 20 seconds. In the demo, review and tap **Save on phone**. Closing the preview discards the draft. **Messages** shows only the selected parent’s recordings. Saved notes stay in private app storage until deleted.

For delivery, set up the [family relay](relay/README.md) and a system VPN. Prefer an always-on VPN with connections blocked if it drops. Under **For parents → Telegram messages · VPN**, enter the relay HTTPS address without a path and the 64-character lowercase hexadecimal device key. With the address unchanged, leaving the key empty keeps the existing key. Clear both fields to disconnect. Android Keystore protects the key. The bot token stays on the server.

Reopen **Telegram messages · VPN** and tap **Check bot and chats**. This checks the saved key, bot and private chats without sending messages. Verify recipients with harmless test recordings.

The app binds relay HTTPS requests to the active VPN. It checks for incoming notes roughly every 30 seconds while open. There is no background delivery. Reopen **Messages** after a notification. If the connection drops, a local copy remains. Check the chat for duplicates before resending from the preview.

## Camera and Gallery

**Camera** starts with the rear lens when available. Switch lenses with the circular arrows. Tap **Photo** for a JPEG or **Video** to record an MP4 with sound. Allow camera access and, for video, microphone access. After granting microphone access, tap **Video** again. Tap **Stop** to save, or wait for the two-minute limit.

**Gallery** shows the newest captures first. Tap a thumbnail to open it. Swipe or use the arrows, pause or replay a video, and confirm before deleting. Children can delete captures. Deletion is permanent.

Photos and movies stay in the app’s private storage, separate from messages. They are never forwarded to Telegram. No access to the system media library is requested. Uninstalling or clearing app data removes the album. Camera and Gallery work in kiosk mode. These screenshots show the emulator’s virtual camera.

<img src="docs/camera.png" alt="Camera" width="210"> <img src="docs/gallery.png" alt="Gallery" width="210">

## Testing 0.4

Language switching was tested on a 480 × 854 Android 16 emulator (API 36). Use this checklist for other devices.

1. Change the language and restart. Record and save a video for Mom and a voice note for Dad. Check that each message list shows the right notes.
2. On a clean test emulator enable kiosk mode. Try Back, Home and Recents. Check `adb -s emulator-5582 shell dumpsys activity activities` for `mLockTaskModeState=LOCKED`.
3. Reboot and check that Ryadom opens. Test recording. Try an incorrect PIN, then the correct PIN. Exit the kiosk and verify `NONE` and the normal launcher.
4. Configure a test relay without VPN. Expect **VPN required** and a local copy after sending. Run `python3 -B -m unittest -v` from `relay` to test against a simulated Telegram service.
5. Run `./gradlew :app:assembleDebug :app:lintDebug` for a build and static checks.

Real-device testing with the target firmware, VoLTE, VPN and a live bot is still required. System dialogs, recovery mode and hardware resets can affect kiosk restrictions. A PIN cannot prevent physical tampering.
