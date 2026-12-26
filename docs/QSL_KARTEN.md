# Digitale QSL-Karten – 26.12.2026

## Umgesetzt
- [x] Aus einem gespeicherten SWL-, CB- oder AFU-Logbucheintrag direkt „QSL-Karte“ öffnen; auch unter Mehr → QSL-Karten → Logbuch öffnen.
- [x] SWL-Empfangsbericht ausdrücklich von QSO-Bestätigung getrennt. Die eigenen Angaben, der Sender/Gegenkontakt, QTH, UTC-Datum/Zeit, Frequenz, Betriebsart und eigener Rapport werden aus dem bestätigten Logbucheintrag übernommen. Keine erfundenen Daten, keine Behauptung, dass die Gegenstation den Bericht bestätigt hat. Fehlendes Rufzeichen bleibt erkennbar.
- [x] Zwei eigene Designs (Rocky Blau und Retro Amber), persönlicher Gruß bis 180 Zeichen. Gemeinsame native Canvas-Zeichnung für Vorschau (900×540) und Export (1800×1080), keine fremden Bilddateien/Logos, keine externen Dienste.
- [x] Export als PNG über Storage Access Framework an einen vom Nutzer gewählten Ort. „Teilen“ öffnet ausschließlich das Android-Teilen-Menü mit einer einzelnen freigegebenen PNG aus dem eng begrenzten App-Cache; kein automatisch bestimmter Empfänger, keine automatische Übertragung. FileProvider nicht exportiert, temporäre Leseberechtigung, nur qsl_share/; abgelaufene eigene temporäre QSL-Dateien werden bei neuer Freigabe aufgeräumt. Die Logbuch-Datenbank wird nicht freigegeben.
- [x] Drei JVM-Prüffälle für SWL/QSO-Unterscheidung, UTC, Frequenzgenauigkeit, beide Rapporte und fehlende optionale Felder.
- [ ] Automatische CI und APK verifizieren; Gerätetest: Karte öffnen, beide Vorlagen, langes Rufzeichen/Sendername, Gruß, Bilddatei öffnen und Teilen-Menü aufrufen (keine Test-Nachricht senden). Bildschirmrotation und kleine Displays prüfen.
- [ ] Eingehende QSL-Karten lokal importieren und einem Logbucheintrag zuordnen, historisches Kartenarchiv, weitere eigene Vorlagen. Später DX-Statistik und Weltkarte. Kein automatischer Versand.

Die QSL-Karte ist die Darstellung eines vom Benutzer gespeicherten Eintrags, kein Beweis einer Gegenbestätigung oder Sendeberechtigung.
