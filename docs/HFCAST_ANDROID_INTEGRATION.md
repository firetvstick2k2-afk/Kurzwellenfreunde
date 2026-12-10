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

## Coefficient data and distribution gate

The current `native/hfcast-android/Cargo.toml` explicitly enables the upstream
`embedded-coefficients` feature. This compiles the upstream coefficient files
into the native library. The upstream repository's NOTICE distinguishes the
Apache-2.0 software from coefficient datasets originating in CCIR Reports 322
and 340, and its embedded-data notes describe redistribution as unresolved
for those files.

Consequently, a successful local/device test does not establish that an APK
containing these coefficient files may be redistributed. Before publishing or
sharing such an APK, the coefficient-data distribution route and applicable
permissions must be reviewed and documented. Do not treat the software
licence alone as permission to redistribute the embedded datasets.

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
