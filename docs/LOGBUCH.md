# Persönliches Logbuch – Grundpaket (26.12.2026)

## Umgesetzt
- [x] Eigene drei Eintragsarten SWL (gehört), CB-QSO und AFU-QSO; freiwilliges eigenes Rufzeichen aus #99 und gespeicherter Maidenhead-Locator für neue Entwürfe. Eigene QTH-Angabe bleibt pro Eintrag editierbar, alte Einträge ändern sich nicht mit GPS.
- [x] UTC-Datum und Uhrzeit (jetzt vorausgefüllt, manuell änderbar), Frequenz in kHz mit Komma oder Punkt, Betriebsart, Sender/gehörtes Rufzeichen bzw. Gegenstation, optional Name, Land, QTH Gegenstation, SWL-Senderstandort/Sprache, SINPO oder gegebener/erhaltener Rapport und Notizen. Pflichtfelder und Längen geprüft.
- [x] App-interne SQLite-Datenbank mit stabiler ID und UTC-Sortierindex, keine Netzverbindung für Logbuchoperationen. Schreiben, Bearbeiten und Löschen je Eintrag; Bestätigungsdialog vor Löschung. Keine heimliche automatische Annahme eines Empfangs; Eintrag erst nach bewusstem Speichern. Bestehende Android-Systembackup-Einstellung bleibt unverändert.
- [x] Suchfeld und Typfilter, vollständige LazyColumn statt willkürlicher 250-Titel-Grenze. Editor auf kleinen Displays scrollbar, Speichern/Abbrechen am unteren Rand. Entwurfsdaten im Screen bei Rotation über saveable State.
- [x] Live-Sendeplan und Sender-Suche: „Ins Logbuch“ führt zu einem SWL-Entwurf, Sendername/Frequenz/Land/Standort/Sprache vorausgefüllt; eigener tatsächlicher Empfang, UTC und Rapport sind vom Benutzer zu bestätigen. Keine Daten aus Modellprognosen als gemessene Empfangswerte.
- [x] Alle Logbuch-Einträge als UTF-8-CSV mit BOM, Semikolon-Trennung und deutscher Frequenzdezimaldarstellung an einen vom Nutzer gewählten SAF-Speicherort exportieren. Anführungszeichen, Zeilenumbrüche, Semikolon und mögliche Spreadsheet-Formeln sicher maskiert (Apostroph vor gefährlichen Zellen, Original bleibt unverändert). Keine automatische externe Übermittlung.
- [x] Vier JVM-Tests für UTC-/Frequenz-Rundlauf, Validierung/Rapporte, CSV-Quoting/Formelschutz und Sendeplan-Vorausfüllung.

## Offen
- [ ] Automatische CI und APK verifizieren, Gerätetest: SWL/CB/AFU erstellen, bearbeiten, nach App-Neustart lesen, gezielt löschen, Suche, CSV öffnen und die explizite Sendeplan-Vorausfüllung ausprobieren. Bei einem fehlgeschlagenen Export kann eine unvollständige Zieldatei verbleiben; App meldet Fehlschlag.
- [ ] Export/Import für Wiederherstellung (CSV ist in dieser Stufe nur Export), optionale ADIF-Interoperabilität mit Version/Formatvalidierung.
- [ ] QSL-Vorlage/Export aus bestätigtem lokalem Eintrag, danach DX-Statistik und Kartenentfernung bei belegten Standorten. Keine Daten an Dritte ohne Nutzeraktion.


#102 CI 51990451265 erfolgreich; native und JVM-Prüfungen sowie APK-Veröffentlichung verifiziert. SHA-256 8796cb751f6c70f161d352bbfe4e16b5f2fc472e4ff6a1444f94ffaebcbd7da8. Gerätetest weiterhin offen.

## CSV-Wiederherstellung nach Signaturwechsel
- [x] "Logbuch-CSV einlesen" über Android-Dateiauswahl, nur eigenes CSV-Format (UTF-8/BOM, Semikolon, Anführungszeichen, Mehrzeiler), maximal 8 MB und 10.000 Zeilen. Unbekannte Header oder strukturelle Fehler blockieren den Import. Vorschau gültiger/ungültiger Zeilen, bewusste Bestätigung.
- [x] Transaktionaler Import; identische Einträge (inkl. Frequenz auf Hz gerundet) werden übersprungen, vorhandene Einträge niemals überschrieben oder gelöscht. Formel-Sicherungsapostroph aus eigenem Export wird wieder entfernt; ein ursprünglich absichtlich vor Formelsymbol eingegebenes Apostroph ist im älteren CSV nicht eindeutig unterscheidbar. Drei JVM-Prüffälle für Rundlauf/Fehler.
- [ ] Gerätetest: Export aus #102–105, einmaligen Installationswechsel, Import, Wiederholung ohne Duplikate. Weitere explizite vollständige Backup-Formate später.
