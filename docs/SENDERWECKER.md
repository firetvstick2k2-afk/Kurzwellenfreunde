# Senderwecker

- [x] Lokale, freiwillige Erinnerungen direkt an einem Sendeplaneintrag (LIVE / Sender): 5, 10, 15 oder 30 Minuten vorher, einmalig oder tägliche passende Termine für höchstens sieben UTC-Kalendertage.
- [x] UTC und Ortszeit, Wochentage, HFCC-Gültigkeit, Mitternacht, keine geratenen Startzeiten ganztägiger Einträge.
- [x] Private lokale Liste unter Mehr, Löschung per Bestätigung, erneute Planung nach Neustart/Update/Zeitwechsel. Maximal 100 Regeln.
- [x] Vor Meldung lokalen verfügbaren Sendeplan vergleichen. Bei eindeutiger Änderung deaktivieren; fehlt die Quelle, ausschließlich gespeicherten Plan melden, keine Empfangsgarantie.
- [x] Android-Benachrichtigungsfreigabe und optional exakter Alarm; ohne exakte Freigabe ungenaue Planung, keine Echtzeitgarantie. Keine Hintergrund-Ortung und kein neuer Netzwerkzugriff.
- [x] JVM-Prüffälle für Wochentage, Gültigkeit und UTC-Nachtsprung ergänzt.
- [ ] Automatische CI und Gerätetest: Alarme, Berechtigungsentzug, Neustart, Wiederholung, Änderung des Plans, Nachtwechsel und Löschung. Keine manuellen Builds oder Actions gestartet.

## Anschlusswunsch 26.12.
- [ ] UKW-DX-Log mit Frequenz, PI, PS/Sender, Zeit, QTH, tatsächlichem Senderstandort, Entfernung und optionalem Logo; manuell nutzbar.
- [ ] TEF6686 (Andre bestätigt PE5PVB-Firmware): eigene interoperable lokale Anbindung zunächst lesend, anschließend optional Steuerung eigener Geräte. TEF Logger dient als Funktionsreferenz, keine Übernahme fremder App-Implementierung.
- [ ] Stationsdaten/Logo-Quelle, Lizenz und Mehrdeutigkeit der PI-Codes prüfen; keine erfundenen Sendestandorte.
