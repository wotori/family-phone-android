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

The selected avatar determines calls and private messages. In family group mode both parents receive notes, regardless of the avatar.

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

Grant microphone and camera permissions when prompted, then tap the recording button again. Tap **Stop** or wait 20 seconds. In the demo, review and tap **Save on phone**. Closing the preview discards the draft. Saved notes stay in private app storage until deleted.

Open **Family chat** and tap a card to play a voice or video note. The latest arrivals appear first. Mom has peach cards, Dad has blue cards and the child has green cards. The Mom and Dad tabs filter the list on the child’s device. The recipient on the home screen stays the same. In group mode, recordings for both parents appear only under All. Personal Telegram opens its own chat history in Telegram.

<img src="docs/chat-en.png" alt="Family chat with sample recordings" width="255">

### Shared family chat

Open the lock, enter the parent PIN and choose **Telegram and messages → My Telegram bot**. This mode connects the phone to [Telegram Bot API](https://core.telegram.org/bots/api) through the system VPN. It works in kiosk mode without a separate server.

<img src="docs/family-chat.png" alt="Family chat" width="210"> <img src="docs/family-send.png" alt="Send to both parents" width="210">

1. Create a dedicated bot with [/newbot in BotFather](https://t.me/BotFather). Keep the token private. Do not use a bot with a webhook or another polling client.
2. Create a new private group for Mom, Dad and the bot. Give the bot [admin status](https://core.telegram.org/bots/faq#what-messages-will-my-bot-get) with minimal permissions. Avoid public usernames, linked channels and extra members.
3. Enable VPN. Enter the token on the phone and keep **Shared family group** checked. Tap **Find IDs with my bot**. Each parent sends the displayed command from their own account in that group. Tap **Read IDs**, verify the two positive user IDs and the negative group ID, then activate. You may enter verified IDs manually.
4. Reopen bot settings and tap **Check bot and chats**. Test both directions with harmless recordings. Before uploading a note the app checks the group, both parents and the member count. Membership can still change after this check.

Both parents see messages sent to the group in Telegram. Ryadom displays only voice and video notes from these two accounts. Text stays in Telegram. The app checks for replies in the foreground, roughly every 30 seconds. Reopen the chat to refresh. Check delivery before resending.

### Other modes

- **Separate bot chats**. Uncheck the group option. Both parents start private chats with the bot and send their respective setup commands there. Neither parent sees the other chat.
- **Personal Telegram**. Set both contact numbers. Outside kiosk mode, confirm opening the selected chat in the installed Telegram app. Record and read messages there. This exposes the full client. There is no embedded account login. Make sure the VPN covers Telegram.
- **Family relay**. Supply your own [HTTPS endpoint and device key](relay/README.md). This server can read media. Do not use it with the same bot as the phone.
- **Only on this phone**. No message network traffic. This is the initial mode, including on upgrade from 0.4. Earlier recordings are available here. Reactivate an existing relay explicitly.

Changing modes stops polling without forwarding previous notes. It cannot retract data already sent. Changing bot credentials or recipients starts a separate history. Forgetting settings does not erase media. Telegram bot chats have no end-to-end encryption. The phone protects its saved token using Android Keystore. Use test credentials with this debug build.

Run `sh tests/check-messages.sh emulator-5582` with the ID of a disposable emulator for offline checks. After updating the APK, relaunch Ryadom and check kiosk restrictions again.

## Camera and Gallery

**Camera** starts with the rear lens when available. Switch lenses with the circular arrows. Tap **Photo** for a JPEG or **Video** to record an MP4 with sound. Allow camera access and, for video, microphone access. After granting microphone access, tap **Video** again. Tap **Stop** to save, or wait for the two-minute limit.

**Gallery** shows the newest captures first. Tap a thumbnail to open it. Swipe or use the arrows, pause or replay a video, and confirm before deleting. Children can delete captures. Deletion is permanent.

Photos and movies stay in the app’s private storage, separate from messages. They are never forwarded to Telegram. No access to the system media library is requested. Uninstalling or clearing app data removes the album. Camera and Gallery work in kiosk mode. These screenshots show the emulator’s virtual camera.

<img src="docs/camera.png" alt="Camera" width="210"> <img src="docs/gallery.png" alt="Gallery" width="210">

## Testing 0.6

Language switching was tested on a 480 × 854 Android 16 emulator (API 36). Use this checklist for other devices.

1. Change the language and restart. Record and save a video for Mom and a voice note for Dad. Open Family chat and check All, Mom and Dad. Scroll down, play a note and close the player. Check that the list keeps its position.
2. On a clean test emulator enable kiosk mode. Try Back, Home and Recents. Check `adb -s emulator-5582 shell dumpsys activity activities` for `mLockTaskModeState=LOCKED`.
3. Reboot and check that Ryadom opens. Test recording. Try an incorrect PIN, then the correct PIN. Exit the kiosk and verify `NONE` and the normal launcher.
4. Configure a test relay without VPN. Expect **VPN required** and a local copy after sending. Run `python3 -B -m unittest -v` from `relay` to test against a simulated Telegram service.
5. Run `./gradlew :app:assembleDebug :app:lintDebug` for a build and static checks.

Real-device testing with the target firmware, VoLTE, VPN and a live bot is still required. System dialogs, recovery mode and hardware resets can affect kiosk restrictions. A PIN cannot prevent physical tampering.
