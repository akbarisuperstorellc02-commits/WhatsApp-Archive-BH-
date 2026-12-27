# WhatsApp Archive BH

Android application for importing WhatsApp chat exports and keeping an offline archive on the device.

## Version 1.2
- Custom green-and-gold adaptive launcher icon.
- Receives shared files through Android share intents, including multiple files.
- Imports one or multiple files through Android's document picker.
- Lets the user choose a destination folder with Android's Storage Access Framework and remembers that folder across app restarts; the private app folder remains the default.
- Stores imported files in the selected folder without creating extra folders.
- Stores ZIP exports as intact ZIP files; never extracts them automatically. The user can extract them manually when desired.
- Lists archived files, shows file types and sizes, and supports removing an item from the archive.
- Displays exported plain-text chat logs and image files inside the app.
- Opens supported audio and video files with an installed media application through a private FileProvider URI.
- Uses Java and Kotlin JVM target 17 consistently.

## Important WhatsApp limitation
A regular Android application cannot directly enumerate or read WhatsApp's private chat database. WhatsApp must create each export using its own **Export Chat** feature. This application currently imports and displays exports; it does not yet automate the sequential export of every chat. Any future accessibility-assisted workflow must be explicitly enabled by the device owner, remain visible, request confirmation for each chat, and be tested against the installed WhatsApp version.

WhatsApp itself may limit how much chat history can be included in an export. An export should not be treated as a guaranteed complete backup unless its contents have been checked. Media playback depends on compatible apps installed on the device.

## Archive location
`Android/data/com.bh.whatsapparchive/files/WhatsAppArchiveBH/Chats`

## Build
The GitHub Actions workflow builds a debug APK with `gradle assembleDebug` and uploads it as an artifact when the build succeeds.
