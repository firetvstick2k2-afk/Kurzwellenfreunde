package de.kurzwellenfreunde.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale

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
    private const val MAX_PATHS_PER_REFRESH = 5

    // Explicit baseline assumptions until receiver noise/SNR settings are configurable.
    private const val REQUIRED_SNR_DB = 10.0
    private const val NOISE_DBW = -150.0

    suspend fun predictActiveEntries(
        entries: List<SenderScheduleEntry>,
        receiverLatitude: Double?,
        receiverLongitude: Double?,
        now: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC)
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
            .filter { it.frequencyKHz in 100.0..30000.0 }
            .distinctBy { "${it.station}|${it.transmitter}|${it.frequencyKHz}|${it.timeUtc}" }
            .take(MAX_PATHS_PER_REFRESH)
            .toList()

        if (eligible.isEmpty()) {
            return@withContext HfcastForecastBatch(
                emptyList(),
                "Für die aktuell geplanten Sendungen liegen noch keine vollständigen AOKI-Senderkoordinaten und Leistungsangaben vor. AOKI B26 herunterladen bzw. aktualisieren."
            )
        }

        val forecasts = mutableListOf<HfcastPathForecast>()
        var rejected = 0
        for (entry in eligible) {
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
                .put("requiredSnrDb", REQUIRED_SNR_DB)
                .put("noiseDbw", NOISE_DBW)

            val response = NativePropagationEngine.predict(request)
            val parsed = response?.let { parseForecast(it, entry) }
            if (parsed == null) rejected++ else forecasts += parsed
        }

        val message = when {
            forecasts.isNotEmpty() ->
                "${forecasts.size} echte Truecast-Pfadprognose(n) berechnet. " +
                    "Weitere geeignete Sender werden bei der nächsten Aktualisierung berücksichtigt."
            else ->
                "HFcast konnte für die ausgewählten AOKI-Sendungen keine Prognose liefern. " +
                    "Es wurden keine Empfangswerte geschätzt."
        }
        HfcastForecastBatch(forecasts, message + if (rejected > 0) " ($rejected ohne gültige Modellantwort.)" else "")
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
            HfcastHourlyValue(hour, reliability.coerceIn(0.0, 1.0), snr)
        }.distinctBy { it.hourUtc }.sortedBy { it.hourUtc }
        if (hourly.isEmpty()) return null
        return HfcastPathForecast(entry, hourly)
    }
}
