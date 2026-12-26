package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class AntennaMathTest {
    @Test fun freeSpaceAndDipoleExamples() {
        val hf = AntennaMath.lengths(7.1, 0.95)!!
        assertEquals(42.2243, hf.freeWaveMeters, 0.001)
        assertEquals(20.0565, hf.halfMeters, 0.001)
        assertEquals(hf.halfMeters, 2 * hf.quarterMeters, 1e-10)
        val fm = AntennaMath.lengths(98.0, 0.95)!!
        assertEquals(0.72654, fm.quarterMeters, 0.0001)
        val ideal = AntennaMath.lengths(100.0, 1.0)!!
        assertEquals(2.99792458, ideal.freeWaveMeters, 1e-9)
        assertEquals(1.8737028625, ideal.fiveEighthMeters, 1e-9)
    }

    @Test fun wireLengthCanBeConvertedBackToFrequency() {
        val estimate = AntennaMath.frequencies(10.0, 0.95)!!
        assertEquals(7.1200708775, estimate.quarterMHz, 1e-8)
        assertEquals(14.240141755, estimate.halfMHz, 1e-8)
        assertEquals(10.0, AntennaMath.lengths(estimate.quarterMHz, 0.95)!!.quarterMeters, 1e-9)
        assertEquals(10.0, AntennaMath.lengths(estimate.halfMHz, 0.95)!!.halfMeters, 1e-9)
    }

    @Test fun commaDotUnitsAndInvalidInput() {
        assertEquals(7.1, AntennaMath.frequencyMHz("7100", true)!!, 1e-9)
        assertEquals(7.1, AntennaMath.frequencyMHz("7,1", false)!!, 1e-9)
        assertEquals(98.0, AntennaMath.frequencyMHz("98.0", false)!!, 1e-9)
        assertEquals(0.95, AntennaMath.shorteningFactor("95")!!, 1e-9)
        for (invalid in listOf("", "NaN", "Infinity", "-1", "1e9", "1,2.3", "0")) {
            assertNull(AntennaMath.frequencyMHz(invalid, false))
        }
        assertNull(AntennaMath.lengths(Double.NaN, 0.95))
        assertNull(AntennaMath.lengths(0.0, 0.95))
        assertNull(AntennaMath.frequencies(0.0, 0.95))
        assertNull(AntennaMath.shorteningFactor("101"))
        assertNull(AntennaMath.wireMeters("1001"))
    }
}
