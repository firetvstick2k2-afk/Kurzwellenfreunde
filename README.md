# Kurzwellenfreunde

Eine deutschsprachige Android-App für Kurzwellenhörer (SWL), Amateurfunk und CB-Funk.

## Projektstatus
Grundgerüst – Build 1. Enthalten sind die Android-App-Grundstruktur, Navigation und erste Platzhalter. Echte Senderdaten und Online-/Offline-Suche werden schrittweise angebunden.

## Erste Funktion: HF Bandmonitor

Der native Android-HF-Bandmonitor portiert die 29-Band-Übersicht des ATS Mini. Er zeigt Tag- und Nachtbewertungen, kennzeichnet abgeleitete SWL-/CB-/FM-Werte mit `~`, bietet 15 Seiten mit je zwei Bändern und speichert den letzten erfolgreichen Datenstand lokal für den Offline-Modus. Datenquellen: Map For HAM, SQ3SWG und WSPR. Die ursprüngliche Interpretation der Schätzwerte bleibt erhalten. Die MIT-Attribution ist in `THIRD_PARTY_NOTICES.md` dokumentiert.

## Geplante Bereiche
- Start: Übersicht und Schnellzugriffe
- Sender finden: Frequenzsuche, standardmäßig online; Offline-Modus per Einstellung
- Ausbreitung: Sonnenaktivität, Bandbedingungen und Ausbreitungsinformationen
- Logbuch: SWL-Empfangsbeobachtungen und Funkkontakte (Amateurfunk und CB-Funk)
- Mehr: Einstellungen, Bandplan, Kontakte und digitale QSL-Karten

## Technik
- Native Android-App mit Kotlin und Jetpack Compose
- Mindestversion: Android 8.0 (API 26)
- Oberfläche: Deutsch

## Entwicklung
Aktive Entwicklung auf dem Branch development. main bleibt unangetastet, bis eine ausdrückliche Freigabe zum Übernehmen vorliegt.

## Datenquellen
Für Sender- und Sendeplandaten werden geeignete Quellen wie EiBi, AOKI und HFCC geprüft. Vor einer Integration werden Lizenz, Nutzungsbedingungen und Aktualisierungswege geklärt. Kein unerlaubtes automatisiertes Auslesen fremder Webseiten.

## Native HFcast-Integrationstest

Die ARM64-Native-Library wird im Android-CI-Build mitgebaut und paketiert. Unter **Mehr → HFcast · Native Engine** kann geprüft werden, ob die Bibliothek geladen wurde und ob die Engine-Version über JNI abgefragt werden kann. Dieser Diagnosepunkt bestätigt ausschließlich das Laden der nativen Brücke; er aktiviert noch keine Empfangs- oder Ausbreitungsprognose.



## UKW-/VHF-/UHF-DX
Im HF-Bandmonitor auf den letzten beiden Seiten: echte europäische WSPR-Meldungen für 2 m (144–146 MHz) und 70 cm (430–440 MHz), Sporadic-E-Indizien für 2 m und UKW (87,5–108 MHz) sowie optionale regionale Tropo-Prognosen aus Wetterprofilen. Für Tropo zuerst QTH unter Mehr → Standort speichern. Bei der Ersteinrichtung ist die Wetteroption vorausgewählt, mit Erklärung und Abschaltmöglichkeit; nur auf ganze Grad gerundete Koordinaten gehen an Open-Meteo. Keine zusätzliche GPS-Abfrage, keine Hintergrund-Ortung. Quellen und Zeitstempel werden angezeigt. Modellwerte und Empfangsmeldungen Dritter sind keine Empfangsgarantie am eigenen Standort. Kostenloser, nichtkommerzieller Gebrauch der Datenquellen vorausgesetzt.

## Automatische Startaktualisierung und Rufzeichen
Unter **Mehr** ist die Startaktualisierung standardmäßig aktiv (abschaltbar). EiBi, AOKI, HFCC, HF-Bandmonitor, Weltraumwetter und VHF/UKW-Daten werden ohne Öffnen der jeweiligen Seite geprüft. Gültige lokale Daten werden über Neustarts wiederverwendet; manuelle Aktualisierung und Offline-Modus bleiben verfügbar. Die optionale GPS-Automatik bestimmt beim Appstart einmalig den QTH, wenn die Standortfreigabe bereits erteilt wurde. Kein Ortungsdienst im Hintergrund. Beim ersten Start kann ein eigenes Amateurfunk- oder freies CB/SWL-Rufzeichen lokal gespeichert, übersprungen oder später geändert werden. Details und Prüfplan: [Startautomatik](docs/STARTAUTOMATIK.md).

## Funkwerkzeuge und DX-Roadmap
Unter **Antenne** in der unteren Leiste kannst du offline Wellen- und Drahtlängen sowie die ungefähren Frequenzen für vorhandenen Draht berechnen. Einheiten kHz/MHz, einstellbarer Verkürzungsfaktor, Dipol-Gesamt- und Schenkellänge. Keine Empfangs- oder Anpassungsgarantie. [Weitere bestätigte Ideen und Prüfplan](docs/FUNKWERKZEUGE_ROADMAP.md).

**DX-Radar (UKW, 2 m, 70 cm):** freiwillige Benachrichtigung für frische regionale Tropo-/Sporadic-E-Indikatoren, mit Bandwahl, Schwelle, Intervall und Ruhezeit. Kein bestätigter lokaler Empfang, keine Hintergrund-Ortung. Details: [DX-Radar](docs/DX_RADAR.md).

**Logbuch:** persönliche SWL-, CB- und AFU-Einträge mit UTC, Frequenz, Sender/Rufzeichen, Betriebsart, Rapport, QTH und Notizen. Lokal speichern, bearbeiten, einzeln löschen und als CSV exportieren oder wieder einlesen. Sender-Suche und LIVE können einen Entwurf vorausfüllen; eine wirkliche Empfangsbeobachtung muss der Benutzer selbst speichern. [Logbuch-Details](docs/LOGBUCH.md).

**Digitale QSL-Karten:** am gespeicherten Logbucheintrag „QSL-Karte“ öffnen, eine von zwei Vorlagen wählen, persönlichen Gruß eingeben und als PNG speichern oder über Android selbst teilen. SWL-Bericht und QSO-Bestätigung sind klar getrennt. [QSL-Karten](docs/QSL_KARTEN.md).

**Locator-Rechner und DX-Statistik:** unter Antenne Maidenhead-Locator in Koordinaten umrechnen, Großkreisentfernung und Startrichtung bestimmen; Koordinaten in Locator umrechnen. Im Logbuch persönliche Statistik und größte aus eigenen gültigen Locatorangaben berechenbare Entfernung. Alle Berechnungen offline; Rastermitte ist nur eine Schätzung. [Details](docs/QTH_DX_STATISTIK.md).

**Weltkarte:** aus LIVE und der Sender-Suche aufrufbar. Tatsächlich hinterlegte Senderkoordinaten, eigene QTH-Rastermitte, geografische Startrichtung und Großkreisweg. Offline-Grundkarte aus Natural Earth, keine Kartendienst-Anmeldung oder Koordinatenübertragung. [Details](docs/WELTKARTE.md).

**Updatefähige APK:** ab dem ersten fest signierten Build dieselbe Paket-ID, fortlaufende CI-Buildnummer und geprüfter Signaturschlüssel. Bei Wechsel von vorherigen Debug-APKs ist ggf. einmalig eine Neuinstallation nötig; vorher Logbuch-CSV exportieren, danach wieder einlesen. [Details](docs/APK_SIGNIERUNG.md).

**Senderwecker:** in LIVE oder Sender am gewünschten Sendeplaneintrag eine freiwillige lokale Erinnerung auswählen. UTC/Ortszeit, Vorlauf und optional mehrere Tage; gespeicherte Erinnerungen unter Mehr. [Details](docs/SENDERWECKER.md).

**UKW-DX-Logbuch:** eigenes Empfangslog (87,5–108 MHz), UTC, PI/PS, Pegel, QTH und Senderkoordinaten, Luftlinie, QSL und CSV. Optional Live-Daten vom eigenen TEF6686 über UDP 9100 empfangen; Senderlogo auf Wunsch aus Wikimedia Commons suchen oder eigenes Bild wählen. Sendemast-Abgleich und Fernsteuerung sind geplant. [Details](docs/UKW_DX_LOG.md).
