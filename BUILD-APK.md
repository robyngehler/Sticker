# Klebenskrise: permanenter APK-Build

## Einmalige Einrichtung

1. GitHub-Repository öffnen: Settings → Secrets and variables → Actions → New repository secret.
2. Name: `KLEBENSKRISE_SIGNING_BUNDLE`. Value: vollständiger privater JSON-Bundle-Inhalt mit `keystore_base64` und `password`.
3. Den Bundle privat und sicher offline sichern. Niemals committen, in Logs ausgeben oder als Actions-Artefakt hochladen.
4. Actions → Build Klebenskrise APK → Run workflow (oder fehlgeschlagenen Lauf erneut starten).

Der Workflow baut eine unsigned Release-APK, richtet sie aus, signiert sie mit dem festen PKCS12-Schlüssel (Alias `klebenskrise`) und prüft das öffentliche Zertifikat vor dem Artefakt-Upload. Ohne Secret wird keine APK veröffentlicht. Der Workflow ist auf Push zu main oder manuellen Start beschränkt.

Öffentlicher Zertifikat-Fingerprint (SHA-256):
`b62514c9739cffd028ff7f920573da9efa809f2560eda73ab14679ccfee1f0d6`

## Installation und Updates

- Artifacts → Klebenskrise-APK → ZIP entpacken → Klebenskrise.apk installieren.
- Einmalig von der alten Debug-Signatur migrieren: Sammlungen sichern, alte App deinstallieren, Release installieren, Sammlungen wiederherstellen.
- Künftige Releases behalten Paket-ID und Zertifikat; versionCode muss steigen. Kein erneutes Deinstallieren für reguläre Updates.
- Bei Schlüsselverlust sind reguläre Updates nicht mehr möglich. Schlüssel sicher aufbewahren.
