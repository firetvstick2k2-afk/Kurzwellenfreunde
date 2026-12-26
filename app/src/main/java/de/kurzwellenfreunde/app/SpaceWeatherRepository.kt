package de.kurzwellenfreunde.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private val lock = Mutex()
    private var lastAttempt: Instant? = null

    suspend fun refresh(context: Context, offline: Boolean = false, force: Boolean = false): SpaceWeatherSnapshot =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val prefs = context.getSharedPreferences("space_weather_cache", Context.MODE_PRIVATE)
                val now = Instant.now()
                val saved = prefs.getLong("fetched_at", 0).takeIf { it > 0 }?.let { Instant.ofEpochSecond(it) }
                fun cached(note: String): SpaceWeatherSnapshot {
                    if (!RefreshAge.isFresh(saved, now, 172800)) return SpaceWeatherSnapshot(null,null,null,null,true,
                        "$note · keine brauchbaren gespeicherten Daten verfügbar")
                    val flux = prefs.getString("flux", null)?.toIntOrNull()
                    val fluxTime = prefs.getString("flux_time", null)
                    val kp = prefs.getString("kp", null)?.toDoubleOrNull()
                    val kpTime = prefs.getString("kp_time", null)
                    val stale = fluxTime?.let { time -> ageHours(time)?.let { it in 0.0..48.0 } } != true ||
                        kpTime?.let { time -> ageHours(time)?.let { it in 0.0..6.0 } } != true
                    return SpaceWeatherSnapshot(flux,fluxTime,kp,kpTime,stale,
                        "$note · Abruf: $saved" + if (stale) " · Daten veraltet." else "")
                }
                if (offline || context.getSharedPreferences("kurzwellenfreunde_settings", Context.MODE_PRIVATE)
                        .getBoolean("offline_mode", false)) return@withLock cached("Offline · gespeicherter Stand")
                if (!force && RefreshAge.isFresh(saved, now, 900)) return@withLock cached("Zwischengespeichert")
                if (!force && RefreshAge.isFresh(lastAttempt, now, 300)) return@withLock cached("Letzter Abruf vor kurzem versucht")
                lastAttempt = now
                try {
                    val flux = latestNumeric(JSONArray(download(SOLAR_FLUX_URL)), "flux")
                    if (context.getSharedPreferences("kurzwellenfreunde_settings", Context.MODE_PRIVATE).getBoolean("offline_mode", false)) return@withLock cached("Offline · gespeicherter Stand")
                    val kp = latestNumeric(JSONArray(download(KP_URL)), "Kp")
                    if (flux == null || kp == null) return@withLock cached("NOAA-Daten momentan unvollständig")
                    val fluxAge = ageHours(flux.second)
                    val kpAge = ageHours(kp.second)
                    val stale = fluxAge == null || kpAge == null || fluxAge !in 0.0..48.0 || kpAge !in 0.0..6.0
                    if (stale && saved != null && !cached("Cache").stale) return@withLock cached("NOAA-Quelle älter als gespeicherte Daten")
                    prefs.edit().putString("flux", flux.first.toInt().toString()).putString("flux_time", flux.second)
                        .putString("kp", kp.first.toString()).putString("kp_time", kp.second)
                        .putLong("fetched_at", now.epochSecond).apply()
                    SpaceWeatherSnapshot(flux.first.toInt(),flux.second,kp.first,kp.second,stale,
                        if (stale) "NOAA-Daten vorhanden, aber nicht mehr aktuell." else "Aktuelle globale Weltraumwetterdaten von NOAA SWPC.")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    cached("NOAA-Abruf fehlgeschlagen")
                }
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
        Duration.between(Instant.parse(timestamp.replace(' ', 'T') + if (timestamp.endsWith("Z")) "" else "Z"), Instant.now())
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
