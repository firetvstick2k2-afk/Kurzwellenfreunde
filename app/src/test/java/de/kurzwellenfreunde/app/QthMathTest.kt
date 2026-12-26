package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class QthMathTest {
    @Test fun maidenheadCentreAndCoordinateRoundTrip() {
        val p=QthMath.point("jo31tv")!!
        assertEquals("JO31TV",Maidenhead.fromCoordinates(p.latitude,p.longitude))
        val grid=QthMath.point("JO31")!!
        assertEquals(51.5,grid.latitude,1e-9)
        assertEquals(7.0,grid.longitude,1e-9)
        assertNull(QthMath.point("ZZ99AA"))
        assertEquals(-8.5,QthMath.coordinate("-8,5",false)!!,1e-9)
        assertNull(QthMath.coordinate("91",true))
        assertNull(QthMath.coordinate("181",false))
    }
    @Test fun greatCircleAndTrueBearing() {
        val path=QthMath.path(QthPoint(0.0,0.0),QthPoint(0.0,1.0))!!
        assertEquals(111.1949,path.distanceKm,0.001)
        assertEquals(90.0,path.bearingDegrees!!,1e-8)
        assertEquals("O",QthMath.compass(90.0))
        assertEquals("N",QthMath.compass(359.0))
        assertNull(QthMath.path(QthPoint(0.0,0.0),QthPoint(0.0,0.0))!!.bearingDegrees)
        assertNull(QthMath.path(QthPoint(0.0,0.0),QthPoint(0.0,180.0))!!.bearingDegrees)
        assertEquals(222.3898,QthMath.path(QthPoint(0.0,179.0),QthPoint(0.0,-179.0))!!.distanceKm,0.001)
    }
    @Test fun statisticsOnlyUseLogEntriesAndValidLocators() {
        val base=RadioLogDraft(date="2026-12-26",time="18:45",frequency="6070",station="Testsender",
            country="D",ownQth="JO31TV",otherQth="JN48AA").toEntry()!!
        val entries=listOf(base,base.copy(id=2,type="CB",station="testsender",country="d",otherQth="Unbekannt",frequencyKHz=27205.0),
            base.copy(id=3,type="AFU",station="TEST2",country="",ownQth="",otherQth="",frequencyKHz=145000.0))
        val stats=DxStatisticsMath.summarize(entries)
        assertEquals(3,stats.total);assertEquals(1,stats.swl);assertEquals(1,stats.cb);assertEquals(1,stats.afu)
        assertEquals(2,stats.differentStations);assertEquals(1,stats.countries);assertEquals(1,stats.distanceCount)
        assertEquals(listOf("KW / HF" to 2,"VHF" to 1),stats.bands)
        assertEquals(base,stats.record!!.entry)
        assertTrue(stats.record!!.path.distanceKm>0)
    }
}
