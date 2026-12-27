package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class GalaxyToolsTest{
    @Test fun exactWebSweepLimits(){
        val fm=GalaxySweepSpec.parse(GalaxyMode.FM,"64.0","108.0",100)!!
        assertEquals(441,fm.count)
        assertEquals("/spectrum/start",fm.startPath)
        assertEquals("start_hz=64000000&end_hz=108000000&mode=FM&step_hz=100000",fm.form())
        assertNull(GalaxySweepSpec.parse(GalaxyMode.FM,"87.55","108",100))
        assertNull(GalaxySweepSpec.parse(GalaxyMode.FM,"87.5","108",10))
        val hf=GalaxySweepSpec.parse(GalaxyMode.USB,"7000","8000",5)!!
        assertEquals(201,hf.count)
        assertEquals("start_khz=7000&end_khz=8000&mode=USB&step_khz=5",hf.form())
        assertNull(GalaxySweepSpec.parse(GalaxyMode.USB,"7000","8005",5))
        assertNull(GalaxySweepSpec.parse(GalaxyMode.USB,"7000","7001",1))
        assertNull(GalaxySweepSpec.parse(GalaxyMode.AM,"100","150",5))
        assertTrue(hf.accepts(7_005_000))
        assertFalse(hf.accepts(7_006_000))
    }
    @Test fun guideAndActualPeaks(){
        assertEquals(40,GalaxyGuide.groups.sumOf{it.items.size})
        assertTrue(GalaxyGuide.groups.flatMap{it.items}.all{GalaxyControlMath.valid(it.hz,it.mode)})
        val spec=GalaxySweepSpec.parse(GalaxyMode.FM,"95.0","95.4",100)!!
        val result=GalaxySweepResult(spec,listOf(
            GalaxySpectrumPoint(95_000_000,20,1),GalaxySpectrumPoint(95_100_000,45,20),
            GalaxySpectrumPoint(95_200_000,10,0),GalaxySpectrumPoint(95_300_000,12,1),
            GalaxySpectrumPoint(95_400_000,30,10)))
        assertEquals(listOf(95_100_000L,95_400_000L),result.peaks().map{it.hz})
    }
    @Test fun deviceInfoFromFixedReadOnlyPage(){
        val html="""<H1>GALAXY OS</H1><DIV CLASS="GRID">
          <DIV CLASS="STAT"><SPAN CLASS="LABEL">Pegel</SPAN><SPAN CLASS="VALUE"><SPAN ID="receiverRssi">31</SPAN> <SMALL>dBµV</SMALL></SPAN></DIV>
          <DIV CLASS="STAT"><SPAN CLASS="LABEL">SNR</SPAN><SPAN CLASS="VALUE"><SPAN ID="receiverSnr">7</SPAN></SPAN></DIV>
          <DIV CLASS="STAT"><SPAN CLASS="LABEL">Akku</SPAN><SPAN CLASS="VALUE">4.05 V</SPAN></DIV>
          <DIV CLASS="STAT"><SPAN CLASS="LABEL">Uhr</SPAN><SPAN CLASS="VALUE">2026-12-27 03:00:00</SPAN></DIV>
          </DIV><DIV CLASS="SECTION">Verbindung</DIV><DIV CLASS="STAT">
          <SPAN CLASS="LABEL">Netz</SPAN><SPAN CLASS="VALUE">Test &amp; WLAN</SPAN>
          <SPAN CLASS="LABEL">IP</SPAN><SPAN CLASS="VALUE"><A HREF="http://192.168.4.20">192.168.4.20</A></SPAN>
          <SPAN CLASS="LABEL">MAC</SPAN><SPAN CLASS="VALUE">AA:BB:CC:00:11:22</SPAN>
          <SPAN CLASS="LABEL">Firmware</SPAN><SPAN CLASS="VALUE">1.1</SPAN></DIV><SCRIPT>"""
        val info=GalaxyDeviceInfoParser.parse(html)!!
        assertEquals("4.05 V",info.battery);assertEquals("Test & WLAN",info.network);assertEquals("1.1",info.firmware)
        assertEquals("192.168.4.20",info.ip)
        assertNull(GalaxyDeviceInfoParser.parse("<html>unrelated</html>"))
    }
}
