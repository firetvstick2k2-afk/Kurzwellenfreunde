package de.kurzwellenfreunde.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneOffset

internal data class SenderScheduleEntry(
    val frequencyKHz: Double,
    val timeUtc: String,
    val days: String,
    val country: String,
    val station: String,
    val language: String,
    val target: String,
    val transmitter: String
)

internal data class SenderSearchResult(
    val entries: List<SenderScheduleEntry>,
    val message: String,
    val source: String
)

internal object SenderScheduleRepository {
    private const val PREFS = "kurzwellenfreunde_settings"
    private const val CACHE_KEY = "eibi_schedule_raw_b26"
    private const val SOURCE_NAME = "EiBi"

    suspend fun search(context: Context, query: String, offlineOnly: Boolean): SenderSearchResult =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            var raw = prefs.getString(CACHE_KEY, null)
            var sourceMessage = "Lokaler EiBi-Datenbestand"

            if (!offlineOnly) {
                val season = currentSeasonCode()
                val downloaded = download("https://www.eibispace.de/dx/sked-$season.csv")
                if (downloaded != null && downloaded.lineSequence().count() > 100) {
                    raw = downloaded
                    prefs.edit().putString(CACHE_KEY, downloaded).apply()
                    sourceMessage = "EiBi $season · online aktualisiert"
                } else if (raw != null) {
                    sourceMessage = "EiBi · Online-Abruf nicht möglich, lokaler Datenstand"
                } else {
                    return@withContext SenderSearchResult(
                        emptyList(),
                        "EiBi-Sendeplan konnte nicht geladen werden. Bitte später erneut versuchen.",
                        SOURCE_NAME
                    )
                }
            }

            if (raw.isNullOrBlank()) {
                return@withContext SenderSearchResult(
                    emptyList(),
                    "Noch keine lokalen Sendedaten vorhanden. Bitte im Online-Modus einmal aktualisieren.",
                    SOURCE_NAME
                )
            }

            val allEntries = parse(raw)
            val normalized = query.trim().replace(',', '.')
            val numeric = normalized.toDoubleOrNull()
            val matches = if (normalized.isBlank()) {
                emptyList()
            } else if (numeric != null) {
                allEntries.filter { kotlin.math.abs(it.frequencyKHz - numeric) <= 2.5 }
            } else {
                allEntries.filter {
                    it.station.contains(normalized, ignoreCase = true) ||
                        it.country.contains(normalized, ignoreCase = true) ||
                        it.language.contains(normalized, ignoreCase = true) ||
                        it.target.contains(normalized, ignoreCase = true)
                }
            }.take(100)

            SenderSearchResult(
                matches,
                if (matches.isEmpty()) "Keine passenden Sendungen gefunden." else "${matches.size} Treffer · Zeiten in UTC",
                sourceMessage
            )
        }

    private fun download(address: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 20000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Kurzwellenfreunde-Android/0.1")
                setRequestProperty("Accept", "text/csv,text/plain,*/*")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun parse(raw: String): List<SenderScheduleEntry> = raw.lineSequence()
        .mapNotNull { line ->
            val fields = line.trim().split(';')
            if (fields.size < 8) return@mapNotNull null
            val frequency = fields[0].trim().toDoubleOrNull() ?: return@mapNotNull null
            if (frequency !in 100.0..30000.0) return@mapNotNull null
            SenderScheduleEntry(
                frequencyKHz = frequency,
                timeUtc = fields[1].trim(),
                days = fields[2].trim(),
                country = fields[3].trim(),
                station = fields[4].trim(),
                language = fields[5].trim(),
                target = fields[6].trim(),
                transmitter = fields[7].trim()
            )
        }.toList()

    private fun currentSeasonCode(): String {
        val today = LocalDate.now(ZoneOffset.UTC)
        val year = today.year % 100
        val marchLastSunday = LocalDate.of(today.year, 3, 31)
            .minusDays((LocalDate.of(today.year, 3, 31).dayOfWeek.value % 7).toLong())
        val octoberLastSunday = LocalDate.of(today.year, 10, 31)
            .minusDays((LocalDate.of(today.year, 10, 31).dayOfWeek.value % 7).toLong())
        val season = if (today >= marchLastSunday && today < octoberLastSunday) "a" else "b"
        val seasonYear = if (season == "b" && today < marchLastSunday) (year + 99) % 100 else year
        return season + seasonYear.toString().padStart(2, '0')
    }
}
