package de.kurzwellenfreunde.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneOffset
import java.time.ZonedDateTime

internal data class HfcastHourlyValue(
    val hourUtc: Int,
    val reliability: Double,
    val snrDb: Double
)

internal data class HfcastPathForecast(
    val entry: SenderScheduleEntry,
    val hourlyValues: List<HfcastHourlyValue>
) {
    fun valueAt(hourUtc: Int): HfcastHourlyValue? =
        hourlyValues.firstOrNull { it.hourUtc == hourUtc }
}

internal data class HfcastForecastBatch(
    val forecasts: List<HfcastPathForecast>,
    val message: String
)

/**
 * Builds personal, point-to-point Truecast forecasts only from AOKI rows
 * carrying both transmitter coordinates and a positive transmitter power.
 * Missing source data is never replaced with guessed transmitter details.
 */
internal object HfcastForecastRepository {
    // Explicit baseline assumptions until receiver noise/SNR settings are configurable.
    private const val REQUIRED_SNR_DB = 10.0
    // The pinned VOACAP engine uses noise-normalized SNR in 1 Hz (dB-Hz),
    // not the SNR inside the receiver filter. Adopt an explicit 6 kHz AM baseline.
    private const val RECEIVER_BANDWIDTH_HZ = 6000.0
    private val bandwidthCorrectionDb = 10.0 * kotlin.math.log10(RECEIVER_BANDWIDTH_HZ)
    // Positive magnitude below 1 W at 3 MHz; negative values are environment indices.
    private const val NOISE_BELOW_ONE_WATT_DB = 150.0

    suspend fun predictActiveEntries(
        entries: List<SenderScheduleEntry>,
        receiverLatitude: Double?,
        receiverLongitude: Double?,
        now: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC),
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> }
    ): HfcastForecastBatch = withContext(Dispatchers.Default) {
        if (receiverLatitude == null || receiverLongitude == null ||
            !receiverLatitude.isFinite() || !receiverLongitude.isFinite() ||
            receiverLatitude !in -90.0..90.0 || receiverLongitude !in -180.0..180.0
        ) {
            return@withContext HfcastForecastBatch(
                emptyList(),
                "Bitte zuerst unter Mehr → Standort einen Maidenhead-QTH oder GPS-Standort speichern."
            )
        }
        if (!NativePropagationEngine.isAvailable) {
            return@withContext HfcastForecastBatch(
                emptyList(),
                "Die native HFcast-Bibliothek ist auf diesem Gerät nicht verfügbar."
            )
        }

        val eligible = entries.asSequence()
            .filter { it.source.equals("AOKI", ignoreCase = true) }
            .filter { it.latitude != null && it.longitude != null }
            .filter { it.powerKw != null && it.powerKw > 0 }
            .filter { it.frequencyKHz in 2000.0..30000.0 }
            .distinctBy { "${it.station}|${it.transmitter}|${it.frequencyKHz}|${it.timeUtc}" }
            .toList()

        if (eligible.isEmpty()) {
            return@withContext HfcastForecastBatch(
                emptyList(),
                "Keine geeignete aktive AOKI-Sendung im Modellbereich 2–30 MHz mit vollständigen Koordinaten und Leistung. AOKI B26 unter Mehr → Sendeplandaten prüfen bzw. aktualisieren."
            )
        }

        val forecasts = mutableListOf<HfcastPathForecast>()
        var rejected = 0
        val currentHourUtc = now.hour
        onProgress(0, eligible.size)
        for ((index, entry) in eligible.withIndex()) {
            currentCoroutineContext().ensureActive()
            val txLat = entry.latitude ?: continue
            val txLon = entry.longitude ?: continue
            val watts = (entry.powerKw ?: 0) * 1000.0
            val frequencyMhz = entry.frequencyKHz / 1000.0
            val request = JSONObject()
                .put("itshfbc", "<embedded>")
                .put("engine", "truecast")
                .put("fromLabel", entry.transmitter.ifBlank { entry.station })
                .put("fromLat", txLat)
                .put("fromLon", txLon)
                .put("toLabel", "Eigener Empfangsstandort")
                .put("toLat", receiverLatitude)
                .put("toLon", receiverLongitude)
                .put("year", now.year)
                .put("month", now.monthValue)
                .put("day", now.dayOfMonth)
                .put("watts", watts)
                .put("bands", JSONArray().put(frequencyMhz))
                .put("requiredSnrDb", REQUIRED_SNR_DB + bandwidthCorrectionDb)
                .put("noiseDbw", NOISE_BELOW_ONE_WATT_DB)

            val response = NativePropagationEngine.predict(request)
            val parsed = response?.let { parseForecast(it, entry) }
            if (parsed == null || parsed.valueAt(currentHourUtc) == null) rejected++ else forecasts += parsed
            if ((index + 1) % 10 == 0 || index == eligible.lastIndex) {
                onProgress(index + 1, eligible.size)
            }
        }
        val topForecasts = forecasts
            .sortedWith(
                compareByDescending<HfcastPathForecast> { it.valueAt(currentHourUtc)?.reliability ?: -1.0 }
                    .thenByDescending { it.valueAt(currentHourUtc)?.snrDb ?: Double.NEGATIVE_INFINITY }
            )
            // Keep the strongest path per frequency, so the five choices are distinct.
            .distinctBy { it.entry.frequencyKHz }
            .take(5)

        val message = when {
            topForecasts.isNotEmpty() ->
                "${topForecasts.size} beste verschiedene Frequenzen für ${currentHourUtc.toString().padStart(2, '0')}:00 UTC " +
                    "aus ${eligible.size} geeigneten AOKI-Sendungen ausgewählt. Sortiert nach Zuverlässigkeit, danach SNR."
            else ->
                "HFcast konnte für die ausgewählten AOKI-Sendungen keine Prognose liefern. " +
                    "Es wurden keine Empfangswerte geschätzt."
        }
        HfcastForecastBatch(topForecasts, message + if (rejected > 0) " ($rejected ohne gültige Modellantwort.)" else "")
    }

    private fun parseForecast(
        response: JSONObject,
        entry: SenderScheduleEntry
    ): HfcastPathForecast? {
        if (response.has("error") || response.optString("engine") != "truecast") return null
        val cells = response.optJSONArray("cells") ?: return null
        val hourly = (0 until cells.length()).mapNotNull { index ->
            val cell = cells.optJSONObject(index) ?: return@mapNotNull null
            val hour = cell.optInt("hour", -1)
            val frequency = cell.optDouble("freqMhz", Double.NaN)
            val reliability = cell.optDouble("reliability", Double.NaN)
            val snr = cell.optDouble("snr", Double.NaN)
            if (hour !in 0..23 || !frequency.isFinite() ||
                kotlin.math.abs(frequency - entry.frequencyKHz / 1000.0) > 0.001 ||
                !reliability.isFinite() || !snr.isFinite()
            ) return@mapNotNull null
            HfcastHourlyValue(hour, reliability.coerceIn(0.0, 1.0), snr - bandwidthCorrectionDb)
        }.distinctBy { it.hourUtc }.sortedBy { it.hourUtc }
        if (hourly.isEmpty()) return null
        return HfcastPathForecast(entry, hourly)
    }
}
