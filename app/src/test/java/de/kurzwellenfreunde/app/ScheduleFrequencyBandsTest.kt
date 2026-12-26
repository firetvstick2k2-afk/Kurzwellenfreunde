package de.kurzwellenfreunde.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleFrequencyBandsTest {
    private fun entry(frequency: Double, station: String = "Test $frequency") =
        SenderScheduleEntry(frequency, "0000-2400", "", "", station, "", "", "")

    @Test
    fun fullBandIsNotTruncatedAndDuplicatesArePreserved() {
        val entries = (1..1399).map { entry(6000.0, "Test $it") } + entry(6000.0, "Test 1")
        val groups = ScheduleFrequencyBands.groupLive(entries)
        assertEquals(entries, groups.single { it.band.id == "49m" }.entries)
        assertEquals(1400, groups.sumOf { it.entries.size })
    }

    @Test
    fun allBoundaryAndBetweenBandEntriesAreRetainedExactlyOnce() {
        val entries = listOf(100.0, 299.9, 300.0, 1999.9, 2000.0, 2299.9,
            2300.0, 2495.0, 2495.1, 3199.9, 3200.0, 3400.0, 3400.1,
            3900.0, 4000.0, 4700.0, 5100.0, 5900.0, 6200.0, 7200.0, 7600.0,
            9400.0, 9900.0, 11600.0, 12100.0, 13570.0, 13870.0, 15000.0,
            15830.0, 17480.0, 17900.0, 18900.0, 19020.0, 21450.0, 21850.0,
            25600.0, 26100.0, 26100.1, 29999.9, 30000.0, 100000.0, -1.0, Double.NaN)
            .map { entry(it) }
        val groups = ScheduleFrequencyBands.groupLive(entries)
        val all = groups.flatMap { it.entries }
        assertEquals(entries.size, all.size)
        assertEquals(entries.toSet(), all.toSet())
        assertEquals(2, groups.single { it.band.id == "120m" }.entries.size)
        assertEquals(2, groups.single { it.band.id == "gap-120m" }.entries.size)
        assertEquals(2, groups.single { it.band.id == "other" }.entries.size)
        assertEquals("49m", ScheduleFrequencyBands.broadcastName(5900.0))
        assertEquals("49m", ScheduleFrequencyBands.broadcastName(6200.0))
        assertEquals("Andere", ScheduleFrequencyBands.broadcastName(6200.1))
    }

    @Test
    fun emptyBandsRemainAvailableInFrequencyOrder() {
        val groups = ScheduleFrequencyBands.groupLive(emptyList())
        assertTrue(groups.all { it.entries.isEmpty() })
        assertEquals("lw", groups.first().band.id)
        assertTrue(groups.indexOfFirst { it.band.id == "49m" } <
            groups.indexOfFirst { it.band.id == "41m" })
    }
}
