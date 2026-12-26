# HFcast Android integration

## Current stage

The Android native bridge loads HFcast 2.14.0 on ARM64 and exposes the
native engine version to Kotlin. The integration button now sends a complete,
deterministic point-to-point test request through JNI. It uses a fixed
London-to-New-York test path, two HF bands (7.1 and 14.2 MHz), the current UTC
month/year and a documented set of diagnostic solar/noise assumptions.

A successful result must contain both the 24-hour `mufByHour` array and the
per-hour/per-frequency `cells` array. The UI reports the number of returned
cells. An HFcast validation error is kept distinct from a JNI failure.

These fixed test inputs are for validating the native interface only. They
are not a personal receiving forecast and must not drive LIVE ON AIR signal
bars or the good/very-good filter.

## Request contract

The point-to-point service requires:

- `itshfbc`: `<embedded>` when using the source-embedded coefficient tree.
- `fromLabel`, `fromLat`, `fromLon`: transmitter site.
- `toLabel`, `toLat`, `toLon`: receiver site.
- `year`, `month`, `ssn`: prediction date and smoothed sunspot number.
- `watts`: transmitter power.
- `bands`: an array of frequencies in MHz, not band names or strings.
- `requiredSnrDb`, `noiseDbw`: required signal-to-noise and noise assumptions.

The earlier empty-object probe omitted `bands`, which explains the visible
HFcast response `field "bands" must be an array`. That response proved the
JNI round trip but did not exercise a prediction.

## Attribution

HFcast Engine 2.14.0 is Apache-2.0 software by Jonathan McSweet:
https://github.com/jonathanmcsweet/hfcast-engine

The upstream NOTICE also attributes the VOACAP/IONCAP work to NTIA/ITS and
describes the provenance of the coefficient datasets. Keep the upstream
LICENSE and NOTICE with any redistributed native engine. Do not imply
endorsement by NTIA/ITS or the US Government.

## Build target

The first native CI target is arm64-v8a, matching modern Android phones.
Additional ABIs can be added after the ARM64 smoke test is stable.

## 2026-12-23: LIVE Top-5 correction after device test #94
- [x] GPS QTH saved on device; no eligible AOKI paths reported despite cached AOKI B26 and HFCC. Root cause in source: search sorted by frequency and truncated to 250 *before* handing the result to Truecast. The display cap could exclude all HF rows.
- [x] LIVE now requests the complete active schedule (normal search retains its existing 250 result cap). Only the displayed schedule cards are limited to 250, and the count labels describe the real total. Forecast uses every eligible active AOKI entry, 2–30 MHz, valid transmitter coordinates and power; no fabricated data.
- [x] Rank by current UTC hour reliability, then SNR, with only distinct frequencies and valid current-hour results. Progress is displayed while computing and cancellation is checked between native calls. No changes to native engine, assumptions, source download format or package/signing.
- [ ] Verify automated Android CI and device test on S22 with AOKI B26 and saved GPS QTH. Check at a time with >250 active schedules: higher HF frequencies must reach the forecast; no more than five distinct frequencies ordered by reliability/SNR, fewer only when insufficient valid model results. Real ATS Mini reception test still pending.

## 2026-12-23: GPS refresh and receiver SNR units after build #95
- [x] Device test: five distinct frequencies displayed from 182 eligible AOKI entries (1035 active schedules) after manual locator confirmation. This confirms UI/engine integration, **not** reception quality. All-day 100% and raw 91–98 dB values flagged as unsuitable for practical interpretation.
- [x] Source analysis: GPS acquisition is asynchronous while LIVE's refresh previously began independently and repeated only after 15 min. The GPS callback saves exact coordinates, then a state-driven collectLatest refresh waits/restarts; an existing refresh is cancelled and joined before recalculating. Uppercase locators consistently; confirming an already active GPS grid preserves exact GPS coordinates rather than silently switching to grid centre. No background GPS.
- [x] Inspected the actual pinned upstream revision `bf34e8f9f375e190ed43fcac19f25d800992e0e6`: `src/voacap/noise.rs` explicitly defines the positive noise-card magnitude below 1 W at 3 MHz (zero/negative are environment indices), and noise power in 1 Hz; `src/deck.rs` documents positive noise input; `src/voacap/modes.rs` calculates SNR from signal power minus that 1-Hz noise; `src/service.rs` passes input/output without bandwidth conversion. The old negative value did not mean −150 dBW to the actual model, despite signed examples in upstream README.
- [x] Use `noiseDbw=150` for the intended −150 dBW model assumption. Explicit provisional 6 kHz AM receiver bandwidth: conversion 10 log10(6000) ≈ 37.78 dB; request 10 + 37.78 ≈ 47.78 dB-Hz to evaluate reliability for 10 dB in that filter; display actual model SNR minus 37.78 dB. Do not clamp/fabricate the resulting SNR or reliability. Display units and assumptions; no signal measurement implied. Fixed JNI debug probe also uses positive noise magnitude. Native engine untouched.
- [ ] Verify automated CI; S22 device test with GPS auto and manual locator, first-open refresh and permission flow, no double confirmation; check realistic spread of model output under the stated assumptions; verify actual ATS Mini reception. Noise/antenna/receiver bandwidth calibration remains open, no guarantee of accurate reception.


## 2026-12-26: Kompakte LIVE-Übersicht nach Gerätetest #96
- [x] Andre bestätigt am S22, dass #96 bisher sehr gut funktioniert. Die Top-5-Prognose bleibt rechnerisch unverändert (vollständige aktive Liste als Eingabe, Zuverlässigkeit/SNR, 6-kHz-Annahme).
- [x] LIVE ON AIR mit QTH/PLZ rechts, einzigem dynamischem Zähler, kleinem Aktualisierungsstatus; Quelle und Standortdetails bleiben aufklappbar.
- [x] Top 5 direkt darunter; aktuelle Modellwerte sichtbar, 24-Stunden-Werte und Annahmen optional aufklappbar. Keine Messung am Empfänger.
- [x] Vollständige aktive Sendeplanliste ohne 250er-Limit, nach Frequenzband mit Bereich und Anzahl. Bestehende Rundfunkbandgrenzen bleiben unverändert; Lücken, LW/MW, Frequenzen ab 30 MHz und sonstige Angaben werden in eigenen, disjunkten Gruppen erfasst. Leere Bänder bleiben auswählbar; jede Zeile gehört genau einer Gruppe an. Die Suche im separaten Sender-Tab behält ihr bisheriges Limit.
- [x] Aufklappbare Bandwahl, sofortige Anzeige aller Treffer des ausgewählten Bands, LazyColumn für eine speicherschonende lange Liste. Aktualisieren verwendet denselben serialisierten GPS-/Refresh-Pfad wie die 15-Minuten-Automatik; Bandauswahl bleibt erhalten.
- [x] Weltraumwetter am Ende, standardmäßig zugeklappt; Solarflux und Kp unverändert verfügbar.
- [x] Drei JVM-Prüfungen für 1400 Einträge in einem Band, Grenzwerte/Lücken und leere Bänder ergänzt; Android-CI ruft testDebugUnitTest auf. Ausführung steht noch aus.
- [ ] CI-Ergebnis und Gerätetest: Summen aller Bandgruppen mit Gesamtzahl vergleichen (auch Frequenzen zwischen Bändern), langes Band bis zur letzten Zeile scrollen, Band wechseln/aktualisieren und Auswahl beibehalten, GPS/PLZ/kein QTH, 24h-Details und Weltraumwetter öffnen/schließen. Keine Änderung an Engine, Signierung, Berechtigungsabfrage oder Main.
