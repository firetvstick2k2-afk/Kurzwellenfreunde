# 2026-12-26 – UKW / VHF / UHF DX-Bandmonitor

## Ausgangspunkt
- [x] #97 LIVE-Ansicht im S22-Gerätetest bestätigt.
- [x] Andre möchte insbesondere UKW-DX mit TEF6686. Altes UKW-Mirroring von 2 m war bewusst ein provisorischer Ersatz; SQ3SWG-Abrufe lieferten bei unserer externen Stichprobe HTTP 403 (keine Aussage über alle Netze).
- [x] Drei öffentliche, schlüssellose JSON-Abrufe separat überprüft: WSPR.live 200 (sechs Stunden, beide Pfadenden Europa, 100–2500 km, 327 plausible 144-MHz-Spots/31 Empfänger/15 Sender, längster 761 km; 432 MHz keine passenden Spots); KC2G Stations-JSON 200, 21 Zeilen mit station/time/cs/foes, fehlende foEs-Felder korrekt null; Open-Meteo 200 an allgemeinem Test-Rasterpunkt 52°/8°, 24 Stunden Druckprofile und Oberflächenwerte. Keine persönliche GPS-Koordinate für die Stichprobe verwendet.

## Implementierung
- [x] VHF-DX-Seiten unabhängig von HF/MapForHam-Ausfall; alte SQ3SWG-Aufrufe und UKW-Kopie entfernt. HF-, LF-/MF-WSPR-Logik bleibt unverändert. Kein Eingriff in HFcast oder LIVE.
- [x] WSPR.live echter 6-h-Aggregatabruf, keine Rufzeichen oder Positionslisten gespeichert. Beide Bandstatistiken separat; null/Fehler nicht mit erfolgreichen Nullmeldungen verwechseln. 100–2500 km, beide Enden Europa; Rohdaten können fehlerhaft sein, kein lokaler Empfangsnachweis. WSPR-Aktivität nicht als meteorologische Ausbreitung ausgeben.
- [x] KC2G/GIRO/INGV foEs: UTC-Zeit max 60 min, CS 50–100, plausible Werte, Stationen im Umkreis bis 1600 km um grobes lokales QTH-Raster, sonst Europa. foEs × 5,38 als grobe 2000-km-Referenz (Quellen: SQ3SWG Es-MUF-Erklärung, KC2G Daten). UKW-Schwellen 87,5 und 108 MHz, 2 m 144 MHz; keine Hochrechnung auf 70 cm. Fehlendes foEs bleibt unbekannt, niedrige lokale Werte schließen andere Es-Wolken nicht aus.
- [x] Optionaler regionaler Tropo-Hinweis: Opt-in am Bandmonitor; GPS-/Maidenhead-Koordinaten werden vor dem Abruf auf ganze Grad gerundet; kein neuer GPS-Request, keine genaue Position nach Open-Meteo, kein Hintergrunddienst. Bei PLZ ohne Koordinaten QTH nötig. Wetterdaten CC BY 4.0; Link am Anzeigeort. Bodentemperatur/Feuchte/Druck, 1000/975/950/925/900/850 hPa Temperatur/Feuchte/geopotentielle Höhe, UTC 0–12h. Nach ITU-R P.453 N=77,6 Pd/T+72 e/T+375000 e/T²; Wasserdampf aus Magnus-Sättigung, tatsächlicher Dampfdruck und trockener Partialdruck. Nur valide Profile 0–1500 m über Modellboden; 30–600 m vertikale Differenz, stärkster berechenbarer dN/dh. ANFR-Klassifikation: <−157 N/km Ducting-Potenzial, <−79 Überrefraktion, sonst normal. Das Wettermodell ist **eine regionale meteorologische Indikation**, kein frequenz- oder pfadspezifischer Feldstärke-/Reichweitenrechner; dünne Ducts können unaufgelöst bleiben.
- [x] Jetzt und stärkster Wert nächste 12 h klar getrennt, kein Kopieren von Tag/Nacht. Blau normal, gelb erhöhte Chance, grün starkes Potenzial, grau unbekannt. Nur positive Es-Bandindikationen beeinflussen Gesamtpotenzial; niedrige Es-MUF ersetzt keine fehlende Tropo-Prognose.
- [x] Cache je Datenquelle mit Abrufzeit; 5-min-Sperre für WSPR/Es, 60 min Wetter; brauchbare Ersatzdaten bis 1 h bzw. 6 h. Offline keine Netzwerkabrufe, abgeschaltete Wetteroption löscht Wettercache. Wechsel des gerundeten QTH verhindert Wiederverwendung des falschen Wetterprofils. Netzwerkzeiten und Antwortgröße begrenzt, unabhängige Fehler pro Quelle, keine erfundenen Werte.
- [x] Vier JVM-Tests ergänzt (Frequenzgrenzen, Refraktivität, Höhenprofil, grobe Region) im bestehenden Android-CI-Testpfad.
- [ ] CI-Ergebnis und echtes S22-/TEF6686-Gerätetest; Aktivieren über DX-Seite, aktuelle Werte und Quellen, Fehler-/Offline-Verhalten, Standortwechsel, LK/UKW-Empfang selbst vergleichen. Später: Richtungsprofile, örtliche statt Europa-Spots und FM-DX-Empfangsmeldungen, falls eine ausdrücklich freigegebene öffentliche Schnittstelle verfügbar ist.

## Quellen
- https://wspr.live/ (nichtkommerziell, öffentlich kostenlos; Band 144/432; Rohdaten)
- https://prop.kc2g.com/acknowledgments/ (GIRO/INGV); https://prop.kc2g.com/api/stations.json?maxage=3600
- https://skeds.sq3swg.com/api.html (Referenzfaktor Es 5,38)
- https://open-meteo.com/en/docs ; https://open-meteo.com/en/terms ; https://open-meteo.com/en/license
- https://data.anfr.fr/propex_documentation_en ; https://www.itu.int/rec/R-REC-P.453/en
