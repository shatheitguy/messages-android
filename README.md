<div align="center">

<img src="docs/icon.svg" width="112" height="112" alt="Messages icon">

# Messages for Android

**Messages. Now on Android.**<br>
Texts and picture messages in the calm, familiar layout of the iPhone Messages app: pinned conversations, swipe actions, search at your thumb, and a reply box right in the notification. Set it as your default texting app and every SMS and MMS comes here.

[![Latest release](https://img.shields.io/github/v/release/shatheitguy/messages-android?style=for-the-badge&label=Download&color=ff5e7e)](https://github.com/shatheitguy/messages-android/releases/latest)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-34A853?style=for-the-badge&logo=android&logoColor=white)](#-install)

![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-UI-4285F4?logo=jetpackcompose&logoColor=white)
![Default SMS app](https://img.shields.io/badge/default-texting%20app-34c759)
![No ads](https://img.shields.io/badge/ads-none-lightgrey)

[Features](#-features) · [Install](#-install) · [Build](#%EF%B8%8F-build-from-source) · [Author](#-author)

</div>

---

## ✨ Features

### 💬 Texts and picture messages
- SMS and MMS: photos, videos, files and group conversations
- Dual SIM: pick the line for each conversation, or use the phone's default
- Character count when a text is about to split into several SMS
- Delivery reports, and a Retry button if a message doesn't go
- Drafts are kept per conversation

### 📥 Conversations
- Pin your favourite people to the top as big round avatars
- Swipe to mark read or unread, hide alerts, or delete
- Long-press for Pin, Mark as Read, Hide Alerts and Delete
- Search conversations and messages from the glass search bar at the bottom
- Select several conversations to read or delete them together

### 🔔 Notifications
- Each conversation gets its own notification with a reply box and Mark as Read
- Hide Alerts for one conversation, and hide previews when your phone is locked

### 🛡️ Filter, block and lock
- Filter Unknown Senders keeps people you don't know in their own list
- Blocked Contacts use Android's own block list, shared with the Phone app
- App Lock with your fingerprint, face or PIN
- Updates from GitHub, light or dark, in your phone's accent colour

## 🤝 Part of the family

Messages sits next to [Phone](https://github.com/shatheitguy/phone-android), [Photos](https://github.com/shatheitguy/photos-android) and [Files](https://github.com/shatheitguy/files-android): the same look, the same glass buttons, the same App Lock and in-app updates. Message buttons in Phone open your conversations here.

## 🔒 Privacy

No accounts, no ads, no analytics. Your messages and contacts never leave your phone. Messages only uses the internet to download picture messages from your carrier and to check GitHub for new versions.

> Android only lets Google Messages and Samsung Messages use RCS chat (typing indicators, read receipts, high-quality media over Wi-Fi). Other apps can't, so Messages sends regular SMS and MMS. Your carrier's normal texting rates apply.

## 📥 Install

1. **Download**: Get `Messages.apk` from the [latest release](https://github.com/shatheitguy/messages-android/releases/latest).
2. **Install**: Open the file on your phone. If Android asks, allow installing from this source.
3. **Make it your default**: Open Messages and tap **Set as Default Messages App**.

> Requires **Android 10 or newer**. To switch back, choose another app under Settings › Apps › Default apps › SMS app.

## 🛠️ Build from source

You need JDK 17 and the Android SDK (platform 35).

```bash
git clone https://github.com/shatheitguy/messages-android.git
cd messages-android
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew assembleRelease
./gradlew testReleaseUnitTest
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

## 👤 Author

<table>
  <tr>
    <td><img src="https://github.com/shatheitguy.png" width="72" height="72" alt="Sharqan Ahamed"></td>
    <td>
      <b>Sharqan Ahamed</b><br>
      Designer and developer of Phone, Messages, Files and Photos for Android<br>
      <a href="https://github.com/shatheitguy">github.com/shatheitguy</a>
    </td>
  </tr>
</table>

If you enjoy the app, ⭐ the repo. It really helps!

---

<sub>Messages for Android is an independent project and isn't affiliated with Apple or Google. The app icon is an original design.</sub>
