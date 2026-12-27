# WhatsApp Archive BH

Android starter project for collecting WhatsApp chat exports into a local, app-managed archive.

## Current implementation
- Receives shared files from Android (text exports, ZIP files, and shared media).
- Imports a file manually through Android's document picker.
- Copies received files into the app's private external-files directory.
- Lists archived files in the app.

## Important limitation
This version does **not** automatically enumerate or export all WhatsApp conversations. A regular Android app cannot directly read WhatsApp's private message database. Chat exports must be initiated through WhatsApp's own Export Chat feature. A later accessibility-assisted workflow needs explicit user enablement and on-device testing.

## Archive location
`Android/data/com.bh.whatsapparchive/files/WhatsAppArchiveBH/Chats`

## Build
Open in Android Studio or run the GitHub Actions workflow to build a debug APK.
