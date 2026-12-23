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
