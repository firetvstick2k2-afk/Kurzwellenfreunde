package de.kurzwellenfreunde.app

/**
 * Parser for the AOKI full shortwave frequency list (fixed-width TXT export).
 * Coordinates are accepted only when the source provides a valid DMS value.
 */
internal object AokiScheduleParser {
    internal data class ParseReport(
        val entries: List<SenderScheduleEntry>,
        val title: String,
        val ignoredLines: Int
    )

    fun parse(text: String): ParseReport {
        val lines = text.lineSequence().toList()
        val title = lines.firstOrNull().orEmpty().trim()
        val headerIndex = lines.indexOfFirst { it.contains("FRE") && it.contains("STATION") &&
            it.contains("UTC") && it.contains("L/L") }
        if (headerIndex < 0) return ParseReport(emptyList(), title, lines.size)

        var ignored = 0
        val entries = lines.drop(headerIndex + 1).mapNotNull { raw ->
            val line = raw.trimEnd('\r')
            if (line.isBlank() || line.startsWith("+") || line.startsWith("-")) return@mapNotNull null
            if (line.length < 129) {
                ignored++
                return@mapNotNull null
            }
            val frequency = field(line, 0, 6).toDoubleOrNull()
            if (frequency == null || frequency !in 100.0..30000.0) {
                ignored++
                return@mapNotNull null
            }
            val station = field(line, 6, 38)
            val time = field(line, 38, 48)
            if (station.isBlank() || !time.matches(Regex("\\d{4}-\\d{4}"))) {
                ignored++
                return@mapNotNull null
            }
            val coordinate = parseCoordinates(field(line, 113, 129))
            SenderScheduleEntry(
                frequencyKHz = frequency,
                timeUtc = time,
                days = normalizeAokiDays(field(line, 48, 56)),
                country = field(line, 109, 113),
                station = station,
                language = field(line, 56, 77),
                target = "",
                transmitter = field(line, 85, 109),
                remarks = field(line, 129, line.length),
                source = "AOKI",
                powerKw = field(line, 77, 81).toDoubleOrNull()?.toInt(),
                azimuthDegrees = field(line, 81, 85).toDoubleOrNull(),
                latitude = coordinate?.first,
                longitude = coordinate?.second
            )
        }
        return ParseReport(entries, title, ignored)
    }

    // AOKI defines day 1 as Sunday; the app's shared scheduler uses ISO 1=Monday.
    private fun normalizeAokiDays(raw: String): String = raw.mapNotNull { day ->
        when (day) { '1' -> '7'; '2' -> '1'; '3' -> '2'; '4' -> '3'; '5' -> '4'; '6' -> '5'; '7' -> '6'; else -> null }
    }.joinToString("")

    private fun field(line: String, start: Int, end: Int): String =
        line.substring(start.coerceAtMost(line.length), end.coerceAtMost(line.length)).trim()

    private fun parseCoordinates(raw: String): Pair<Double, Double>? {
        val value = raw.trim().uppercase()
        val match = Regex("^(\\d{6})([NS])(\\d{7})([EW])$").matchEntire(value) ?: return null
        fun dms(part: String, hemisphere: String): Double? {
            val degrees = part.dropLast(4).toIntOrNull() ?: return null
            val minutes = part.substring(part.length - 4, part.length - 2).toIntOrNull() ?: return null
            val seconds = part.takeLast(2).toIntOrNull() ?: return null
            if (minutes !in 0..59 || seconds !in 0..59) return null
            val result = degrees + minutes / 60.0 + seconds / 3600.0
            return if (hemisphere == "S" || hemisphere == "W") -result else result
        }
        val lat = dms(match.groupValues[1], match.groupValues[2]) ?: return null
        val lon = dms(match.groupValues[3], match.groupValues[4]) ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }
}
