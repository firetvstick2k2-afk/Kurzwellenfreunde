package de.kurzwellenfreunde.app

/**
 * Parser for the HFCC / ITU fixed-width operational schedule format.
 *
 * Column positions follow the ITU "File format for submission of HFBC
 * requirements" specification (1-based, inclusive):
 * frequency 1-5, start 7-10, stop 12-15, target 17-46, site 48-50,
 * power 52-55, azimuth 57-63, days 73-79, dates 81-86 / 88-93,
 * modulation 95, language 103-112, administration 114-116,
 * broadcaster 118-120, FMO 122-124.
 *
 * This parser deliberately does not resolve site/broadcaster reference tables.
 * That enrichment is a separate step, so unknown codes are never guessed.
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
            // The public operational schedules normally carry kHz frequencies.
            // Values that encode an HF band in MHz are intentionally excluded
            // until the relevant ITU frequency-range reference table is loaded.
            if (frequencyOrBand == null || frequencyOrBand !in 2000..30000) {
                ignored++
                return@forEach
            }

            val start = field(line, 7, 10)
            val stop = field(line, 12, 15)
            if (!isTime(start, allow2400 = false) || !isTime(stop, allow2400 = true)) {
                ignored++
                return@forEach
            }

            val site = field(line, 48, 50)
            val target = field(line, 17, 46)
            val days = field(line, 73, 79)
            val powerKw = field(line, 52, 55).toIntOrNull()
            val azimuth = field(line, 57, 63).trim()
            val modulation = field(line, 95, 95)
            val language = field(line, 103, 112)
            val administration = field(line, 114, 116)
            val broadcaster = field(line, 118, 120)
            val fmo = field(line, 122, 124)
            val startDate = field(line, 81, 86)
            val stopDate = field(line, 88, 93)

            val remarks = buildList {
                if (powerKw != null) add("Leistung: $powerKw kW")
                if (azimuth.isNotBlank()) add("Azimut: $azimuth°")
                if (modulation.isNotBlank()) add("Modulation: $modulation")
                if (startDate.isNotBlank() || stopDate.isNotBlank()) {
                    add("Saison: ${startDate.ifBlank { "?" }}–${stopDate.ifBlank { "?" }}")
                }
                if (administration.isNotBlank()) add("Verwaltung: $administration")
                if (fmo.isNotBlank()) add("FMO: $fmo")
            }.joinToString(" · ")

            entries += SenderScheduleEntry(
                frequencyKHz = frequencyOrBand.toDouble(),
                timeUtc = "$start-$stop",
                days = days,
                country = administration,
                station = broadcaster.ifBlank { "HFCC-Sendung" },
                language = language,
                target = target,
                transmitter = site,
                remarks = remarks,
                persistence = "",
                source = "HFCC"
            )
        }

        return ParseReport(entries, ignored, headerSeen)
    }

    private fun field(line: String, first: Int, last: Int): String =
        line.substring((first - 1).coerceAtMost(line.length), last.coerceAtMost(line.length)).trim()

    private fun isTime(value: String, allow2400: Boolean): Boolean {
        if (value.length != 4 || value.any { !it.isDigit() }) return false
        val hour = value.substring(0, 2).toIntOrNull() ?: return false
        val minute = value.substring(2, 4).toIntOrNull() ?: return false
        if (allow2400 && hour == 24 && minute == 0) return true
        return hour in 0..23 && minute in 0..59
    }
}
