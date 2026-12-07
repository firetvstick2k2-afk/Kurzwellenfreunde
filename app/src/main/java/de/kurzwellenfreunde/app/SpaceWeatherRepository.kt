package de.kurzwellenfreunde.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant

/**
 * Reads public NOAA SWPC space-weather products.
 * These are global propagation inputs, not a path-specific reception prediction.
 */
internal data class SpaceWeatherSnapshot(
    val solarFlux: Int?,
    val solarFluxTime: String?,
    val kp: Double?,
    val kpTime: String?,
    val stale: Boolean,
    val message: String
)

internal object SpaceWeatherRepository {
    private const val SOLAR_FLUX_URL =
        "https://services.swpc.noaa.gov/products/10cm-flux-30-day.json"
    private const val KP_URL =
        "https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json"

    suspend fun refresh(): SpaceWeatherSnapshot = withContext(Dispatchers.IO) {
        try {
            val fluxRows = JSONArray(download(SOLAR_FLUX_URL))
            val kpRows = JSONArray(download(KP_URL))
            val flux = latestNumeric(fluxRows, "flux")
            val kp = latestNumeric(kpRows, "Kp")
            if (flux == null || kp == null) {
                return@withContext SpaceWeatherSnapshot(null, null, null, null, true,
                    "NOAA-Daten sind momentan unvollständig.")
            }
            val fluxAge = ageHours(flux.second)
            val kpAge = ageHours(kp.second)
            val stale = fluxAge == null || kpAge == null || fluxAge > 48 || kpAge > 6
            SpaceWeatherSnapshot(
                solarFlux = flux.first.toInt(),
                solarFluxTime = flux.second,
                kp = kp.first,
                kpTime = kp.second,
                stale = stale,
                message = if (stale) "NOAA-Daten vorhanden, aber nicht mehr aktuell."
                    else "Aktuelle globale Weltraumwetterdaten von NOAA SWPC."
            )
        } catch (error: Exception) {
            SpaceWeatherSnapshot(null, null, null, null, true,
                "Weltraumwetterdaten nicht erreichbar: ${error.message ?: "Verbindung prüfen"}.")
        }
    }

    private fun latestNumeric(rows: JSONArray, key: String): Pair<Double, String>? {
        for (index in rows.length() - 1 downTo 0) {
            val row = rows.optJSONObject(index) ?: continue
            val value = row.optDouble(key, Double.NaN)
            val time = row.optString("time_tag", "")
            if (value.isFinite() && time.isNotBlank()) return value to time
        }
        return null
    }

    private fun ageHours(timestamp: String): Double? = runCatching {
        Duration.between(Instant.parse(timestamp + if (timestamp.endsWith("Z")) "" else "Z"), Instant.now())
            .toMinutes().toDouble() / 60.0
    }.getOrNull()

    private fun download(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Kurzwellenfreunde-Android/0.1")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
