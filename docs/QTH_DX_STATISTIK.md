# Locator-Rechner und DX-Statistik (26.12.2026)

- [x] Reiter Antenne: aufklappbarer QTH-/Entfernungsrechner. 4- oder 6-stelliger Maidenhead-Grid, Rastermittelpunkte, eigener gespeicherter Locator optional übernehmen, Ziel-Grid manuell. Koordinaten in Dezimalgrad mit Komma/Punkt und negativen Süd/West-Werten → 6-stelliger Locator. Keine GPS-Abfrage, Standortübernahme oder Internetverbindung.
- [x] Großkreisentfernung auf Kugel mit Radius 6371 km, initiale geografische Peilung (wahres Nord), 8 Himmelsrichtungen. Keine Richtung bei identischem Standort/Antipoden oder geografischem Pol. Rastermitten sind nur Näherungen und nicht tatsächliche HF-Ausbreitungswege. Keine magnetische Missweisung oder Signalberechnung.
- [x] Logbuch → aufklappbare DX-Statistik aus dem gesamten eigenen Logbuch: SWL/CB/AFU, unterschiedliche Sender/Gegenstationen und normalisierte Länderangaben, grobe LF/MF/HF/VHF/UHF-Bereiche, maximale berechenbare Entfernung samt Datum/Sender/Locatoren. Nur gültige gespeicherte Maidenhead-Standortpaare, sonst keine Entfernungs-Schätzung. Länderangaben nicht automatisch als DXCC-Gebiete interpretieren.
- [x] Drei JVM-Prüffälle: Locator-Mittelpunkt/Rundlauf/ungültige Koordinaten, Großkreis/Peilung/Nullstrecke/Antipoden/Datumsgrenze, Statistik nur aus eigenen Einträgen mit gültigen Standortpaaren.
- [ ] Automatische CI und APK prüfen. Gerätetest: Eingaben, QTH aus gespeicherten Einstellungen, kleine Displays, mehrere Logbuch-Testeinträge mit und ohne Gegen-QTH, Offline-Modus.
- [ ] Weltkarte auf lizenzgeklärten Geodaten, keine erfundenen Sendermasten-/Landkoordinaten, als getrenntes Paket.

Referenz für Gridgröße und Präzision: [ARRL About Grid Squares](https://www.arrl.org/about-grid-squares); Großkreisprinzip [ARRL Where Am I?](https://www.arrl.org/where-am-i).
