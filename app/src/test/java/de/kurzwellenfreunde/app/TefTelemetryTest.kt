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
}
