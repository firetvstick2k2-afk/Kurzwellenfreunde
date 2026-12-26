package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class DxRadarPolicyTest {
    @Test fun onlyRegionalFreshIndicationsAndSelectedBands() {
        val now = Instant.parse("2026-12-26T18:00:00Z")
        val snapshot = DxSnapshot(
            es = DxSource(EsSummary(110.0, 3, true), now),
            tropo = DxSource(TropoForecast(TropoEstimate(-170.0,DxPotential.HIGH), null), now)
        )
        val all = DxRadarPolicy.indicators(snapshot,now,setOf(88,144,432),true).associateBy { it.key }
        assertEquals(DxPotential.HIGH,all["88_es"]!!.level)
        assertEquals(DxPotential.NORMAL,all["144_es"]!!.level)
        assertFalse(all.containsKey("432_es"))
        assertEquals(DxPotential.HIGH,all["432_tropo"]!!.level)
        val selected = DxRadarPolicy.indicators(snapshot,now,setOf(88),false).associateBy { it.key }
        assertEquals(2,selected.size)
        assertEquals(DxPotential.UNKNOWN,selected["88_tropo"]!!.level)
        assertEquals(DxPotential.HIGH,selected["88_es"]!!.level)
    }

    @Test fun staleFailedAndNonRegionalDataNeverBecomeAlerts() {
        val now = Instant.parse("2026-12-26T18:00:00Z")
        val es = EsSummary(200.0,2,true)
        val tropo = TropoForecast(TropoEstimate(-180.0,DxPotential.HIGH),null)
        val stale = DxSnapshot(
            es=DxSource(es,now.minusSeconds(1800)),
            tropo=DxSource(tropo,now.minusSeconds(7200))
        )
        assertTrue(DxRadarPolicy.indicators(stale,now,setOf(88),true).all { it.level == DxPotential.UNKNOWN })
        val invalid = DxSnapshot(
            es=DxSource(es.copy(local=false),now),
            tropo=DxSource(tropo,now,"Abruf fehlgeschlagen · letzter brauchbarer Stand")
        )
        assertTrue(DxRadarPolicy.indicators(invalid,now,setOf(88),true).all { it.level == DxPotential.UNKNOWN })
        val future = DxSnapshot(es=DxSource(es,now.plusSeconds(1)))
        assertTrue(DxRadarPolicy.indicators(future,now,setOf(88),false).all { it.level == DxPotential.UNKNOWN })
    }

    @Test fun quietHoursWorkOverMidnight() {
        assertTrue(DxRadarPolicy.quiet(23,true,22,7))
        assertTrue(DxRadarPolicy.quiet(6,true,22,7))
        assertFalse(DxRadarPolicy.quiet(7,true,22,7))
        assertFalse(DxRadarPolicy.quiet(12,true,22,7))
        assertFalse(DxRadarPolicy.quiet(23,false,22,7))
        assertFalse(DxRadarPolicy.quiet(23,true,22,22))
        assertTrue(DxRadarPolicy.quiet(10,true,8,12))
    }

    @Test fun transitionsSuppressDuplicatesAndUnknownDoesNotRearm() {
        val threshold = DxPotential.ELEVATED
        val initial = RadarLatch()
        val quiet = DxRadarPolicy.transition(initial,DxPotential.HIGH,threshold,10000,true)
        assertFalse(quiet.alert)
        assertEquals(initial,quiet.state)
        val first = DxRadarPolicy.transition(initial,DxPotential.HIGH,threshold,10000,false)
        assertTrue(first.alert)
        assertFalse(DxRadarPolicy.transition(first.state,DxPotential.HIGH,threshold,18000,false).alert)
        assertEquals(first.state,DxRadarPolicy.transition(first.state,DxPotential.UNKNOWN,threshold,18000,false).state)
        val normal = DxRadarPolicy.transition(first.state,DxPotential.NORMAL,threshold,10100,false)
        assertFalse(normal.state.active)
        assertFalse(DxRadarPolicy.transition(normal.state,DxPotential.HIGH,threshold,17199,false).alert)
        assertFalse(DxRadarPolicy.transition(normal.state,DxPotential.HIGH,threshold,9900,false).alert)
        assertTrue(DxRadarPolicy.transition(normal.state,DxPotential.HIGH,threshold,17200,false).alert)
        assertFalse(DxRadarPolicy.transition(initial,DxPotential.ELEVATED,DxPotential.HIGH,10000,false).alert)
    }
}
