# Klebenskrise – Wenn Worte nicht mehr reichen.

Android sticker editor: ML Kit subject segmentation, on-device Gemini Nano captions, local collections (Beweismaterial) and WhatsApp sticker packs. No account or image upload.

## Build and installation

See [BUILD-APK.md](BUILD-APK.md) for the permanent signing-key setup and GitHub Actions. Local development uses JDK 17, Android SDK 35, Gradle 8.9 and AGP 8.7.3. No Gradle wrapper is bundled.

## Compatibility

- Android application ID and WhatsApp provider authority remain unchanged (`de.stickerstudio.app`, `de.stickerstudio.app.stickers`).
- Native library storage and the existing `stickerwerk-backup-v1` backup schema remain unchanged; old backups can still be imported.
- Before moving from a debug-signed APK to the first permanent release, export all collections to a JSON file outside the app. The different certificate requires uninstalling the old version; then install the release and import the backup.
- Future releases with the same certificate and increasing versionCode can be installed as updates without uninstalling.
- WhatsApp requires 3–30 static stickers per pack. Deleting a collection locally does not remove a previously imported WhatsApp pack.
- Gemini Nano requires a compatible device and model provisioning; no cloud fallback. Curated captions remain available.

## Test status

Prior version 0.2.4 compiled successfully. The new release-signing pipeline and rebrand require CI and on-device verification. Test image selection, segmentation, caption quality, collection backup/restore, WhatsApp import and an in-place update.

## References

- https://developers.google.com/ml-kit/genai/prompt/android/get-started
- https://developers.google.com/ml-kit/vision/subject-segmentation/android
- https://github.com/WhatsApp/stickers/blob/main/Android/README.md
- https://developer.android.com/tools/apksigner
