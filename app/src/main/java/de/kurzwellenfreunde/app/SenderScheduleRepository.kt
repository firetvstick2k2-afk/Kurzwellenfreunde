package de.kurzwellenfreunde.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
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
    val source: String = "EiBi",
    val powerKw: Int? = null,
    val azimuthDegrees: Double? = null,
    val startDate: String = "",
    val stopDate: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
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
    private const val HFCC_PREF_KEY = "schedule_hfcc_b26"
    private const val AOKI_PREF_KEY = "schedule_aoki_b26"
    private const val AOKI_B26_URL = "https://www1.m2.mediacat.ne.jp/binews/us/xz/xzb26.zip"

    private fun cacheKey(season: String) = "schedule_eibi_$season"

    internal data class DownloadReport(
        val success: Boolean,
        val message: String,
        val entries: Int = 0
    )

    private val eibiLock = Mutex()
    private val hfccLock = Mutex()
    private val aokiLock = Mutex()
    private val lastAttempts = mutableMapOf<String, Instant>()

    // Both startup and on-screen refreshes use the same source locks and timestamps.
    private suspend fun refreshCached(context: Context, key: String, lock: Mutex, force: Boolean,
        maxAgeSeconds: Long, cachePresent: () -> Boolean, download: suspend () -> DownloadReport): DownloadReport {
        val requestedAt = Instant.now()
        return lock.withLock {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val last = prefs.getString("${key}_last_success", null)?.let { runCatching { Instant.parse(it) }.getOrNull() }
            val now = Instant.now()
            if (prefs.getBoolean("offline_mode", false)) return@withLock DownloadReport(false, "Offline-Modus · kein Internetabruf.")
            if (cachePresent() && ((!force && RefreshAge.isFresh(last, now, maxAgeSeconds)) ||
                    (last != null && !last.isBefore(requestedAt)))) {
                return@withLock DownloadReport(true, "Gespeicherter Datenstand · $last", prefs.getInt("${key}_last_count", 0))
            }
            if (!force && synchronized(lastAttempts) { RefreshAge.isFresh(lastAttempts[key], now, 300) }) {
                return@withLock DownloadReport(false, "Abruf vor kurzem versucht · gespeicherter Stand bleibt erhalten.")
            }
            synchronized(lastAttempts) { lastAttempts[key] = now }
            download()
        }
    }

    suspend fun downloadEiBi(context: Context, force: Boolean = true): DownloadReport =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            refreshCached(context, "eibi", eibiLock, force, 86400,
                { !prefs.getString(cacheKey(currentSeasonCode()), null).isNullOrBlank() &&
                    prefs.getString("eibi_last_season", null) == currentSeasonCode() }) { downloadEiBiOnline(context) }
        }

    internal suspend fun refreshHfcc(context: Context, force: Boolean = true): DownloadReport =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            refreshCached(context, "hfcc", hfccLock, force, 21600,
                { !prefs.getString(HFCC_PREF_KEY, null).isNullOrBlank() }) { refreshHfccOnline(context) }
        }

    internal suspend fun refreshAoki(context: Context, force: Boolean = true): DownloadReport =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            refreshCached(context, "aoki", aokiLock, force, 86400,
                { !prefs.getString(AOKI_PREF_KEY, null).isNullOrBlank() }) { refreshAokiOnline(context) }
        }

    private suspend fun downloadEiBiOnline(context: Context): DownloadReport = withContext(Dispatchers.IO) {
        val season = currentSeasonCode()
        // Same original plain-text schedule used by ATS Mini; the seasonal CSV
        // endpoint has a different format and its TLS chain currently fails.
        val address = "http://eibispace.de/dx/eibi.txt"
        val attempt = downloadDetailed(address)
        val body = attempt.first
            ?: return@withContext DownloadReport(false, "EiBi-Download fehlgeschlagen: ${attempt.second}")
        val parsed = parseEiBiText(body)
        if (parsed.size < 100) {
            return@withContext DownloadReport(false,
                "EiBi-Datei geladen, aber nur ${parsed.size} gültige Sendungen erkannt. Der bisherige Datenbestand bleibt erhalten.")
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(cacheKey(season), body)
            .putString("eibi_last_success", java.time.Instant.now().toString())
            .putInt("eibi_last_count", parsed.size)
            .putString("eibi_last_season", season)
            .apply()
        DownloadReport(true, "EiBi-Originaldaten erfolgreich gespeichert.", parsed.size)
    }

    private suspend fun refreshHfccOnline(context: Context): DownloadReport = withContext(Dispatchers.IO) {
        val address = "https://new.hfcc.org/data/b26/b26allx2.zip"
        val attempt = downloadHfccZip(address)
        val raw = attempt.first
        if (raw == null) return@withContext DownloadReport(false, "HFCC-Download fehlgeschlagen: ${attempt.second}")
        val count = HfccScheduleParser.parse(raw).entries.size
        if (count < 100) return@withContext DownloadReport(false, "HFCC-Datei geladen, aber nur $count gültige Sendungen erkannt.")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(HFCC_PREF_KEY, raw)
            .putString("hfcc_last_success", java.time.Instant.now().toString())
            .putInt("hfcc_last_count", count)
            .apply()
        DownloadReport(true, "HFCC B26 erfolgreich gespeichert.", count)
    }


    private suspend fun refreshAokiOnline(context: Context): DownloadReport = withContext(Dispatchers.IO) {
        val attempt = downloadAokiZip(AOKI_B26_URL)
        val raw = attempt.first
            ?: return@withContext DownloadReport(false, "AOKI-B26-Download fehlgeschlagen: ${attempt.second}")
        val report = AokiScheduleParser.parse(raw)
        if (report.entries.size < 100) {
            return@withContext DownloadReport(false,
                "AOKI-Datei geladen, aber nur ${report.entries.size} gültige Sendungen erkannt. Der bisherige Datenbestand bleibt erhalten.")
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(AOKI_PREF_KEY, raw)
            .putString("aoki_last_success", java.time.Instant.now().toString())
            .putInt("aoki_last_count", report.entries.size)
            .putString("aoki_last_title", report.title)
            .apply()
        DownloadReport(true, "AOKI B26 erfolgreich geprüft und gespeichert.", report.entries.size)
    }

    internal fun aokiDownloadStatus(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val timestamp = prefs.getString("aoki_last_success", null)
        val count = prefs.getInt("aoki_last_count", 0)
        val title = prefs.getString("aoki_last_title", null).orEmpty()
        return if (timestamp == null) "AOKI B26 noch nicht heruntergeladen."
        else "Letzter Download: $timestamp · $count Einträge · $title"
    }

    private fun downloadAokiZip(address: String): Pair<String?, String> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Kurzwellenfreunde-Android/0.1")
                setRequestProperty("Accept", "application/zip,application/octet-stream,*/*")
            }
            val status = connection.responseCode
            if (status !in 200..299) return null to "HTTP $status"
            var bestText: String? = null
            var bestCount = 0
            ZipInputStream(connection.inputStream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory && entry.name.endsWith(".txt", true)) {
                        val bytes = zip.readBytes()
                        if (bytes.isNotEmpty()) {
                            val candidate = String(bytes, Charsets.ISO_8859_1)
                            val parsed = AokiScheduleParser.parse(candidate)
                            if (parsed.entries.size > bestCount) {
                                bestCount = parsed.entries.size
                                bestText = candidate
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            if (bestText == null) null to "ZIP enthält keine erkennbare AOKI-Sendetabelle."
            else bestText to "HTTP $status · $bestCount AOKI-Sendungen erkannt"
        } catch (error: Exception) {
            null to "${error.javaClass.simpleName}: ${error.message ?: "keine Details"}"
        } finally {
            connection?.disconnect()
        }
    }

    internal fun cachedAokiEntries(context: Context): List<SenderScheduleEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(AOKI_PREF_KEY, null)
        return if (raw.isNullOrBlank()) emptyList() else AokiScheduleParser.parse(raw).entries
    }

    internal fun hfccDownloadStatus(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val timestamp = prefs.getString("hfcc_last_success", null)
        val count = prefs.getInt("hfcc_last_count", 0)
        return if (timestamp == null) "HFCC B26 noch nicht heruntergeladen."
        else "Letzter HFCC-Download: $timestamp · $count Sendungen"
    }

    private fun downloadHfccZip(address: String): Pair<String?, String> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 45000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Kurzwellenfreunde-Android/0.1")
                setRequestProperty("Accept", "application/zip,application/octet-stream,*/*")
            }
            val status = connection.responseCode
            if (status !in 200..299) return null to "HTTP $status"
            var bestText: String? = null
            var bestCount = 0
            ZipInputStream(connection.inputStream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory && entry.size != 0L && entry.name.substringAfterLast('/').isNotBlank()) {
                        val bytes = zip.readBytes()
                        if (bytes.isNotEmpty()) {
                            val candidate = String(bytes, Charsets.ISO_8859_1)
                            val count = HfccScheduleParser.parse(candidate).entries.size
                            if (count > bestCount) {
                                bestCount = count
                                bestText = candidate
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            if (bestText == null) null to "ZIP enthält keine lesbare HFCC-Sendetabelle."
            else bestText to "HTTP $status · $bestCount Sendungen erkannt"
        } catch (error: Exception) {
            null to "${error.javaClass.simpleName}: ${error.message ?: "keine Details"}"
        } finally {
            connection?.disconnect()
        }
    }

    internal fun eiBiDownloadStatus(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val timestamp = prefs.getString("eibi_last_success", null)
        val count = prefs.getInt("eibi_last_count", 0)
        val season = prefs.getString("eibi_last_season", null)
        return if (timestamp == null) "Noch kein erfolgreicher EiBi-Download gespeichert."
        else "Letzter Download: $timestamp · Saison $season · $count Einträge"
    }

    suspend fun search(context: Context, query: String, offlineOnly: Boolean, bandMeters: String = "Alle", languageFilter: String = "", limitResults: Boolean = true, forceRefresh: Boolean = false, preferLiveCache: Boolean = false): SenderSearchResult =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val season = currentSeasonCode()
            val normalized = query.trim().replace(',', '.')
            val numeric = normalized.toDoubleOrNull()
            val onAirNow = normalized.isBlank()

            val entries: List<SenderScheduleEntry>
            val sourceMessage: String
            if (offlineOnly && !preferLiveCache) {
                val raw = prefs.getString(cacheKey(season), null)
                if (raw.isNullOrBlank()) {
                    return@withContext SenderSearchResult(emptyList(),
                        "Kein lokaler EiBi-Datenbestand vorhanden. Bitte unter Mehr → Sendeplandaten herunterladen.",
                        "EiBi")
                }
                entries = parse(raw)
                sourceMessage = "Offline · EiBi $season"
            } else {
                // A failed refresh must never replace a validated local schedule.
                val attempt = if (!offlineOnly) refreshHfcc(context, force = forceRefresh) else null
                val hfccEntries = prefs.getString(HFCC_PREF_KEY, null)
                    ?.let { HfccScheduleParser.parse(it).entries }.orEmpty()
                val aokiEntries = prefs.getString(AOKI_PREF_KEY, null)
                    ?.let { AokiScheduleParser.parse(it).entries }.orEmpty()
                val combined = (aokiEntries + hfccEntries).distinctBy {
                    "${it.frequencyKHz}|${it.timeUtc}|${it.station.lowercase()}|${it.transmitter.lowercase()}"
                }
                val eibi = if (combined.isEmpty()) prefs.getString(cacheKey(season), null)?.let { parse(it) }.orEmpty() else emptyList()
                entries = combined.ifEmpty { eibi }
                if (entries.isEmpty()) return@withContext SenderSearchResult(emptyList(),
                    "Kein Sendeplan verfügbar. ${attempt?.message.orEmpty()}", "Sendeplan")
                val names = listOfNotNull("AOKI B26".takeIf { aokiEntries.isNotEmpty() },
                    "HFCC B26".takeIf { hfccEntries.isNotEmpty() }, "EiBi $season".takeIf { eibi.isNotEmpty() })
                sourceMessage = names.joinToString(" + ") + " · " +
                    (if (offlineOnly) "Offline · lokaler Cache" else attempt?.message.orEmpty()) +
                    listOf("aoki" to aokiEntries.isNotEmpty(), "hfcc" to hfccEntries.isNotEmpty(), "eibi" to eibi.isNotEmpty())
                        .filter { it.second }.joinToString("") { (key, _) ->
                            prefs.getString("${key}_last_success", null)?.let { " · ${key.uppercase()}: $it" }.orEmpty()
                        }
            }

            val matches = entries.asSequence()
                .filter { bandMeters == "Alle" || bandFor(it.frequencyKHz) == bandMeters }
                .filter { languageFilter.isBlank() || it.language.equals(languageFilter, true) }
                .filter { entry ->
                    if (onAirNow) isCurrentlyOnAir(entry)
                    else if (numeric != null) kotlin.math.abs(entry.frequencyKHz - numeric) <= 2.5
                    else entry.station.contains(normalized, true) || entry.country.contains(normalized, true) ||
                        entry.language.contains(normalized, true) || entry.target.contains(normalized, true) ||
                        entry.transmitter.contains(normalized, true) || entry.remarks.contains(normalized, true)
                }
                .sortedBy { it.frequencyKHz }
                .let { sorted -> if (limitResults) sorted.take(250) else sorted }
                .toList()
            SenderSearchResult(matches,
                if (matches.isEmpty()) {
                    if (onAirNow) "Laut $sourceMessage ist gerade keine Sendung in dieser Auswahl geplant." else "Keine passenden Sendungen gefunden."
                } else if (onAirNow) "${matches.size} aktuell geplante Sendungen · Zeiten in UTC"
                else "${matches.size} Treffer · Zeiten in UTC",
                "$sourceMessage · ${entries.size} Sendungen im Datensatz", entries.size)
        }

    internal enum class ReminderAvailability { PRESENT, CHANGED, UNKNOWN }
    internal suspend fun reminderAvailability(context: Context, rule: ReminderRule): ReminderAvailability =
        withContext(Dispatchers.IO) {
            val prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
            val rows=try {
                when(rule.source) {
                    "AOKI" -> prefs.getString(AOKI_PREF_KEY,null)?.let{AokiScheduleParser.parse(it).entries}
                    "HFCC" -> prefs.getString(HFCC_PREF_KEY,null)?.let{HfccScheduleParser.parse(it).entries}
                    "EiBi" -> prefs.getString(cacheKey(currentSeasonCode()),null)?.let{parse(it)}
                    else -> null
                }
            } catch (_:Exception){null}
            if(rows==null||rows.size<100)return@withContext ReminderAvailability.UNKNOWN
            if(rows.any{e->e.station==rule.station&&e.frequencyKHz==rule.frequencyKHz&&e.timeUtc==rule.timeUtc&&
                    SenderReminderMath.days(e.days)==SenderReminderMath.days(rule.days)&&e.transmitter==rule.transmitter&&
                    e.language==rule.language&&e.startDate==rule.startDate&&e.stopDate==rule.stopDate})
                ReminderAvailability.PRESENT else ReminderAvailability.CHANGED
        }

    private fun downloadDetailed(address: String): Pair<String?, String> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Kurzwellenfreunde/0.1")
                setRequestProperty("Accept", "text/csv,text/plain,*/*")
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val detail = runCatching { connection.errorStream?.bufferedReader()?.use { it.readText().take(240) } }.getOrNull()
                null to "HTTP $status${if (detail.isNullOrBlank()) "" else " · $detail"}"
            } else {
                val body = connection.inputStream.use { input -> String(input.readBytes(), Charsets.ISO_8859_1) }
                body to "HTTP $status"
            }
        } catch (error: Exception) {
            null to "${error.javaClass.simpleName}: ${error.message ?: "keine Details"}"
        } finally {
            connection?.disconnect()
        }
    }

    private fun parse(raw: String): List<SenderScheduleEntry> {
        // Keep compatibility with any previously cached seasonal CSV file.
        val firstDataLine = raw.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return if (firstDataLine.contains(';')) parseCsv(raw) else parseEiBiText(raw)
    }

    private fun parseCsv(raw: String): List<SenderScheduleEntry> = raw.lineSequence()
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

    /**
     * Parses EiBi's original fixed-width eibi.txt layout exactly like ATS Mini:
     * frequency: 14 chars, UTC time: 9 chars, ignored metadata: 11 chars,
     * station name: 24 chars. ATS Mini uses these same column boundaries.
     */
    internal fun parseEiBiText(raw: String): List<SenderScheduleEntry> = raw.lineSequence()
        .mapNotNull { sourceLine ->
            val line = sourceLine.removePrefix("\uFEFF").trimEnd('\r', ' ', '\t')
            if (line.length < 58 || line.isBlank()) return@mapNotNull null
            val frequency = line.substring(0, 14).trim().toDoubleOrNull()
                ?: return@mapNotNull null
            if (frequency !in 100.0..30000.0) return@mapNotNull null

            val time = line.substring(14, 23).trim()
            if (!time.matches(Regex("\\d{4}-\\d{4}"))) return@mapNotNull null
            val startHour = time.substring(0, 2).toIntOrNull() ?: return@mapNotNull null
            val startMinute = time.substring(2, 4).toIntOrNull() ?: return@mapNotNull null
            val endHour = time.substring(5, 7).toIntOrNull() ?: return@mapNotNull null
            val endMinute = time.substring(7, 9).toIntOrNull() ?: return@mapNotNull null
            if (startHour !in 0..24 || endHour !in 0..24 ||
                startMinute !in 0..59 || endMinute !in 0..59 ||
                (startHour == 24 && startMinute != 0) || (endHour == 24 && endMinute != 0)
            ) return@mapNotNull null

            val station = line.substring(34, 58).trim()
            if (station.isBlank() || station.contains("Jammer", ignoreCase = true)) return@mapNotNull null
            SenderScheduleEntry(
                frequencyKHz = frequency,
                timeUtc = time,
                days = "",
                country = "",
                station = station,
                language = "",
                target = "",
                transmitter = "",
                remarks = line.substring(58).trim(),
                source = "EiBi"
            )
        }.toList()


    private fun bandFor(frequencyKHz: Double): String =
        ScheduleFrequencyBands.broadcastName(frequencyKHz)

    private fun isCurrentlyOnAir(entry: SenderScheduleEntry): Boolean {
        val now = java.time.LocalTime.now(ZoneOffset.UTC)
        val range = entry.timeUtc.trim()
        if (range.length < 9 || range[4] != '-') return false
        fun parseUtcTime(value: String): java.time.LocalTime? {
            if (value == "2400") return java.time.LocalTime.MIDNIGHT
            val hour = value.take(2).toIntOrNull() ?: return null
            val minute = value.drop(2).take(2).toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return java.time.LocalTime.of(hour, minute)
        }
        val start = parseUtcTime(range.substring(0, 4)) ?: return false
        val end = parseUtcTime(range.substring(5, 9)) ?: return false
        val fullDay = range.substring(0, 4) == "0000" && range.substring(5, 9) == "2400"
        val wrapsMidnight = !end.isAfter(start) && !fullDay
        val timeMatches = when {
            fullDay -> true
            wrapsMidnight -> !now.isBefore(start) || now.isBefore(end)
            else -> !now.isBefore(start) && now.isBefore(end)
        }
        if (!timeMatches) return false

        val dayText = entry.days.trim()
        if (dayText.isBlank() || dayText == "-") return true

        // For a broadcast continuing past midnight, the schedule day is the
        // day on which its start time occurred, not the current UTC day.
        val scheduleDay = if (wrapsMidnight && now.isBefore(end)) {
            java.time.LocalDate.now(ZoneOffset.UTC).minusDays(1).dayOfWeek
        } else {
            java.time.LocalDate.now(ZoneOffset.UTC).dayOfWeek
        }
        val dayName = when (scheduleDay) {
            java.time.DayOfWeek.MONDAY -> "Mo"
            java.time.DayOfWeek.TUESDAY -> "Di"
            java.time.DayOfWeek.WEDNESDAY -> "Mi"
            java.time.DayOfWeek.THURSDAY -> "Do"
            java.time.DayOfWeek.FRIDAY -> "Fr"
            java.time.DayOfWeek.SATURDAY -> "Sa"
            java.time.DayOfWeek.SUNDAY -> "So"
        }
        val dayNumber = scheduleDay.value.toString()
        val numericDays = dayText.filter { it in '1'..'7' }.toSet()
        return dayNumber.first() in numericDays ||
            dayText.split(',', ' ', ';', '-').any { it.equals(dayName, true) }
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
