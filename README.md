# WhatsApp Archive BH

Android application for importing WhatsApp chat exports and keeping an offline archive on the device.

## Implemented in version 1.1
- Receives shared files through Android share intents, including multiple files.
- Imports one or multiple files through Android's document picker.
- Stores imported files in the app's private external-files directory.
- Extracts ZIP exports into a contained folder and blocks ZIP path traversal.
- Lists archived files and displays exported plain-text chat logs inside the app.
- Uses Java and Kotlin JVM target 17 consistently.

## Important WhatsApp limitation
A regular Android application cannot directly enumerate or read WhatsApp's private chat database. WhatsApp must create each export using its own **Export Chat** feature. This application currently imports and displays exports; it does not yet automate the sequential export of every chat. Any future accessibility-assisted workflow must be explicitly enabled by the device owner, remain visible, and be tested against the installed WhatsApp version.

WhatsApp itself may limit how much chat history can be included in an export. An export should not be treated as a guaranteed complete backup unless its contents have been checked.

## Archive location
`Android/data/com.bh.whatsapparchive/files/WhatsAppArchiveBH/Chats`

## Build
The GitHub Actions workflow builds a debug APK with `gradle assembleDebug` and uploads it as an artifact when the build succeeds.
