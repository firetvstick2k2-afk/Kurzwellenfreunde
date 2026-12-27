package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDateTime

class GalaxyRadioProtocolTest{
    @Test fun frequencyUnitsAndWire(){
        assertEquals(95_400_000L,GalaxyControlMath.parse("95.40",GalaxyMode.FM))
        assertEquals(95_410_000L,GalaxyControlMath.parse("95,41",GalaxyMode.FM))
        assertNull(GalaxyControlMath.parse("95.401",GalaxyMode.FM))
        assertEquals(7_078_125L,GalaxyControlMath.parse("7078.125",GalaxyMode.USB))
        assertEquals(100_000L,GalaxyControlMath.parse("100",GalaxyMode.AM))
        assertNull(GalaxyControlMath.parse("100.5",GalaxyMode.AM))
        assertNull(GalaxyControlMath.parse("1700",GalaxyMode.USB))
        assertNull(GalaxyControlMath.parse("95;volume=63",GalaxyMode.FM))
        assertEquals("7078.125",GalaxyControlMath.label(7_078_125,GalaxyMode.USB))
        assertEquals("freq=7078125&mode=USB",GalaxyCommand.Tune(7_078_125,GalaxyMode.USB).body())
        assertEquals("direction=down",GalaxyCommand.Step(false).body())
        assertEquals("volume=19",GalaxyCommand.Volume(19).body())
        assertEquals(GalaxyMode.USB,GalaxyMode.fromWire(2))
        assertNull(GalaxyMode.fromWire(4))
    }
    private fun read(raw:String)=GalaxyHttpWire.read(ByteArrayInputStream(raw.toByteArray(Charsets.UTF_8)))
    @Test fun boundedHttpResponses(){
        val response=read("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nContent-Type: application/json\r\n\r\n{}")
        assertEquals(200,response.code);assertEquals("{}",response.body)
        assertEquals("{}",read("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\n{}\r\n0\r\n\r\n").body)
        assertEquals(302,read("HTTP/1.1 302 Found\r\nContent-Length: 0\r\nLocation: https://example.com/\r\n\r\n").code)
        assertTrue(runCatching{read("HTTP/1.1 200 OK\r\nContent-Length: 99999\r\n\r\n{}")}.isFailure)
        assertTrue(runCatching{read("HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\n{}")}.isFailure)
        assertTrue(runCatching{read("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nContent-Length: 3\r\n\r\n{}")}.isFailure)
    }
    @Test fun commonLogbookKeepsObservationAndDoesNotInventPI(){
        val now=LocalDateTime.of(2026,12,27,3,10)
        val state=GalaxyRadioState(7_078_125,GalaxyMode.USB,"","", "","ALL",false,20,7,30)
        val draft=RadioLogDraft.create("","",type="SWL").withGalaxyObservation(state,now)
        assertEquals("SWL",draft.type);assertEquals("7078.125",draft.frequency);assertEquals("USB",draft.mode)
        assertEquals("03:10",draft.time);assertEquals("",draft.station);assertEquals("",draft.pi)
        val uk=draft.withGalaxyObservation(state.copy(hz=95_400_000,mode=GalaxyMode.FM,station="MUENSTER"),now)
        assertEquals("UKW-DX",uk.type);assertEquals("95.40",uk.frequency);assertEquals("MUENSTER",uk.station)
        assertEquals("",uk.pi);assertEquals("",uk.ps);assertEquals("",uk.txLat)
    }
}
