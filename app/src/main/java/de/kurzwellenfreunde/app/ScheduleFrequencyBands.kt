package de.kurzwellenfreunde.app

/** Frequency categories for browsing schedules, not regulatory allocations. */
internal data class ScheduleFrequencyBand(
    val id: String,
    val title: String,
    val rangeLabel: String,
    val matches: (Double) -> Boolean
)

internal data class LiveScheduleBandGroup(
    val band: ScheduleFrequencyBand,
    val entries: List<SenderScheduleEntry>
)

internal object ScheduleFrequencyBands {
    // Preserve the established search ranges, including both endpoints.
    private val broadcastRanges = listOf(
        "120m" to (2300.0..2495.0), "90m" to (3200.0..3400.0),
        "75m" to (3900.0..4000.0), "60m" to (4700.0..5100.0),
        "49m" to (5900.0..6200.0), "41m" to (7200.0..7600.0),
        "31m" to (9400.0..9900.0), "25m" to (11600.0..12100.0),
        "22m" to (13570.0..13870.0), "19m" to (15000.0..15830.0),
        "16m" to (17480.0..17900.0), "15m" to (18900.0..19020.0),
        "13m" to (21450.0..21850.0), "11m" to (25600.0..26100.0)
    )

    fun broadcastName(frequencyKHz: Double): String =
        broadcastRanges.firstOrNull { frequencyKHz in it.second }?.first ?: "Andere"

    private val categories: List<ScheduleFrequencyBand> = buildList {
        add(ScheduleFrequencyBand("lw", "Langwelle", "Unter 300 kHz") { it.isFinite() && it >= 0.0 && it < 300.0 })
        add(ScheduleFrequencyBand("mw", "Mittelwelle", "300 bis unter 2000 kHz") { it >= 300.0 && it < 2000.0 })
        add(ScheduleFrequencyBand("lower-hf", "Weitere Frequenzen", "2000 bis unter 2300 kHz") { it >= 2000.0 && it < 2300.0 })
        broadcastRanges.forEachIndexed { index, (name, range) ->
            add(ScheduleFrequencyBand(name, "${name.dropLast(1)}-m-Band",
                "${range.start.toInt()}–${range.endInclusive.toInt()} kHz") { it in range })
            val nextStart = broadcastRanges.getOrNull(index + 1)?.second?.start ?: 30000.0
            add(ScheduleFrequencyBand("gap-$name", "Weitere Frequenzen",
                "Über ${range.endInclusive.toInt()} bis unter ${nextStart.toInt()} kHz") {
                it > range.endInclusive && it < nextStart
            })
        }
        add(ScheduleFrequencyBand("upper", "VHF und höher", "Ab 30000 kHz") { it.isFinite() && it >= 30000.0 })
    }
    private val other = ScheduleFrequencyBand("other", "Sonstige Frequenzangaben", "Außerhalb der gültigen Bereiche") { true }

    /** Partition the entire schedule, including between-band and non-HF rows, without deduplication or truncation. */
    fun groupLive(entries: List<SenderScheduleEntry>): List<LiveScheduleBandGroup> {
        val byId = entries.groupBy { entry ->
            categories.firstOrNull { it.matches(entry.frequencyKHz) }?.id ?: other.id
        }
        return (categories + other).map { band ->
            LiveScheduleBandGroup(band, byId[band.id].orEmpty())
        }
    }
}
