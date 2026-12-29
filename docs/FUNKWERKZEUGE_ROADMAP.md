# Funkwerkzeuge und DX-Roadmap – 26.12.2026

Andre hat die fünf vorgeschlagenen Erweiterungen bestätigt, zusätzlich zu Logbuch und QSL-Karten. Besonders wichtig: DX-Radar für TEF6686 und Antennenlängenrechner für Empfang mit vorhandenen Drähten. Sinnvolle Pakete, jeweils Entwicklung → automatische CI → Gerätetest.

## Erstes Paket: Antennenlängenrechner
- [x] Eigener Reiter Antenne (unten; auf schmalen Displays horizontal scrollbar) mit aufklappbarer, vollständig scrollbare Karte; vollständig offline ohne neue Berechtigungen.
- [x] Frequenz-Eingabe kHz/MHz, Dezimalpunkt oder -komma, Umrechnung bei Einheitenwechsel und Beispiel-Frequenzen für Kurzwelle, CB, UKW, 2 m und 70 cm.
- [x] Freiraum-Wellenlänge λ = 299,792458 / f_MHz in Metern. Drahtlängen mit einstellbarem dimensionslosem Verkürzungsfaktor (80–100 %, Startwert 95 %): λ/4, λ/2, 5/8 λ; Dipol zweimal λ/4 mit Gesamt- und Schenkellänge.
- [x] Umkehrrechnung: vorhandene Drahtlänge als λ/4 bzw. λ/2, Frequenz aus c × Faktor × Anteil / Länge. Beispiel 10 m bei 95 %: rund 7,120 MHz (Viertelwelle) und 14,240 MHz (Halbwelle).
- [x] Eingabegrenzen und Fehlermeldungen, cm/m-Ausgabe, reine Geometrie statt irreführender Empfangs- oder Anpassungsversprechen. Der Verkürzungsfaktor für einen Draht ist nicht identisch mit der Geschwindigkeitsangabe eines Koaxkabels.
- [x] Drei JVM-Prüffälle: bekannte HF/UKW-Werte einschließlich Dipol, Umkehrung, Dezimalzeichen, Einheiten, ungültige Werte.
- [x] #100 CI (51988992432) erfolgreich: native Tests, JVM-Prüfungen und APK-Veröffentlichung; SHA-256 888a58bdfe9b87bdd949aec64e8753ca7ec46935f7545100f91163e5e94d7dab.
- [ ] Gerätetest auf kleinen Bildschirmen, beide Rechenrichtungen und Offline-Modus.

Quellen: [ITU-T K.91](https://www.itu.int/epublications/publication/itu-t-k-91-2024-01-guidance-for-assessment-evaluation-and-monitoring-of-human-exposure-to-radio-frequency-electromagnetic-fields), [ARRL Single Band Dipoles](https://www.arrl.org/single-band-dipoles), [ARRL rechnerische Beispiele mit 95 % Verkürzung](https://www.arrl.org/news/amateur-radio-quiz-calculation-calisthenics), [ARRL Electrical Safety](https://www.arrl.org/electrical-safety). Keine fremden Grafiken oder Quelldaten übernommen.

## Nächste Pakete (offen, von Andre bestätigt)
1. [~] **DX-Radar** (erste Stufe UKW/2 m/70 cm umgesetzt, HF noch offen): freiwillige Benachrichtigung, insbesondere UKW (Tropo/Sporadic-E), zusätzlich 2 m/70 cm und HF. Bestehende Modelle und Beobachtungen strikt unterscheiden; nur aktuelle positive Indizien, keine Meldung bei fehlenden Daten. Bandwahl, Schwelle, Ruhezeiten, Aktualisierungsintervall, Entprellung und nachvollziehbare Zeit/Quelle. Standort ausschließlich gespeichertes QTH, Tropo-Einwilligung und Offline-Modus beachten. Keine Hintergrund-Ortung; Android-Hintergrundarbeit ist zeitlich nicht garantiert. Zuerst zuverlässige lokale Radarauswertung, dann opt-in Hintergrundprüfung mit Systembenachrichtigung.
2. [~] **Logbuch** (lokales Grundpaket umgesetzt; Import/QSL/Statistik folgen): manuelle SWL-/CB-/AFU-Einträge (Zeit UTC, Frequenz, Modus, Rufzeichen/Sender, RST/SINPO, QTH, Bemerkung); editierbar, löschbar, lokal und exportierbar. Vorschläge aus Sender-/LIVE-Ansicht als Vorausfüllung, keine behaupteten Empfangsbestätigungen. Eigene Rufzeichen aus #99.
3. [~] **QSL-Karten** (eigene digitale Karte aus Logbuch, PNG und Teilen umgesetzt; Empfangsarchiv offen): aus einem bestätigten eigenen Logbuch-Eintrag, eigene Vorlagen, lokale Vorschau und Export, keine automatische externe Übermittlung.
4. [~] **Weltkarte** (Senderstandorte und Großkreiswege umgesetzt, eigene Logbuchwege später): gespeichertes QTH, Quellen-Senderstandort und geodätische Entfernung/Richtung; tatsächliche Logbuch-Empfangsverbindung von modellierter Strecke unterscheiden. Kartenanbieter/Lizenz und offline-taugliche Darstellung vorab klären.
5. [~] **Senderwecker** (lokale Erinnerungen umgesetzt, Geräteprüfung offen): Favorit und Sendeplan auswählen, freiwillige lokale Benachrichtigung vor Beginn, korrekt nach UTC, Wochentagen und Nachtsprung; Terminprüfung bei geändertem Sendeplan. Android-Einschränkungen bei exaktem Alarm beachten.
6. [~] **Weitere Funkwerkzeuge**: Maidenhead-Umrechnung und Streckenrechner umgesetzt; Bandpläne mit landesspezifischen Quelldaten und bekannte Empfangs-/Decoderfrequenzen, keine unbelegten Sendefreigaben.
7. [~] **DX-Statistik** (Grundpaket umgesetzt): aus eigenen Logbucheinträgen empfangene Länder, größte Entfernung, Bands und persönliche Rekorde. Fehlende Koordinaten nicht raten.
8. [ ] **Internet-PTT**: zurückgestellt bis zum Ende. Cloudflare Realtime bei Recherche 1.000 GB/Monat gemeinsam für SFU/TURN kostenfrei, danach verbrauchsabhängig; LiveKit Build 5.000 Teilnehmerminuten/Monat mit harter Freigrenze. Kostenkontrolle, Authentifizierung, Betrieb und Datenschutz vor Umsetzung klären; kein RF-Senden, keine Kostenfreigabe. Andre möchte erst die Kern-App fertigstellen.

## Stand
#99 Startautomatik/Rufzeichen von Andre am 26.12. am Gerät bestätigt. Main bleibt unangetastet. Keine manuellen Builds, Actions oder Hardwaretests.

DX-Radar erste Stufe: technische Details und Gerätetest in [DX_RADAR.md](DX_RADAR.md). Kein HF-Radar aus nicht lokalen Modellwerten vortäuschen.

#101 erfolgreich (CI 51989710128, native/JVM/APK). SHA-256 c5d08d8a47f75faf23e187c678557e3080fa5a1a0ff1d0010a888fddcfb70d43; echte Benachrichtigungsprüfung steht aus.

#103 (CI 51991717910) grün, QSL/Antennenreiter/Radarquellenstatus APK verifiziert, SHA-256 6bcdfedac47f325517a67f962e8a07979d4fb0f0666abae0b8517691c64bdfa9. Gerätetest offen.

#104 grün (CI 51992511237), Locator und DX-Statistik APK verifiziert, SHA-256 c38986cb84e1e7500b41af53f2b304a708f725122d432dbb52eebbc182556e2d. Gerätetest offen.

#105 grün (CI 51993140767), Weltkarte APK verifiziert, SHA-256 3e0aa57131ec84cc5ac6d6a54737c5c5e5efb3380ebddb29902ef4ab762712a0. Andre berichtet, dass bisherige Debug-APKs nicht übereinander installierbar sind. Vor weiteren Features: stabile Release-Signatur, steigende Versionsnummer, Logbuch-CSV-Wiederherstellung und Tropo-Ersteinrichtung; Senderwecker bleibt als nächster Schritt geplant.

#106: erste dauerhaft signierte APK, CI erfolgreich; CSV-Rücksicherung und Tropo-Ersteinrichtung enthalten. Signaturwechsel von älteren Debug-APKs ggf. einmalig erforderlich.

#107: Senderwecker umgesetzt, [Details und neue UKW-DX-Idee](SENDERWECKER.md). CI 51995492878 erfolgreich (native/JVM/APK), Signatur wie #106, VersionCode 107. APK SHA-256 ee0731ab75f90fea26688ca4d70f9b89b2c46e2203d6237b744ad8f3764827e8. Gerätetest offen.

9. [~] **UKW-DX-Logger:** manuelles Log, RDS PI/PS, GPS/QTH, Luftlinie und erweiterter CSV-Import umgesetzt. TEF6686-Live-Empfang eingebaut, Gerätetest offen; Logo-Suche und eigenes Bild lokal umgesetzt. Sendemast-Abgleich und spätere Fernsteuerung offen. [Details](UKW_DX_LOG.md).

- [x] Weltkarte und DX-Radar-Benachrichtigung am 26.12. 20:41 per Gerätetest bestätigt. 
- [~] TEF-Verbindung: Original-Logger funktioniert auf demselben Hotspot. CSV-Datumsfelder korrigiert, StationList 9030, automatische passive IP-Erkennung und Empfangsdiagnostik ergänzt; CI/erneuter Gerätetest offen. Siehe UKW_DX_LOG.md.

- [~] #110 CI erfolgreich; 22-Felder-UDP-9100-Empfang am Gerät bestätigt, Dateninterpretation noch nicht. #111 strukturelle CSV-Auswertung ergänzt; erneute CI/Gerätetest offen.

- [x] #111 CI und TEF6686-Hotspot-Gerätetest bestätigt: 36 Pakete, 0 unbekannt; Frequenz, PI, PS und Pegel korrekt dargestellt.
- [~] #112 eigener TEF DX-Logger-Reiter plus gleichmäßig zentrierte Navigation; CI/Gerätetest offen. Karte, Senderkandidaten, später TEF-/ATS-Mini-Fernsteuerung und gemeinsames Log geplant (siehe UKW_DX_LOG.md).

- [~] #113 lokaler Senderkatalog/PI-Kandidaten/Karte mit einzeln recherchiertem Münster-Testbeleg, Import & manuelle Auswahl; automatische CI und Gerätetest offen. FMLIST-Anfrage von Andre am 26.12. versandt, Antwort offen.

- [~] #114 optional OpenFreeMap/MapLibre Online-Detailkarte mit lokalen Mastpunkten und Großkreisweg, Offline-Karte bleibt. CI/Gerätetest offen.

- [x] #114 CI und Detailkarte auf S22 bestätigt (Live-Daten, Zoomen, Senderpunkt, Logbuch 2,6 km); gelber Auswahlweg noch offen.
- [~] #115 lokale TEF-Fernsteuerung mit manuellem Einstellen und 50/100-kHz-Schritten nach explizitem Einschalten. Protokoll aus öffentlich dokumentierter Firmware, echte Telemetriebestätigung; CI/Mod16-Gerätetest offen. [Details](UKW_DX_LOG.md). ATS-Mini-Steuerung und Suchlauf bleiben spätere Pakete.
- [~] #116: automatische Protokollwahl für Megatron Mod16 und Stock DP-666, Firmware-Kennung aus 9100, App-Protokoll und StationList, höchstens ein sicherer Alternativversuch derselben ausdrücklich gewünschten Frequenz. Legacy-9030 nur mit frischem Frequenzdatagramm. CI und beide Gerätetests offen. [Details](UKW_DX_LOG.md).
- [x] #116 grün; TEF Mini Megatron 2.00.15 mit automatischem App-Protokoll am Gerät bestätigt. DP-666 Stock zuhause testen.
- [~] #117: Galaxy-OS-inspiriertes Radio-Cockpit, Autoverbindung, RT-Lauftext, PI/Pegel/Stereo, Map, Suchlauf/Scan und RDS-Reset, 10/50/100 kHz mit Punkteingabe, abschließender Logbuch-Button. CI/Hardwaretest offen.
- [x] #117 CI und Cockpit-Darstellung am S22 bestätigt; weitere Scan-Gerätetests offen.
- [~] #118 TEF6686-Bezeichnungen oben und in der Navigation; anschließend eigener Galaxy-OS-Steuerbereich für ATS Mini.
- [x] #117: Suche vor/zurück am Megatron bestätigt; DX-Bandscan ohne Ergebnisliste/Ende gemeldet.
- [~] #119: tatsächliche lokale Scan-Messpunkte mit RDS/Pegel, Bandende-Erkennung und bestätigtem Stopp, keine Änderung der TEF-Kanalspeicher. CI/Gerätetest offen.
- [x] #119 grüner Build und Scan-Messpunkte am Megatron bestätigt; Wartezeit/Auto cancel Signal/Off per Radio konfigurierbar.
- [~] #120 eigener Galaxy-OS-Reiter für ATS Mini 1.1, lokale Web-API, automatische mDNS-Erkennung und manuelle private IP, Live-Anzeige, Frequenz/Modulation/Schritt/Lautstärke, gemeinsames Logbuch. [Details](GALAXY_OS_CONTROL.md). CI und Hardwaretest offen.
- [x] #120 CI grün und signierte APK, Galaxy-OS-Gerätetest offen.
- [~] #121 Hauptseitenfunktionen: benannte Speicher, 40 Frequenzsammlung-Einträge, UKW/HF-Spektrumscanner mit Messpunkten/Peak-Auswahl sowie Geräteinfos; Originalcontroller-Link für andere Seiten. Keine Firmwareänderung. CI/Gerätetest offen.

## 29.12.2026 – Öffentliche Projektübersicht
- [x] README auf dem verifizierten Stand des Entwicklungsbranches (Build 121 und nachfolgende reine Dokumentationsänderungen) vollständig neu strukturiert: LIVE/Sendepläne/HF und VHF-DX, HFcast, Karten/Antenne/QTH, Logbuch/QSL/Wecker, TEF6686 und ATS-Mini-Controller, Datennutzung, Grenzen, Danksagungen und Preview-Download. Bereits umgesetzte, praktisch geprüfte und geplante Funktionen getrennt.
- [x] Keine eigene Aktivierungsschlüsselpflicht im aktuellen Quellbaum; für diese App vorerst nicht einführen. Normale APK-Signatur und Paket-ID bleiben unverändert.
- [ ] FMLIST: mögliche Datenintegration weiter klären. Keine Datenfreigabe, bereits integrierte FMLIST-Datenbank oder offizielle Partnerschaft behaupten. Erst nach bestätigten Nutzungsbedingungen und Schnittstelle implementieren.
- [x] Ausschließlich Markdown auf development überarbeitet; Main, App-Quellcode/Signierung und Workflow unverändert. Kein neuer APK-Build für diese reine Dokumentationsänderung notwendig.
