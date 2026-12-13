package com.coachingcenter.app

import com.coachingcenter.app.license.*
import org.junit.Assert.*
import org.junit.Test

class LicenseLogicTest {
    private val min = 60_000L
    private val day = 86_400_000L
    private val t0 = 1_800_000_000_000L

    private fun rec(days: Int = 30) = LicenseRecord(t0, t0 + days * day, t0, 5_000L, 3, "x")

    @Test fun noRecord_isNotActivated() =
        assertEquals(LicenseState.NotActivated, LicenseLogic.evaluate(null, t0, 0, 3).state)

    @Test fun beforeExpiry_isActive() {
        val s = LicenseLogic.evaluate(rec(), t0 + 10 * day, 5_000 + 10 * day, 3).state
        assertTrue(s is LicenseState.Active)
    }

    @Test fun afterExpiry_isExpired() {
        val s = LicenseLogic.evaluate(rec(7), t0 + 8 * day, 5_000 + 8 * day, 3).state
        assertTrue(s is LicenseState.Expired)
    }

    @Test fun clockSetBack_isTampered() {
        val s = LicenseLogic.evaluate(rec(), t0 - 2 * day, 5_000 + min, 3).state
        assertTrue(s is LicenseState.ClockTampered)
    }

    @Test fun wallClockLagsMonotonicClockInSameBoot_isTampered() {
        val s = LicenseLogic.evaluate(rec(), t0 + min, 5_000 + 20 * min, 3).state
        assertTrue(s is LicenseState.ClockTampered)
    }

    @Test fun afterReboot_elapsedCheckSkipped() {
        val s = LicenseLogic.evaluate(rec(), t0 + 10 * min, 100, 4).state
        assertTrue(s is LicenseState.Active)
    }

    @Test fun smallDrift_isAllowed() {
        val s = LicenseLogic.evaluate(rec(), t0 + 10 * min, 5_000 + 12 * min, 3).state
        assertTrue(s is LicenseState.Active)
    }

    @Test fun tampered_doesNotMoveLastSeen() =
        assertNull(LicenseLogic.evaluate(rec(), t0 - 2 * day, 5_000 + min, 3).updatedRecord)

    @Test fun durationsAddUp() {
        assertEquals(t0 + 7 * day, LicenseDuration.D7.expiryFrom(t0))
        assertEquals(t0 + 15 * day, LicenseDuration.D15.expiryFrom(t0))
        assertTrue(LicenseDuration.M3.expiryFrom(t0) - t0 in (89 * day)..(92 * day))
        assertTrue(LicenseDuration.Y1.expiryFrom(t0) - t0 in (365 * day)..(366 * day))
    }
}
