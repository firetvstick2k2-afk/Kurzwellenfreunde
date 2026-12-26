package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class QslCardModelTest {
    private val swl=RadioLogDraft(date="2026-12-26",time="18:45",frequency="6070,5",station="Testsender",
        ownCall="ROCKY",ownQth="JO31TV",country="D",report="45444").toEntry()!!

    @Test fun swlReportDoesNotPretendToConfirmAContact() {
        val q=QslCardData.from(swl,QslCardData.defaultGreeting(swl))
        assertTrue(q.kind.startsWith("SWL"))
        assertTrue(q.kind.contains("EMPFANGSBERICHT"))
        assertEquals("ROCKY",q.ownCall)
        assertEquals("JO31TV",q.ownQth)
        assertEquals("Testsender",q.other)
        assertEquals("26.12.2026",q.date)
        assertEquals("18:45",q.time)
        assertEquals("6,0705 MHz",q.frequency)
        assertTrue(q.report.contains("45444"))
        assertTrue(q.greeting.contains("QSL-Bestätigung"))
    }
    @Test fun contactUsesBothReportsAndDoesNotInventCallsign() {
        val entry=swl.copy(type="CB",ownCall="",report="59",receivedReport="57",frequencyKHz=27205.0,mode="FM")
        val q=QslCardData.from(entry,QslCardData.defaultGreeting(entry))
        assertEquals("CB · QSO-BESTÄTIGUNG",q.kind)
        assertEquals("OHNE RUFZEICHEN",q.ownCall)
        assertTrue(q.report.contains("59"))
        assertTrue(q.report.contains("57"))
        assertEquals("27,205 MHz",q.frequency)
        assertTrue(q.greeting.contains("73"))
    }
    @Test fun blankOptionalFieldsAndGreetingLimit() {
        val q=QslCardData.from(swl.copy(ownCall="",ownQth="",country="",otherQth="",site="",frequencyKHz=999.123),"X".repeat(220))
        assertEquals("SWL",q.ownCall)
        assertEquals("–",q.ownQth)
        assertEquals("–",q.otherQth)
        assertEquals("999,123 kHz",q.frequency)
        assertEquals(180,q.greeting.length)
    }
}
