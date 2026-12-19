# Automatischer APK-Build

1. Entpackten Projektinhalt einschließlich `.github/` in ein privates GitHub-Repository mit Branch `main` hochladen.
2. In GitHub unter Actions → Build Stickerwerk APK → Run workflow starten (bei Push auf main auch automatisch).
3. Nach erfolgreichem Build unter Artifacts → Stickerwerk-APK herunterladen, entpacken und Stickerwerk.apk auf Android öffnen.

Der Workflow kompiliert eine debug-signierte Test-APK mit JDK 17, Gradle 8.9 und Android SDK 35. Ein erstmaliger Build ist noch nicht verifiziert. Die Debug-Signatur wird auf frischen Runnern neu erzeugt; für installierbare Updates ohne Deinstallation ist ein dauerhaftes Signing-Key-Setup erforderlich.
