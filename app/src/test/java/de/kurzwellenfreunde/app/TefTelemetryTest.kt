package de.kurzwellenfreunde.app
import org.junit.Assert.*
import org.junit.Test
class TefTelemetryTest {
    private fun packet(freq:String="99.20",pi:String="D123",signal:String="42.5 dBμV",ps:String="TEST FM") =
        listOf("TEF6686","test","0","2026-12-26 19:00:00",freq,pi,signal,"1","0","1","0","0","","",ps,"test text","","","").joinToString(",")
    @Test fun decodeAndConvert(){
        val d=TefTelemetryParser.parse(packet())!!
        assertEquals(99.2,d.mhz,0.001)
        assertEquals("D123",d.pi);assertEquals("TEST FM",d.ps)
        assertEquals("test",d.firmwareVersion)
        assertEquals("test text",d.radioText)
        assertEquals(true,d.stereo)
        assertEquals(false,d.scanActive)
        assertEquals(0,d.pty)
        assertEquals(true,d.tp)
        assertEquals(false,d.ta)
        assertEquals(true,TefTelemetryParser.parse(packet().replace(",test,0,",",test,1,"))!!.scanActive)
        assertEquals("2.00.15 Mod16",TefTelemetryParser.parse(packet().replace(",test,0,",",2.00.15 Mod16,0,"))!!.firmwareVersion)
        assertEquals(42.5,d.dbuv!!,0.01)
        assertEquals(40.0,TefTelemetryParser.parse(packet(signal="50.875 dBf"))!!.dbuv!!,0.01)
        assertEquals("",TefTelemetryParser.parse(packet(pi="0000"))!!.pi)
        assertNull(TefTelemetryParser.parse(packet(freq="66.7")))
        assertNull(TefTelemetryParser.parse("unrelated"))
        assertNull(TefTelemetryParser.parse(packet(signal="NaN dBμV"))!!.dbuv)
    }
    @Test fun localAddresses(){
        assertEquals("192.168.1.23",TefTelemetryParser.localIp("192.168.1.23"))
        assertNull(TefTelemetryParser.localIp("8.8.8.8"))
        assertNull(TefTelemetryParser.localIp("192.168.1.255"))
        assertNull(TefTelemetryParser.localIp("example.com"))
    }
    @Test fun firmwareCsvDateExpansion(){
        // getCurrentDateTime(true) in v2.20 and later returns date,time,offset,empty.
        val original=packet()
        val dated=original.replace("2026-12-26 19:00:00","26-12-2026,20:00:00, +02:00,")
        val d=TefTelemetryParser.parse(dated)!!
        assertEquals(99.2,d.mhz,0.001)
        assertEquals("D123",d.pi);assertEquals("TEST FM",d.ps)
        assertEquals(42.5,d.dbuv!!,0.01)
        assertEquals(d,TefTelemetryParser.parse(original.replace("2026-12-26 19:00:00","-,-")))
        assertEquals(d,TefTelemetryParser.parse(original.replace("2026-12-26 19:00:00","12/26/2026,8:00:00 PM, 2,")))
        // Real hardware sends 22 columns; date syntax must not decide how to read radio data.
        assertEquals(d,TefTelemetryParser.parse(original.replace("2026-12-26 19:00:00","26.12.2026,20:00:00, GMT+02:00 (local),")))
        assertEquals(d,TefTelemetryParser.parse(original.replace("2026-12-26 19:00:00","unrecognized,95.4")))
        assertNull(TefTelemetryParser.parse(original.replace("99.20,D123,42.5 dBμV","99.20,not-a-pi,unrelated")))
        assertEquals(42.5,TefTelemetryParser.parse(packet(signal="42.5dBµV"))!!.dbuv!!,0.01)
        assertTrue(TefTelemetryParser.diagnosticHeader(dated).contains("[7] 99.20"))
        assertFalse(TefTelemetryParser.diagnosticHeader(dated).contains("TEST FM"))
    }
    @Test fun legacyStationListUpdates(){
        val d=LegacyTefAssembler()
        assertTrue(d.accept("from=TEF_tuner 1;RcvLevel=45",100))
        assertNull(d.snapshot(100))
        assertTrue(d.accept("from=TEF_tuner 1;freq=95400000",200))
        assertTrue(d.accept("from=TEF_tuner 1;PI=D399",300))
        assertTrue(d.accept("from=TEF_tuner 1;PS=4D55454E53544552",400))
        assertTrue(d.accept("from=TEF_tuner 1;RcvLevel=42",500))
        assertEquals(TefTelemetry(95.4,"D399","MUENSTER",42.0),d.snapshot(500))
        assertEquals(200L,d.frequencyReceivedAt)
        assertFalse(d.accept("from=TEF_tuner 2;freq=98500000",600))
        assertTrue(d.accept("from=TEF_tuner_1;freq=98500000",700))
        assertEquals(TefTelemetry(98.5,"","",null),d.snapshot(700))
        assertEquals(700L,d.frequencyReceivedAt)
        assertNull(d.snapshot(7_000))
        assertNull(d.frequencyReceivedAt)
        assertTrue(d.accept("from=TEF_tuner 1;RcvLevel=30",7_100))
        assertNull(d.snapshot(7_100))
    }
    @Test fun legacyRejectsUnknownAndClearsInvalidRds(){
        val d=LegacyTefAssembler()
        assertFalse(d.accept("hello",1))
        assertFalse(d.accept("from=TEF_tuner 1;freq=abc",2))
        d.accept("from=TEF_tuner 1;freq=95400000",3)
        d.accept("from=TEF_tuner 1;PI=D399",4)
        d.accept("from=TEF_tuner 1;PS=4D55454E53544552",5)
        d.accept("from=TEF_tuner 1;PI=0000",6)
        assertEquals(TefTelemetry(95.4,"","",null),d.snapshot(6))
        d.accept("from=TEF_tuner 1;freq=1000000",7)
        assertNull(d.snapshot(7))
    }
}
