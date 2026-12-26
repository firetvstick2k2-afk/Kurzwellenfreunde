package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class LogbookModelTest {
    @Test fun utcFrequencyAndRoundTrip() {
        val draft = RadioLogDraft(date="2026-12-26",time="18:45",frequency="6070,5",station="Testsender",
            ownCall="ROCKY",ownQth="JO31TV",country="D",report="45444",notes="Gut gehört")
        val entry = draft.toEntry()!!
        assertEquals(Instant.parse("2026-12-26T18:45:00Z").epochSecond,entry.utcSeconds)
        assertEquals(6070.5,entry.frequencyKHz,1e-8)
        assertEquals("SWL",entry.type)
        assertEquals(entry,RadioLogDraft.from(entry).toEntry())
    }
    @Test fun invalidInputAndDifferentReports() {
        val base = RadioLogDraft(type="CB",date="2026-12-26",time="23:59",frequency="27205",station="Gegenstation",
            mode="FM",report="59",receivedReport="57")
        assertNull(base.copy(date="2026-02-30").toEntry())
        assertNull(base.copy(time="24:01").toEntry())
        assertNull(base.copy(frequency="NaN").toEntry())
        assertNull(base.copy(station=" ").toEntry())
        assertNull(base.copy(notes="X".repeat(2001)).toEntry())
        assertEquals("57",base.toEntry()!!.receivedReport)
        assertEquals("",base.copy(type="SWL").toEntry()!!.receivedReport)
    }
    @Test fun csvEscapesQuotedNewlinesSemicolonAndSpreadsheetFormulas() {
        assertEquals("\"A; B\"", LogbookCsv.cell("A; B"))
        assertEquals("\"A\"\"B\"", LogbookCsv.cell("A\"B"))
        assertEquals("\"'=1+1\"", LogbookCsv.cell("=1+1"))
        assertEquals("\"' @SUM(1)\"", LogbookCsv.cell(" @SUM(1)"))
        assertEquals("\"Zeile1\nZeile2\"", LogbookCsv.cell("Zeile1\nZeile2"))
        assertEquals("\"SWL\";\"123\"",LogbookCsv.row(listOf("SWL","123")))
    }
    @Test fun schedulePrefillNeverAutomaticallyCreatesAnEntry() {
        val schedule = SenderScheduleEntry(6070.0,"0000-2400","1234567","D","Testsender","D","EUR","Testort")
        val draft = RadioLogDraft.create("ROCKY","JO31TV",schedule=schedule)
        assertEquals(0L,draft.id)
        assertEquals("6070",draft.frequency)
        assertEquals("Testsender",draft.station)
        assertEquals("Testort",draft.site)
        assertEquals("",draft.report)
    }
}
