# UKW-DX-Logbuch und TEF6686

Andre hat die PE5PVB-Firmware und die Nutzung des TEF Logger am 26.12.2026 bestätigt. Er wünscht ein eigenes UKW-DX-Log mit späterer Fernsteuerung, Senderlogos und Distanz. 

## Lokales Grundpaket
- [x] Eigene Art UKW-DX mit direktem Anlegen und Filter im Logbuch. MHz 87,5–108, PI vier Hexzeichen (optional), PS acht Zeichen, Pegel dBµV optional, UTC, Sendername, Land, Sendemast, Empfangsrapport, Notizen.
- [x] Gespeicherter eigener QTH und bei GPS-Standort gespeicherte Koordinaten werden beim Anlegen lokal übernommen. Keine neue Hintergrund-Ortung. Koordinaten und Locator manuell änderbar.
- [x] Entfernung aus tatsächlichen Koordinaten oder Locator-Rastermitten berechnen; unbekannter Standort bleibt unbekannt. PI identifiziert nicht eindeutig den Sendemast.
- [x] SQLite Migration 1→2 ausschließlich zusätzliche Spalten, bestehende Daten bleiben erhalten. CSV alt und neu einlesbar, neue UKW-Felder exportierbar. QSL-Empfangsbericht und Statistik.
- [x] JVM-Prüffälle für Frequenz, PI, km, CSV-Rückimport und ungültige Werte ergänzt; noch nicht ausgeführt.
- [ ] Automatischer CI-Build; am Gerät Upgrade mit bestehender Datenbank, GPS/Locator, Entfernung, CSV und QSL prüfen.

## Nächste Pakete
- [x] TEF Live-Daten aus lokalem WLAN/UDP Port 9100, explizite Verbindung, feste private Quell-IP, frische Frequenz/RDS/Pegel nur als Entwurf, manuell speichern. Keine automatische Empfangsbestätigung, keine Steuerung. Parser auf Basis der veröffentlichten Firmware [src/logbook.cpp](https://github.com/PE5PVB/TEF6686_ESP32/blob/b44eed0e369837d62d19c0f086c7a491c2f35cba/src/logbook.cpp): kommasepariert, Chip/Version, Frequenz MHz an Index 4, PI 5, Pegel mit Einheit 6, PS 14; 16–24 Felder, maximal 4096 Byte, keine Interpretation unbekannter Einheiten. 10 Sekunden Frische, Socket nur bei geöffnetem Editor und aktiver Verbindung, keine Sendeoperation. Gerätetest mit Andres Firmware ausstehend; andere Formate nicht geraten.
- [ ] Sender-/Logo-Abgleich: tatsächlichen Standort aus zulässiger Quelle bestätigen, verschiedene Sender mit gleicher Frequenz/PI berücksichtigen. Keine Weitergabe von GPS/Logdaten ohne ausdrückliche Auswahl. FMLIST-Daten nicht ungeprüft übernehmen. Radio Browser ist Internet-Radio-Metadatenquelle, kein Sendemastregister. Externe Logos erst nach Prüfung der Nutzungsrechte und jeweiligen Quelle.
- [ ] Später Fernsteuerung des eigenen TEF: Frequenzwechsel und ggf. weitere Empfangsregler, abgestimmt auf Firmware-Version.
- Quellen: [PE5PVB-Firmware (GPL-3.0)](https://github.com/PE5PVB/TEF6686_ESP32), [TEF Logger Dokumentation](https://highpoint.fmdx.org/manuals/TEF-Logger-App-Documentation.html), [FMLIST Glossar](https://www.ukwtv.de/cms/fmlist/fmlist-glossar.html), [Radio Browser API](https://api.radio-browser.info/). Eigenständige Android-Implementierung, kein fremder App-Code oder Logo-Datenbestand übernommen.
