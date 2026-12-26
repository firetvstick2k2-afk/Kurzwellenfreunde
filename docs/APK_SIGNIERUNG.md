# Updatefähige Android-APK – 26.12.2026

Andre berichtet, dass er die bisherigen Test-APKs jeweils deinstallieren muss. Bisher baute die CI mit `assembleDebug` und dem auf dem jeweiligen Runner erzeugten Debug-Schlüssel, ohne festen Release-Schlüssel; Paket-ID war unverändert, VersionCode = 1. Wechselnde Signatur ist die naheliegende Ursache. Kein erneutes Flashen oder Löschen von Benutzerdaten durch die App.

## Umsetzung
- [x] Paket-ID de.kurzwellenfreunde.app unverändert, Buildnummer aus GITHUB_RUN_NUMBER als VersionCode, VersionName 0.1.<Buildnummer>. Dynamische Versionsanzeige unter Mehr.
- [x] Release-APK mit festem, nur als GitHub Actions Secret bereitgestelltem privaten Schlüssel signieren. Die folgenden vier Secrets werden vom Eigentümer selbst im Repo eingerichtet, keine Werte in Code, Log oder Dokumentation: ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD.
- [x] Pull-Requests ohne Secrets testen und Debug-APK **nicht veröffentlichen**. Push-Release ohne vollständige Secrets schlägt geschlossen fehl statt eine wechselnd signierte APK zu verbreiten. Temporäre Keystore-Datei unter Runner-Temp mit eingeschränkten Rechten, nach Build löschen.
- [x] apksigner-Verifikation, genau ein Signer, Paket-ID und Buildnummer prüfen; öffentliches Zertifikat-Fingerprint als Kurzwellenfreunde-signing.sha256 und APK-Dateiprüfsumme als Kurzwellenfreunde.apk.sha256 veröffentlichen. Folgebuilds vergleichen mit dem jüngsten früheren veröffentlichten Signatur-Fingerprint und verweigern eine abweichend signierte APK.
- [x] Einmaliger CSV-Import/Export zur Sicherung von Logbucheinträgen vor Wechsel. Tropo bei Ersteinrichtung vorausgewählt mit ausdrücklicher Erläuterung zur groben QTH-Übermittlung, Benutzer kann abwählen.
- [ ] Eigentümer hinterlegt Secrets, erste automatisch ausgelöste signierte Release-CI prüfen.
- [ ] Vor Wechsel vorhandenes Logbuch über CSV exportieren; alte Debug-APK ggf. einmal deinstallieren und fest signierte APK installieren, dann CSV importieren. Android kann OS-Backups teilweise wiederherstellen, darauf nicht verlassen.
- [ ] Zwei aufeinanderfolgende signierte Builds mit identischem Zertifikat und wachsender VersionCode verifizieren; echtes Update am Gerät ohne Deinstallation und ohne Verlust von Einstellungen/Rufzeichen/Logbuch testen. APK-Signierschlüssel dauerhaft sicher aufbewahren. Nicht rotieren ohne ausdrückliche Migrationsplanung.

Kein Main-Änderung, keine manuell ausgelöste Action oder durchgeführter Gerätetest. Keine automatische Übermittlung von Logbuchdaten.
