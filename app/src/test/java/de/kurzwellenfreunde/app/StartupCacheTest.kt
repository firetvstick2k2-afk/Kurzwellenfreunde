package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class StartupCacheTest {
    @Test fun ageChecksRejectMissingFutureAndExpiredTimestamps() {
        val now = Instant.parse("2026-12-26T17:00:00Z")
        assertFalse(RefreshAge.isFresh(null, now, 900))
        assertFalse(RefreshAge.isFresh(now.plusSeconds(1), now, 900))
        assertTrue(RefreshAge.isFresh(now, now, 900))
        assertTrue(RefreshAge.isFresh(now.minusSeconds(899), now, 900))
        assertFalse(RefreshAge.isFresh(now.minusSeconds(900), now, 900))
        assertFalse(RefreshAge.isFresh(now, now, 0))
    }

    @Test fun persistentScheduleAndForecastWindowsHaveExactBoundaries() {
        val now = Instant.parse("2026-12-26T17:00:00Z")
        for (limit in listOf(300L, 900L, 3600L, 21600L, 86400L, 172800L)) {
            assertTrue(RefreshAge.isFresh(now.minusSeconds(limit - 1), now, limit))
            assertFalse(RefreshAge.isFresh(now.minusSeconds(limit), now, limit))
        }
    }

    @Test fun callsignIsLocalFreeInputNotAnAmateurLicenceCheck() {
        assertEquals("DL1ABC/P", CallsignInput.normalize(" dl1abc/p "))
        assertTrue(CallsignInput.valid("DL1ABC/P"))
        assertTrue(CallsignInput.valid("ROCKY 77"))
        assertTrue(CallsignInput.valid("CB-123"))
        assertFalse(CallsignInput.valid(""))
        assertFalse(CallsignInput.valid("///"))
        assertFalse(CallsignInput.valid("A\nB"))
        assertFalse(CallsignInput.valid("X".repeat(33)))
    }
}
