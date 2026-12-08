# HFcast Android integration

## Current stage

The Android native bridge is a build/load smoke test only. It compiles the
HFcast 2.14.0 Rust crate for Android ARM64, packages the shared library in the
APK, and exposes the native engine version to Kotlin.

It does not yet run a propagation prediction and must not drive LIVE ON AIR
signal bars or the good/very-good filter.

## Why prediction is gated

HFcast's public API accepts transmitter/receiver coordinates, month/year,
solar index, transmit power, frequency, required SNR and noise assumptions.
Its systems report contains reliability (REL) and signal-to-noise ratio (SNR),
which are suitable inputs for a later reception indicator.

The published crate does not include the full ionospheric coefficient maps.
A prediction needs an itshfbc data tree. The upstream source repository has
an embedded-coefficients feature, but its NOTICE and licence notes identify
CCIR Report 322/340 data and discuss the scope and limits of redistribution.
We therefore do not silently bundle those files.

Before enabling predictions in the APK, choose and document one approved
coefficient-data distribution route, then add deterministic reference cases
for representative shortwave paths and verify the resulting REL/SNR values.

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
