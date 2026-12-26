package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class WorldMapMathTest {
    @Test fun onlyKnownCoordinatesGroupedByPosition() {
        val known=SenderScheduleEntry(6070.0,"0000-2400","1234567","D","Testsender","D","EUR","Testort",latitude=52.0,longitude=8.0)
        val data=listOf(known,known.copy(frequencyKHz=6080.0),known.copy(latitude=null),known.copy(latitude=0.0,longitude=0.0),known.copy(latitude=92.0))
        val sites=WorldMapMath.sites(data)
        assertEquals(1,sites.size)
        assertEquals(2,sites.first().entries.size)
        assertEquals(QthPoint(52.0,8.0),sites.first().point)
    }
    @Test fun antimeridianSplitAndEndpoints() {
        val from=QthPoint(10.0,170.0);val to=QthPoint(10.0,-170.0)
        val lines=WorldMapMath.greatCircle(from,to)
        assertEquals(2,lines.size)
        assertEquals(from,lines.first().first())
        assertEquals(to,lines.last().last())
        assertEquals(180.0,lines.first().last().longitude,1e-9)
        assertEquals(-180.0,lines.last().first().longitude,1e-9)
        assertTrue(lines.all{line->line.zipWithNext().all{(a,b)->kotlin.math.abs(a.longitude-b.longitude)<=180.0}})
        assertTrue(WorldMapMath.greatCircle(from,from).isEmpty())
    }
    @Test fun viewportProjectionAndCoordinatePrefill() {
        val point=QthPoint(52.0,8.0)
        assertTrue(MapViewport.EUROPE.contains(point))
        assertTrue(MapViewport.around(QthPoint(89.0,179.0)).contains(QthPoint(89.0,179.0)))
        val (x,y)=MapViewport.WORLD.project(QthPoint(0.0,0.0))
        assertEquals(.5f,x,1e-6f);assertEquals(.5f,y,1e-6f)
        val entry=SenderScheduleEntry(6000.0,"0000-2400","1234567","D","Test","D","EUR","Ort",latitude=52.0,longitude=8.0)
        assertEquals(Maidenhead.fromCoordinates(52.0,8.0),RadioLogDraft.create("ROCKY","JO31TV",schedule=entry).otherQth)
    }
}
