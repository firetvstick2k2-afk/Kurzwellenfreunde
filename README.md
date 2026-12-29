<div align="center">
  <img src="https://raw.githubusercontent.com/firetvstick2k2-afk/Kurzwellenfreunde/development/app/src/main/res/drawable-nodpi/ic_launcher.png" alt="Kurzwellenfreunde App-Logo" width="116">
  <h1>Kurzwellenfreunde</h1>
  <p><strong>Die Welt des Funkempfangs in einer Android-App</strong></p>
  <p>Kurzwelle · SWL · UKW-DX · Amateurfunk · CB-Funk</p>

  [![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/releases)
  [![Entwicklung](https://img.shields.io/badge/Entwicklung-Build%20121-1976D2)](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/releases/tag/build-121)
  [![Sprache](https://img.shields.io/badge/Sprache-Deutsch-1565C0)](#funktionsübersicht)
</div>

Kurzwellenfreunde ist ein unabhängiges Hobbyprojekt von Funkbegeisterten für Funkbegeisterte. Die Idee: Sendepläne, Ausbreitungsprognosen, echte Empfangsdaten und ein persönliches Logbuch gehören zusammen. Ob man nachts auf Kurzwelle nach fernen Stationen sucht, auf UKW nach einem ungewöhnlichen RDS-Signal Ausschau hält oder ein CB-Funkgespräch dokumentiert – die App soll dabei unterstützen.

Sie lässt sich eigenständig als Nachschlagewerk und Empfangsplaner nutzen. Mit einem kompatiblen **TEF6686-Empfänger** oder einem **ATS Mini mit Galaxy OS** wird daraus zusätzlich ein Funk-Cockpit zur lokalen Bedienung und Auswertung des eigenen Radios.

Die App ersetzt weder einen Funkempfänger noch einen Empfangsnachweis. Sie unterscheidet konsequent zwischen **geplanten Aussendungen**, **berechneten Empfangschancen** und **tatsächlich empfangenen Signalen**.

## 📱 Ausprobieren

- [Aktueller Entwicklungsbuild 121 – APK herunterladen](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/releases/download/build-121/Kurzwellenfreunde.apk)
- [Release-Informationen und SHA-256-Prüfsumme](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/releases/tag/build-121)

Deutschsprachige, native Android-App ab Android 8.0 (API 26). Die integrierte HFcast-Engine ist derzeit für ARM64 verfügbar. Es handelt sich um eine Entwicklungsvorschau, nicht um eine abschließend auf allen Geräten geprüfte Version. Für die App ist kein eigener Aktivierungsschlüssel erforderlich. Ein eigener Funkempfänger ist nur für die Radiofunktionen erforderlich.

Bereits fest signierte APKs verwenden die gleiche Paket-ID und Signatur für Updates. Wenn noch eine ältere Debug-APK installiert ist, kann einmalig eine Neuinstallation erforderlich sein; vorher bitte das Logbuch als CSV sichern. [Details zur APK-Signierung](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/APK_SIGNIERUNG.md).

## Funktionsübersicht

### 🌍 LIVE ON AIR – was sendet gerade?

- Anzeige der nach veröffentlichten Sendeplänen momentan aktiven Rundfunkaussendungen, einschließlich UTC-Zeit und Datenquelle.
- Kompakte Übersicht mit eigenem QTH, Zahl aktiver Aussendungen und aufklappbarer Bandwahl. Die LIVE-Liste lässt sich bandweise vollständig durchsuchen.
- Persönliche **Top 5 der aussichtsreichsten Kurzwellenfrequenzen** anhand gültiger Senderstandorte, Leistung, QTH und lokal berechneter HFcast-/Truecast-Modellwerte.
- Optionale 24-Stunden-Vorschau mit Modell-SNR, Zuverlässigkeit und ausgewiesenen Annahmen; die Berechnung ist keine gemessene Signalstärke.
- Weltraumwetter mit Solarflux und planetarem Kp-Index.
- Direkte Übernahme in die Karte, den Senderwecker oder einen Logbuchentwurf.

[HFcast und Empfangsprognose im Detail](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/HFCAST_ANDROID_INTEGRATION.md)

### 📻 Sender finden

- Weltweite Kurzwellen-Sendepläne aus EiBi, AOKI und HFCC mit Frequenz, Sender, Sprache, Zielgebiet, Standort und UTC-Zeiten, soweit die jeweilige Quelle diese Angaben enthält.
- Suche nach Frequenz oder Sendername, Filter nach Sprache und Frequenzband.
- Online-Aktualisierung und lokal gespeicherter Sendeplan für den Offline-Modus.
- Karte für Einträge mit belegten Koordinaten und freiwillige Erinnerungen vor einer Aussendung.

### ☀️ HF-Bandmonitor, Ausbreitung und DX-Radar

- Übersicht über 29 Bänder und Empfangsbereiche: Lang- und Mittelwelle, Kurzwellenrundfunk, Amateurfunk, CB, 2 m, 70 cm und UKW.
- Tag-/Nachtbewertungen mit Zeitstempel; abgeleitete Schätzwerte sind gekennzeichnet.
- Europäische WSPR-Empfangsmeldungen für 2 m und 70 cm, Sporadic-E-Indizien für 2 m und UKW sowie optionale regionale Tropo-Indikatoren.
- **DX-Radar** für UKW, 2 m und 70 cm: freiwillige Benachrichtigungen bei passenden frischen Indizien, mit Bandwahl, Schwelle, Prüfintervall und Ruhezeiten.
- Gespeicherte Daten bleiben bei vorübergehenden Verbindungsfehlern verfügbar, solange sie innerhalb der jeweiligen Gültigkeitsgrenze liegen.

Die Modell- und Drittanbieterbeobachtungen sind eine Orientierung für den Empfangsversuch, keine Garantie für eine Bandöffnung am eigenen Standort. Hintergrundbenachrichtigungen unterliegen den Android-Systemgrenzen.

[DX-Radar](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/DX_RADAR.md) · [VHF/UHF/UKW-DX](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/VHF_UHF_UKW_DX.md)

### 🗺️ Karten, Locator und Antennenrechner

- Offline-Weltkarte auf Basis von Natural Earth mit Senderstandorten, eigenem Empfangsort und Großkreiswegen.
- Geografische Entfernung und Startrichtung zum hinterlegten Sender; fehlende Koordinaten werden nicht geraten.
- Maidenhead-Locator in Koordinaten umrechnen und umgekehrt, Entfernungs- und Richtungsrechner.
- Antennenrechner für Wellenlänge, Viertelwelle, Halbwelle, 5/8-Welle und Dipol mit einstellbarem Verkürzungsfaktor.
- Umkehrrechnung: Welche Frequenz passt rechnerisch zu einer vorhandenen Drahtlänge? Die Ergebnisse sind Richtwerte, keine Aussage über reale Antennenanpassung oder Empfangsgüte.
- Optionale detaillierte Online-Karte für den UKW-Senderabgleich; die Offline-Karte bleibt als Alternative verfügbar.

[Weltkarte](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/WELTKARTE.md) · [QTH und DX-Statistik](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/QTH_DX_STATISTIK.md) · [Funkwerkzeuge](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/FUNKWERKZEUGE_ROADMAP.md)

### 📒 Persönliches Funk-Logbuch und digitale QSL-Karten

- Lokale SWL-, CB-, Amateurfunk- und UKW-DX-Einträge mit UTC, Frequenz, Station/Rufzeichen, Betriebsart, Rapport, QTH, Notizen und gegebenenfalls RDS-/Signalwerten.
- Einträge bearbeiten, löschen, durchsuchen und als CSV exportieren oder wieder importieren.
- Empfangsdaten aus LIVE, Sender-Suche und kompatiblen Radios in einen Entwurf übernehmen; die tatsächliche Empfangsbeobachtung bestätigt der Nutzer selbst.
- Persönliche DX-Statistik auf Basis eigener Logbucheinträge, beispielsweise Länder, Bänder und größte berechenbare Entfernung.
- Digitale QSL-Karten aus einem gespeicherten Eintrag, zwei Vorlagen (Rocky-Blau und Retro-Amber), persönlicher Gruß, PNG-Export und bewusstes Teilen über Android.

[Logbuch](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/LOGBUCH.md) · [QSL-Karten](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/QSL_KARTEN.md)

### ⏰ Senderwecker

Interessante Aussendungen lassen sich direkt im Sendeplan auswählen. Die App speichert eine freiwillige lokale Erinnerung mit Vorlauf, UTC-/Ortszeit und optional weiteren Sendetagen. Die vorhandenen Erinnerungen lassen sich unter **Mehr** verwalten.

[Senderwecker](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/SENDERWECKER.md)

### 📡 TEF6686 DX-Logger – das UKW-Funk-Cockpit

Der eigene TEF6686-Reiter vereint die Live-Anzeige eines kompatiblen Radios, Fernsteuerung, UKW-DX-Scan und Logbuch.

- Automatische passive Geräteerkennung im lokalen Netz; alternativ kann die Verbindung manuell eingerichtet werden.
- Unterstützung der Logger-/StationList-Datenformate 9100 und 9030 mit einer zur tatsächlich erkannten Firmware passenden Protokollwahl.
- Großes blaues Siebensegment-Frequenzdisplay, echtes RDS (PI, PS, Radiotext), Pegel, Stereo/Mono und verfügbare Statusinformationen.
- Direkte Frequenzeingabe und Schrittweiten 10, 50 und 100 kHz. Suchlauf, RDS-Reset und DX-Scan bei entsprechend unterstützter Firmware.
- Scan-Ergebnisliste mit tatsächlichen empfangenen Messpunkten, RDS-Treffern und stärkstem beobachtetem Pegel. Einen Treffer durch Antippen erneut abstimmen.
- UKW-Senderkandidaten nach Frequenz und PI vergleichen, konkrete Senderstandorte auf der Karte auswählen und Entfernung sowie Richtung berechnen.
- Freiwilliger Import eigener zulässiger Senderdaten, lokale Senderlogos aus eigener Bildauswahl oder lizenzgekennzeichneten Wikimedia-Commons-Treffern.
- Übernahme bestätigter Live-Daten in das gemeinsame Logbuch. Keine automatische Empfangsbestätigung aufgrund eines PI-Codes allein.

**Praxisstand:** Live-Daten, Frequenzfernsteuerung und Cockpit wurden mit Megatron 2.00.15 getestet; auch mit einem zweiten Empfänger mit gemeldeter Firmware v2.20 wurden Live-Daten und Direktabstimmung bestätigt. Die Unterstützung einzelner Zusatzbefehle hängt von der jeweiligen Firmware ab.

[TEF6686 und UKW-DX: ausführliche Dokumentation](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/UKW_DX_LOG.md)

### 🛰️ Galaxy OS – ATS Mini steuern

Ein separater Reiter für kompatible ATS-Mini-Empfänger mit [Galaxy OS](https://github.com/firetvstick2k2-afk/Galaxy-OS), über die bereits vorhandene lokale Webschnittstelle:

- Gerätesuche über mDNS oder manuelle lokale Verbindung im gemeinsamen WLAN/Hotspot.
- Native Radioanzeige mit Frequenz, Modulation (FM, AM, USB und LSB), RSSI, SNR, Stereo und verfügbaren RDS-Informationen.
- Explizite Direktabstimmung, Frequenzschritte, Lautstärke und vorhandene benannte Speicher.
- Direkt anwählbare Frequenzsammlung mit 40 Einträgen aus sieben Gruppen.
- UKW- und HF-Spektrumscans über die Radio-API: reale Messpunkte und Peakliste, anklickbare Frequenzen.
- Geräteinformationen auf Abruf, optionaler Link zur originalen Weboberfläche und gemeinsames Logbuch.

Befehle werden erst nach ausdrücklicher Aktivierung gesendet und nach Möglichkeit anhand der Antwort des Radios bestätigt. Die App selbst erzeugt keine Funkübertragung. Der aktuelle Controller ist gebaut und PC-seitig geprüft; der vollständige ATS-Mini-Gerätetest steht noch aus. Ein fortlaufender Decoder-Livebildschirm ist **noch nicht** Teil dieser App.

[Galaxy-OS-Steuerung und Kompatibilitätsgrenzen](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/GALAXY_OS_CONTROL.md)

## 📍 Senderdaten und FMLIST

Eine verlässliche Zuordnung von UKW-Frequenz, RDS-PI und tatsächlichem Sendemast ist ein zentrales Ziel des Projekts. Gleiche Frequenzen und PI-Codes können an mehreren Standorten vorkommen – deshalb zeigt der Logger Kandidaten und überlässt die Auswahl dem Nutzer.

Derzeit gibt es einen lokalen Katalog für selbst erfasste oder zur Nutzung freigegebene Senderdaten sowie einen einzeln belegten Referenzdatensatz für den Gerätetest. **Eine flächendeckende FMLIST-Datenbank ist noch nicht integriert.** Der mögliche Anschluss an FMLIST wird fachlich und hinsichtlich der Nutzungsrechte geklärt. Erst nach ausdrücklicher Freigabe und Klärung von Schnittstelle, Umfang, Aktualisierung und Attribution sollen entsprechende Daten verwendet werden. Es werden keine geschützten Datenbestände übernommen oder unzulässige Zugriffe eingerichtet.

Unser Ziel ist ein nachvollziehbarer, respektvoller Umgang mit den Quellen: Herkunft und Aktualität sollen erkennbar bleiben. Eine mögliche Zusammenarbeit ist keine bereits erteilte Datenlizenz oder offizielle Empfehlung.

## 🔒 Datenschutz und Offline-Nutzung

- Eigene Logbücher, Rufzeichen, QTH und Einstellungen verbleiben grundsätzlich lokal auf dem Gerät.
- GPS ist freiwillig; eine automatische Standortbestimmung erfolgt beim Start, nicht als dauerhafte Hintergrundortung. QTH kann alternativ manuell angegeben werden.
- Bei aktivierter regionaler Tropo-Bewertung wird nur die gerundete QTH-Region an Open-Meteo übergeben. Die persönliche HFcast-Berechnung und Entfernungsrechnungen laufen lokal.
- Sendepläne und geeignete Ausbreitungsdaten werden mit Zeitstempel zwischengespeichert. Im Offline-Modus werden keine neuen Internetabfragen für diese Daten gestartet.
- Die optionale Online-Detailkarte benötigt einen Kartenabruf (der Kartendienst sieht dabei technisch notwendige IP-/Kacheldaten). Eigene Logbücher werden nicht an diesen Dienst gesendet.
- Radioverbindungen erfolgen über das eigene lokale Netzwerk, nicht über einen Cloud-Proxy. Export, Teilen, Logo-Suche und Fernsteuerung erfolgen bewusst durch den Nutzer.

[Startautomatik und Cache](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/STARTAUTOMATIK.md)

## 🚧 Was kommt als Nächstes?

| Bereich | Stand |
| --- | --- |
| Vollständiger UKW-Sendermastkatalog | Freigaben und Datenquellen klären |
| Saisonwechsel bei Sendeplänen | Aktuelle, geprüfte Formate und Aktualisierung weiter absichern |
| TEF6686 | Weitere Firmwarevarianten und Zusatzfunktionen praktisch prüfen |
| ATS Mini / Galaxy OS | Gerätetest, anschließend mögliche lokale Decoder-Ergebnisansichten |
| Funkwerkzeuge | Bandpläne, weitere DX-Auswertungen und Logbuch-Archivfunktionen |
| Kontakte und Internet-PTT | Ideen für später; noch nicht umgesetzt |

Die Entwicklung läuft auf dem Branch [development](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/tree/development). Der [Funkwerkzeuge-Fahrplan](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/docs/FUNKWERKZEUGE_ROADMAP.md) enthält den technischen Verlauf, Prüfungen und offene Punkte; erfolgreiche Builds sind nicht mit abgeschlossenen realen Empfangstests gleichzusetzen.

## 🤝 Danksagungen und Datenquellen

Hinter jeder guten Funk-App steckt auch die Arbeit vieler Menschen, die Messungen, Daten, Protokolle und Software mit der Funkgemeinschaft teilen. Vielen Dank an:

- **EiBi (Eike Bierwirth), AOKI und HFCC** für die zugänglichen internationalen Kurzwellen-Sendeplaninformationen.
- **Jonathan McSweet / [HFcast Engine](https://github.com/jonathanmcsweet/hfcast-engine)** sowie NTIA/ITS für die Grundlagen der VOACAP-/IONCAP-Ausbreitungsberechnung.
- **Map For HAM**, **SQ3SWG**, **[WSPR.live / WSPRnet](https://wspr.live/)**, **[NOAA SWPC](https://www.swpc.noaa.gov/)** sowie **[KC2G](https://prop.kc2g.com/acknowledgments/)** und die beteiligten GIRO-Ionosonden für die Ausbreitungs- und Weltraumwetterdaten.
- **[Open-Meteo](https://open-meteo.com/)** für Wettermodelldaten, auf deren Grundlage eigene regionale Funkindikatoren berechnet werden.
- **[PE5PVB und die TEF6686-Community](https://github.com/PE5PVB/TEF6686_ESP32)** für die öffentlich dokumentierten Schnittstellen und die hervorragende Arbeit an UKW-Empfängern. Der Logger ist eine eigenständige Android-Implementierung.
- **[ATS-Mini-Entwickler](https://github.com/firetvstick2k2-afk/ats-mini-dev)** und die Funkcommunity für die Grundlagen des Bandmonitors und die Inspiration.
- **[Natural Earth](https://www.naturalearthdata.com/)**, **[OpenStreetMap](https://www.openstreetmap.org/copyright)**, **[OpenFreeMap](https://openfreemap.org/)**, **[MapLibre](https://maplibre.org/)** und **Wikimedia Commons** für Kartenmaterial, Kartensoftware und lizenzgekennzeichnete Bildquellen.
- **[FMLIST](https://www.fmlist.org/)** und der UKW-/TV-Arbeitskreis für ihre wertvolle Arbeit an der Dokumentation der Rundfunklandschaft.
- Allen Funkfreunden, die sich die Zeit nehmen, die App auszuprobieren, Rückmeldungen zu geben und gemeinsame Ideen weiterzuentwickeln.

Technische Grundlage: Kotlin, Jetpack Compose, Android SDK und eine native HFcast-JNI-Brücke. Die Rechte und Lizenzbedingungen der jeweiligen Daten- und Softwarequellen gelten weiterhin. [Lizenz- und Quellenhinweise](https://github.com/firetvstick2k2-afk/Kurzwellenfreunde/blob/development/THIRD_PARTY_NOTICES.md).

---

<div align="center">

**Von Funkfreunden für Funkfreunde.**

Viel Freude beim Empfang, immer gute Signale und 73! 📻

</div>
