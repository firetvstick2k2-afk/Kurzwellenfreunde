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

