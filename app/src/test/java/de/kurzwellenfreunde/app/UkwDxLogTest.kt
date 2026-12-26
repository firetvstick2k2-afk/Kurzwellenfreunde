package de.kurzwellenfreunde.app
import org.junit.Assert.*
import org.junit.Test

class UkwDxLogTest {
    private val draft=RadioLogDraft(type="UKW-DX",date="2026-12-26",time="19:00",frequency="99,2",station="Test FM",
        mode="FM",pi="d123",ps="TEST FM",signal="42,5",rxLat="52",rxLon="7",txLat="53",txLon="7")
    @Test fun frequencyPiAndDistance(){
        val e=draft.toEntry()!!
        assertEquals(99200.0,e.frequencyKHz,0.001)
        assertEquals("D123",e.pi)
        assertEquals("42.5",e.signal)
        assertEquals(111.195,QthMath.logPath(e)!!.distanceKm,0.01)
        assertEquals(e,RadioLogDraft.from(e).toEntry())
        assertEquals("UKW-DX · EMPFANGSBERICHT",QslCardData.from(e,"Test").kind)
        assertEquals(1,DxStatisticsMath.summarize(listOf(e)).ukw)
    }
    @Test fun noGuessedPosition(){
        assertNull(draft.copy(frequency="109").toEntry())
        assertNull(draft.copy(pi="ZZZZ").toEntry())
        assertNull(draft.copy(txLon="").toEntry())
        assertNull(QthMath.logPath(draft.copy(txLat="",txLon="").toEntry()!!))
    }
    @Test fun csvSupportsNewAndLegacy(){
        val e=draft.toEntry()!!
        val result=LogbookCsvImport.parse(LogbookCsv.row(LogbookCsv.header)+"\n"+LogbookCsv.record(e))
        assertEquals(listOf(e),result.entries)
        val old=LogbookCsv.row(listOf("SWL","2026-12-26","19:00","6070","Test","","AM","","JO31TV","","","","","","",""))
        assertEquals(1,LogbookCsvImport.parse(LogbookCsv.row(LogbookCsv.legacyHeader)+"\n"+old).entries.size)
    }
    @Test fun liveTefHandoffClearsOldMast(){
        val live=TefTelemetry(95.4,"D399","MUENSTER",42.5)
        val current=draft.copy(ownCall="TEST",ownQth="JO31TW",otherQth="JO41AA",country="D",site="Old")
            .withTefTelemetry(live,java.time.LocalDateTime.of(2026,12,26,20,43))
        assertEquals("UKW-DX",current.type)
        assertEquals("95.4",current.frequency)
        assertEquals("D399",current.pi);assertEquals("MUENSTER",current.ps);assertEquals("MUENSTER",current.station)
        assertEquals("42.5",current.signal)
        assertEquals("2026-12-26",current.date);assertEquals("20:43",current.time)
        assertEquals("TEST",current.ownCall);assertEquals("JO31TW",current.ownQth)
        assertEquals("52",current.rxLat);assertEquals("7",current.rxLon)
        assertEquals("",current.txLat);assertEquals("",current.txLon);assertEquals("",current.otherQth)
        assertEquals("",current.site);assertEquals("",current.country)
        assertNull(QthMath.logPath(current.toEntry()!!))
    }
}
