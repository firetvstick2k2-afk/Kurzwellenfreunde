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
    val transmitter: String,
    val remarks: String = "",
    val persistence: String = "",
    val source: String = "EiBi"
)

internal data class SenderSearchResult(
    val entries: List<SenderScheduleEntry>,
    val message: String,
    val source: String,
    val totalEntries: Int = 0
)

internal object SenderScheduleRepository {
    private const val PREFS = "kurzwellenfreunde_settings"
    private const val SOURCE_NAME = "EiBi"

    private fun cacheKey(season: String) = "schedule_eibi_$season"

    suspend fun search(context: Context, query: String, offlineOnly: Boolean, bandMeters: String = "Alle", languageFilter: String = ""): SenderSearchResult =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val season = currentSeasonCode()
            val cacheKey = cacheKey(season)
            var raw = prefs.getString(cacheKey, null)
            var sourceMessage = "Lokaler EiBi-Datenbestand ($season)"

            if (!offlineOnly) {
                val downloaded = download("https://www.eibispace.de/dx/sked-$season.csv")
                if (downloaded != null && downloaded.lineSequence().count() > 100) {
                    raw = downloaded
                    prefs.edit().putString(cacheKey, downloaded).apply()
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
            if (allEntries.size < 100) {
                return@withContext SenderSearchResult(emptyList(),
                    "Der EiBi-Datensatz enthält zu wenige gültige Einträge (${allEntries.size}).",
                    sourceMessage, allEntries.size)
            }
            val normalized = query.trim().replace(',', '.')
            val numeric = normalized.toDoubleOrNull()
            val onAirNow = normalized.isBlank()
            val matches = allEntries.asSequence()
                .filter { bandMeters == "Alle" || bandFor(it.frequencyKHz) == bandMeters }
                .filter { languageFilter.isBlank() || it.language.equals(languageFilter, true) }
                .filter { entry ->
                    if (onAirNow) isCurrentlyOnAir(entry)
                    else if (numeric != null) kotlin.math.abs(entry.frequencyKHz - numeric) <= 2.5
                    else entry.station.contains(normalized, true) || entry.country.contains(normalized, true) ||
                        entry.language.contains(normalized, true) || entry.target.contains(normalized, true) ||
                        entry.transmitter.contains(normalized, true) || entry.remarks.contains(normalized, true)
                }
                .sortedBy { it.frequencyKHz }.take(250).toList()
            SenderSearchResult(matches,
                if (matches.isEmpty()) {
                    if (onAirNow) "Laut EiBi-Sendeplan ist gerade keine Sendung in dieser Auswahl aktiv." else "Keine passenden Sendungen gefunden."
                } else if (onAirNow) "${matches.size} aktuell geplante Sendungen · Zeiten in UTC"
                else "${matches.size} Treffer · Zeiten in UTC",
                "$sourceMessage · ${allEntries.size} Sendungen im Datensatz", allEntries.size)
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
            val fields = line.trim().removePrefix("\uFEFF").split(';')
            if (fields.size < 11) return@mapNotNull null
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
                transmitter = fields[7].trim(),
                persistence = fields[8].trim(),
                remarks = listOf(fields.getOrNull(9), fields.getOrNull(10)).filterNotNull().joinToString(" ").trim(),
                source = "EiBi"
            )
        }.toList()


    private fun bandFor(frequencyKHz: Double): String {
        val ranges = listOf(
            "120m" to (2300.0..2495.0), "90m" to (3200.0..3400.0),
            "75m" to (3900.0..4000.0), "60m" to (4700.0..5100.0),
            "49m" to (5900.0..6200.0), "41m" to (7200.0..7600.0),
            "31m" to (9400.0..9900.0), "25m" to (11600.0..12100.0),
            "22m" to (13570.0..13870.0), "19m" to (15000.0..15830.0),
            "16m" to (17480.0..17900.0), "15m" to (18900.0..19020.0),
            "13m" to (21450.0..21850.0), "11m" to (25600.0..26100.0)
        )
        return ranges.firstOrNull { frequencyKHz in it.second }?.first ?: "Andere"
    }

    private fun isCurrentlyOnAir(entry: SenderScheduleEntry): Boolean {
        val now = java.time.LocalTime.now(ZoneOffset.UTC)
        val range = entry.timeUtc.trim()
        if (range.length < 9 || range[4] != '-') return false
        val start = runCatching { java.time.LocalTime.of(range.substring(0, 2).toInt(), range.substring(2, 4).toInt()) }.getOrNull() ?: return false
        val end = runCatching { java.time.LocalTime.of(range.substring(5, 7).toInt(), range.substring(7, 9).toInt()) }.getOrNull() ?: return false
        val wrapsMidnight = !end.isAfter(start)
        val timeMatches = if (wrapsMidnight) !now.isBefore(start) || now.isBefore(end) else !now.isBefore(start) && now.isBefore(end)
        if (!timeMatches) return false

        val dayText = entry.days.trim()
        if (dayText.isBlank() || dayText == "-") return true
        val today = java.time.LocalDate.now(ZoneOffset.UTC).dayOfWeek
        val dayNumber = today.value.toString()
        val dayName = when (today) {
            java.time.DayOfWeek.MONDAY -> "Mo"
            java.time.DayOfWeek.TUESDAY -> "Di"
            java.time.DayOfWeek.WEDNESDAY -> "Mi"
            java.time.DayOfWeek.THURSDAY -> "Do"
            java.time.DayOfWeek.FRIDAY -> "Fr"
            java.time.DayOfWeek.SATURDAY -> "Sa"
            java.time.DayOfWeek.SUNDAY -> "So"
        }
        val dayMatches = dayText.contains(dayNumber) || dayText.split(',', ' ').any { it.equals(dayName, true) }
        if (dayMatches) return true
        if (wrapsMidnight && now.isBefore(end)) {
            val yesterday = today.minus(1).value.toString()
            val yesterdayName = when (today.minus(1)) {
                java.time.DayOfWeek.MONDAY -> "Mo"
                java.time.DayOfWeek.TUESDAY -> "Di"
                java.time.DayOfWeek.WEDNESDAY -> "Mi"
                java.time.DayOfWeek.THURSDAY -> "Do"
                java.time.DayOfWeek.FRIDAY -> "Fr"
                java.time.DayOfWeek.SATURDAY -> "Sa"
                java.time.DayOfWeek.SUNDAY -> "So"
            }
            return dayText.contains(yesterday) || dayText.split(',', ' ').any { it.equals(yesterdayName, true) }
        }
        return false
    }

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
