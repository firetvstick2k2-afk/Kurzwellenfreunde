package de.kurzwellenfreunde.app

/** Geometric length estimates, not an impedance or matching calculation. */
internal data class AntennaLengths(
    val freeWaveMeters: Double,
    val quarterMeters: Double,
    val halfMeters: Double,
    val fiveEighthMeters: Double
)

internal data class AntennaFrequencies(val quarterMHz: Double, val halfMHz: Double)

internal object AntennaMath {
    private const val LIGHT_M_MHZ = 299.792458

    fun decimal(text: String): Double? {
        val normalized = text.trim()
        if (normalized.length > 24 || !Regex("[0-9]+([.,][0-9]+)?|[.,][0-9]+").matches(normalized)) return null
        return normalized.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun frequencyMHz(text: String, khz: Boolean): Double? =
        decimal(text)?.let { if (khz) it / 1000.0 else it }?.takeIf { it in 0.001..3000.0 }

    fun wireMeters(text: String): Double? = decimal(text)?.takeIf { it in 0.01..1000.0 }

    fun shorteningFactor(text: String): Double? = decimal(text)?.takeIf { it in 80.0..100.0 }?.div(100.0)

    fun lengths(frequencyMHz: Double, factor: Double): AntennaLengths? {
        if (frequencyMHz !in 0.001..3000.0 || factor !in 0.8..1.0) return null
        val wave = LIGHT_M_MHZ / frequencyMHz
        val wireWave = wave * factor
        return AntennaLengths(wave, wireWave / 4.0, wireWave / 2.0, wireWave * 5.0 / 8.0)
    }

    // Treat available wire as either one quarter-wave element or the full half-wave length.
    fun frequencies(wireMeters: Double, factor: Double): AntennaFrequencies? {
        if (wireMeters !in 0.01..1000.0 || factor !in 0.8..1.0) return null
        val base = LIGHT_M_MHZ * factor / wireMeters
        return AntennaFrequencies(base / 4.0, base / 2.0)
    }
}
