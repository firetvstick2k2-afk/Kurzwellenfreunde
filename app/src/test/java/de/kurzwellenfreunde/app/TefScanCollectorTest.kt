package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class TefScanCollectorTest {
    private fun report(mhz:Double,level:Double?=null,pi:String="",ps:String="",active:Boolean=true)=
        TefTelemetry(mhz,pi,ps,level,scanActive=active)
    @Test fun onlyActualScanRowsAndPeak(){
        val collector=TefScanCollector(8750)
        assertFalse(collector.observe(report(90.0,12.0,active=false)))
        assertFalse(collector.observe(report(95.4,28.0)))
        assertFalse(collector.observe(report(95.4,43.0,"D399","MUENSTER")))
        assertFalse(collector.observe(report(95.4,20.0)))
        assertFalse(collector.observe(report(99.1,10.0)))
        val rows=collector.readings()
        assertEquals(2,rows.size)
        assertEquals(TefScanReading(9540,43.0,"D399","MUENSTER"),rows.first())
        assertEquals(9910,rows.last().frequency)
    }
    @Test fun endAndWrapAreDetectedButNotInitialBandEdge(){
        val scan=TefScanCollector(10790)
        assertFalse(scan.observe(report(107.9)))
        assertFalse(scan.observe(report(87.5)))
        assertFalse(scan.observe(report(107.8)))
        assertTrue(scan.observe(report(107.9)))
        val wrap=TefScanCollector(8750)
        assertFalse(wrap.observe(report(107.8)))
        assertTrue(wrap.observe(report(87.5)))
        assertEquals(2,wrap.readings().size)
    }
    @Test fun differentPiClearsOldStationName(){
        val scan=TefScanCollector(8750)
        scan.observe(report(95.4,20.0,"D399","MUENSTER"))
        scan.observe(report(95.4,32.0,"D210"))
        assertEquals(TefScanReading(9540,32.0,"D210",""),scan.readings().single())
    }
}
