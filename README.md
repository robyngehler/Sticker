# Stickerwerk – Android MVP (0.2 AI)

Native Android shell with shared mobile HTML editor, ML Kit subject segmentation and WhatsApp sticker pack provider. No account or image upload. The model may require a one-time download via Play Services.

## Run
1. Open this folder as a Gradle project in Android Studio (JDK 17, Android SDK 35, Gradle 8.9 compatible with AGP 8.7.3). No Gradle wrapper is bundled; use Android Studio's configured Gradle distribution or a local Gradle 8.9 installation (`gradle wrapper --gradle-version 8.9`).
2. Sync dependencies, select an Android device (API 26+, updated WebView and Google Play Services), then Run or Build APK.
3. Select a photo, tap Freistellen, edit and save at least 3 stickers into a collection. In Sammlungen, tap Zu WhatsApp hinzufügen and confirm in WhatsApp.

Browser preview: open app/src/main/assets/index.html in an up-to-date Chromium-based browser. It uses a simpler edge-color cutout instead of ML segmentation, and saves WebP images or collection JSON. No native WhatsApp import in browser mode. Collection JSON is a backup/export, not a WhatsApp-importable format; backup restore is not implemented.

## Status / limitations
- Native code is a development prototype; no Android SDK/Gradle environment was available to compile it or test the integration on a phone.
- Browser mode: local persistence via IndexedDB, localStorage fallback; storage depends on browser/file origin. Saved stickers are flattened; re-editing source layers, collection transfer, camera/share-sheet input, and native pack removal/synchronization are not implemented. Deleting a collection in the editor does not remove previously published WhatsApp packs. Old native export assets remain until app data is cleared. Static packs only; 3–30 stickers, max 10 exported packs in this MVP.
- WebP compression attempts progressively lower quality under 100 KiB. Complex images may fail to compress. Browser support is required.
- Curated captions remain as fallback. Gemini Nano via ML Kit Prompt API 1.0.0 adds multimodal captions on supported AICore devices. No cloud fallback. The first explicit AI action may download model assets; model availability, German output quality, latency and quota behavior must be tested on-device. Unsupported devices retain curated suggestions. Only AI captions are implemented; automated design and semantic collections are future work. Manual correction after segmentation. ML Kit API is beta, may require model provisioning. Validate mask quality on the actual device.
- Security: read-only WhatsApp provider; local bundled WebView with external navigation blocked; no user photos transmitted by app. INTERNET permission for model provisioning.
- Before release: compile, device test for chooser/ML Kit/WhatsApp + Business, verify pack updates and deletion, accessibility, backup/restore and storage lifecycle.

## References
- https://developers.google.com/ml-kit/genai/prompt/android/get-started
- https://developers.google.com/ml-kit/genai/#device-support
- https://github.com/WhatsApp/stickers/blob/main/Android/README.md
- https://developers.google.com/ml-kit/vision/subject-segmentation/android
