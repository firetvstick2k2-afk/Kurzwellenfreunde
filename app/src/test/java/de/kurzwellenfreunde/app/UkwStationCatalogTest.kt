package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class UkwStationCatalogTest {
    private val source="Eigene Testdaten"
    private fun station(freq:String="95,4",name:String="Test A",pi:String="D123",lat:String="51.1",lon:String="7.3",erp:String="1")=
        UkwStationCatalog.station(listOf(freq,name,"Testmast","D",pi,"TEST",lat,lon,erp,source))!!
    @Test fun csvRoundTripAndValidation(){
        val s=station(name="Test;\"Sender\"",pi="D123/D456")
        val encoded=UkwStationCatalog.encode(listOf(s))
        assertEquals(listOf(s),UkwStationCatalog.parse(encoded).stations)
        val invalid="95.4;Unknown;Testmast;D;D123;TEST;95;7;1;Test"
        val result=UkwStationCatalog.parse(encoded+invalid+"\n")
        assertEquals(1,result.rejected)
        assertEquals(listOf(s),result.stations)
        assertNull(UkwStationCatalog.station(listOf("95.4","Test","Mast","D","","","0","0","","Test")))
        assertNull(UkwStationCatalog.station(listOf("95.4","Test","Mast","D","","","52","7","-1","Test")))
    }
    @Test fun piMatchesPrioritizedAndAlternativesRemain(){
        val good=station(name="Far",pi="D123",lat="54",lon="9",erp="0.1")
        val conflict=station(name="Near",pi="D456",lat="51",lon="7",erp="50")
        val unknown=station(name="Unknown",pi="",lat="52",lon="8",erp="")
        val other=station(freq="95.5")
        val result=UkwStationCatalog.candidates(listOf(conflict,good,other,unknown),TefTelemetry(95.4,"D123","TEST",null),QthPoint(51.0,7.0))
        assertEquals(listOf(good,unknown,conflict),result.map{it.station})
        assertTrue(result.first().piMatch);assertTrue(result.last().piConflict)
        assertEquals(0.0,result.last().path!!.distanceKm,0.001)
        assertNull(result[1].relativeScore)
        assertEquals(3,UkwStationCatalog.candidates(listOf(conflict,good,other,unknown),TefTelemetry(95.405,"","",null),null).size)
    }
    @Test fun onlyActualMastCoordinatesAndReference(){
        val entry=RadioLogDraft(type="UKW-DX",date="2026-12-26",time="20:00",frequency="95.4",station="Observed",mode="FM",pi="D399",otherQth="JO31TW").toEntry()!!
        assertNull(UkwStationCatalog.fromLog(entry))
        assertEquals(listOf("Observed"),UkwStationCatalog.programHints(listOf(entry),TefTelemetry(95.4,"D399","",null)))
        val reference=UkwStationCatalog.referenceStations.single()
        assertTrue(UkwStationCatalog.candidates(listOf(reference),TefTelemetry(95.4,"D399","MUENSTER",null),null).single().piMatch)
        assertEquals(51.95,reference.point.latitude,0.001)
        assertNull(reference.erpKw)
    }
    @Test fun mapViewportFitsEndpoints(){
        val a=QthPoint(52.0,7.0);val b=QthPoint(52.02,7.03)
        val viewport=tefPathViewport(a,b)
        assertTrue(viewport.contains(a));assertTrue(viewport.contains(b))
        assertEquals(MapViewport.WORLD,tefPathViewport(QthPoint(30.0,170.0),QthPoint(40.0,-170.0)))
    }
}
