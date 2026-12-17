# KnowThatNoti

"Oh, I know that noti." Android app that plays your own sound for notifications from chosen
apps, based on what the notification says: a specific chat room, a calendar reminder, a
delivery update or any other alert that should sound different. Handy for chat apps that
don't let you set a different sound per chat room.

## How it works

1. `SoundListenerService` is a `NotificationListenerService`. Once you grant notification access,
   Android keeps it running in the background and hands it every new notification.
2. For apps you watch or have rules for, it reads the title (usually the chat room or sender;
   group chats use the conversation title) and the text (for chat-style notifications, the newest
   `Sender: message`).
3. Rules are checked top to bottom. The first enabled rule whose app matches and whose pattern
   matches (contains / exact / regex, on title, text or either) plays its sound.
4. Sounds play on the notification stream and stay quiet when the phone is on silent, vibrate or
   Do Not Disturb. Re-posts of the same content (read receipts, updates) don't replay the sound.

## Using it

1. Open KnowThatNoti and tap **Grant access**, then turn KnowThatNoti on in the notification access list.
2. Allow it to ignore battery optimization so the phone doesn't kill it.
3. **Watch an app** (for example LINE), then get a message in it. It appears under
   **Recent notifications**. Tap it to make a rule for that chat, then pick a sound from the
   phone's sounds or any audio file.
4. To hear only your sound, tap **Mute its sound** next to the app and set its notifications
   (or just that chat's channel) to silent. Silent notifications still reach KnowThatNoti.

## Build

Requires JDK 17+ and the Android SDK (platform 35).

```
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # rule matching tests
```

Or open the folder in Android Studio.

## Notes

- minSdk 26 (Android 8.0), targetSdk 35. Kotlin + Jetpack Compose, no other libraries.
- Rules are stored locally in SharedPreferences. Recent notifications are kept in memory only.
- Some phone makers (Xiaomi, Oppo, Vivo, Huawei, Samsung) also need "Autostart" or
  "Unrestricted" battery mode turned on in their own settings.
