package de.kurzwellenfreunde.app

/**
 * Parser for the HFCC / ITU Article 12 fixed-width requirement format.
 *
 * Positions are 1-based and inclusive, as defined by the ITU file-format
 * specification. This parser reads only the operational requirement line;
 * reference codes are retained as codes and are never guessed into names.
 */
internal object HfccScheduleParser {
    internal data class ParseReport(
        val entries: List<SenderScheduleEntry>,
        val ignoredLines: Int,
        val headerSeen: Boolean
    )

    fun parse(text: String): ParseReport {
        var headerSeen = false
        var ignored = 0
        val entries = mutableListOf<SenderScheduleEntry>()

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.removePrefix("\uFEFF").trimEnd('\r')
            if (line.isBlank()) return@forEach
            if (line.startsWith(";")) {
                headerSeen = true
                return@forEach
            }
            if (line.length < 124) {
                ignored++
                return@forEach
            }

            val frequencyOrBand = field(line, 1, 5).toIntOrNull()
            // The ITU field may contain a frequency in kHz or a band number
            // in MHz. Band-only rows are skipped until rngfreq.txt is loaded.
            if (frequencyOrBand == null || frequencyOrBand !in 2000..30000) {
                ignored++
                return@forEach
            }

            val start = field(line, 7, 10)
            val stop = field(line, 12, 15)
            if (!isStartTime(start) || !isStopTime(stop)) {
                ignored++
                return@forEach
            }

            val siteCode = field(line, 48, 50)
            val target = field(line, 17, 46)
            val days = normalizeHfccDays(field(line, 73, 79))
            val powerKw = field(line, 52, 55).toIntOrNull()
            val azimuth = field(line, 57, 63).trim()
            val modulation = field(line, 95, 95)
            val designFrequency = field(line, 97, 101).toIntOrNull()
            val language = field(line, 103, 112)
            val administration = field(line, 114, 116)
            val broadcaster = field(line, 118, 120)
            val frequencyManager = field(line, 122, 124)
            val startDate = field(line, 81, 86)
            val stopDate = field(line, 88, 93)

            val remarks = buildList {
                if (powerKw != null) add("Leistung: $powerKw kW")
                if (azimuth.isNotBlank()) add("Azimut: $azimuth°")
                if (modulation.isNotBlank()) add("Modulation: $modulation")
                if (designFrequency != null && designFrequency > 0) {
                    add("Antennen-Auslegungsfrequenz: $designFrequency kHz")
                }
                if (startDate.isNotBlank() || stopDate.isNotBlank()) {
                    add("Gültigkeit: ${startDate.ifBlank { "?" }}–${stopDate.ifBlank { "?" }}")
                }
                if (frequencyManager.isNotBlank()) add("Frequenzmanager: $frequencyManager")
            }.joinToString(" · ")

            entries += SenderScheduleEntry(
                frequencyKHz = frequencyOrBand.toDouble(),
                timeUtc = "$start-$stop",
                days = days,
                country = administration,
                station = broadcaster.ifBlank { "HFCC-Sendung" },
                language = language,
                target = target,
                transmitter = siteCode,
                remarks = remarks,
                persistence = "",
                source = "HFCC",
                powerKw = powerKw,
                azimuthDegrees = azimuth.toDoubleOrNull(),
                startDate = startDate,
                stopDate = stopDate
            )
        }

        return ParseReport(entries, ignored, headerSeen)
    }

    private fun field(line: String, first: Int, last: Int): String =
        line.substring((first - 1).coerceAtMost(line.length), last.coerceAtMost(line.length)).trim()

    private fun isStartTime(value: String): Boolean {
        if (value.length != 4 || value.any { !it.isDigit() }) return false
        val hour = value.substring(0, 2).toIntOrNull() ?: return false
        val minute = value.substring(2, 4).toIntOrNull() ?: return false
        return hour in 0..23 && minute in 0..59
    }

    private fun isStopTime(value: String): Boolean {
        if (value.length != 4 || value.any { !it.isDigit() }) return false
        val hour = value.substring(0, 2).toIntOrNull() ?: return false
        val minute = value.substring(2, 4).toIntOrNull() ?: return false
        return (hour == 24 && minute == 0) || (hour in 0..23 && minute in 0..59)
    }

    // HFCC numbers Sunday=1 through Saturday=7. Convert to weekday names
    // because the shared "on air now" evaluator uses Monday-first numbering.
    private fun normalizeHfccDays(value: String): String {
        val names = mapOf('1' to "So", '2' to "Mo", '3' to "Di", '4' to "Mi",
            '5' to "Do", '6' to "Fr", '7' to "Sa")
        return value.filter { it in '1'..'7' }.mapNotNull { names[it] }.distinct().joinToString(",")
    }
}
