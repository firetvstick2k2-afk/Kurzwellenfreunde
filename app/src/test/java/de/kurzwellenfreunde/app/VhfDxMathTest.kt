package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class VhfDxMathTest {
    @Test fun esBandThresholdsAreSeparate() {
        assertEquals(DxPotential.NORMAL, VhfDxMath.esPotential(87.49,88))
        assertEquals(DxPotential.ELEVATED, VhfDxMath.esPotential(95.0,88))
        assertEquals(DxPotential.HIGH, VhfDxMath.esPotential(108.0,88))
        assertEquals(DxPotential.NORMAL, VhfDxMath.esPotential(108.0,144))
        assertEquals(DxPotential.HIGH, VhfDxMath.esPotential(144.0,144))
        assertEquals(DxPotential.UNKNOWN, VhfDxMath.esPotential(200.0,432))
        assertEquals(DxPotential.UNKNOWN, VhfDxMath.esPotential(null,88))
    }
    @Test fun refractivityUsesKelvinHpaAndDryPressure() {
        val n = VhfDxMath.refractivity(AtmosphericLevel(2.0,1013.0,20.0,0.0))!!
        assertEquals(268.16,n,0.1)
        assertTrue(VhfDxMath.refractivity(AtmosphericLevel(2.0,1013.0,20.0,100.0))!! > n)
        assertNull(VhfDxMath.refractivity(AtmosphericLevel(2.0,1013.0,20.0,Double.NaN)))
    }
    @Test fun weatherGradientRequiresValidAboveGroundLevels() {
        assertNull(VhfDxMath.estimate(listOf(AtmosphericLevel(1.0,1000.0,20.0,90.0)),10.0))
        val normal = VhfDxMath.estimate(listOf(AtmosphericLevel(2.0,1000.0,15.0,0.0),
            AtmosphericLevel(300.0,975.0,13.0,0.0)),0.0)!!
        assertEquals(DxPotential.NORMAL,normal.potential)
        val duct = VhfDxMath.estimate(listOf(AtmosphericLevel(2.0,1000.0,20.0,100.0),
            AtmosphericLevel(102.0,990.0,20.0,10.0)),0.0)!!
        assertEquals(DxPotential.HIGH,duct.potential)
        assertEquals(DxPotential.ELEVATED,VhfDxMath.classify(-100.0))
        assertEquals(DxPotential.UNKNOWN,VhfDxMath.classify(Double.NaN))
    }
    @Test fun locationIsCoarseAndInvalidCoordinatesRejected() {
        assertEquals(DxRegion(52,8),VhfDxMath.region(51.5,7.6))
        assertNull(VhfDxMath.region(Double.NaN,7.0))
        assertNull(VhfDxMath.region(91.0,7.0))
    }
}
