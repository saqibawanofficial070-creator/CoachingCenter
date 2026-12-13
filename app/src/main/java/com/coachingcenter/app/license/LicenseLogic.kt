package com.coachingcenter.app.license

data class LicenseEvaluation(val state: LicenseState, val updatedRecord: LicenseRecord?)

/** Pure logic (no Android classes) so it can be unit-tested. */
object LicenseLogic {
    const val TOLERANCE_MS = 5 * 60 * 1000L

    fun evaluate(rec: LicenseRecord?, nowWall: Long, nowElapsed: Long, bootCount: Int): LicenseEvaluation {
        if (rec == null) return LicenseEvaluation(LicenseState.NotActivated, null)

        // 1) Clock moved behind the last time we saw it.
        var tampered = nowWall < rec.lastSeenWall - TOLERANCE_MS

        // 2) Same boot: wall clock must advance about as much as the monotonic clock.
        if (!tampered && bootCount >= 0 && bootCount == rec.lastBootCount) {
            val elapsedDelta = nowElapsed - rec.lastElapsed
            val wallDelta = nowWall - rec.lastSeenWall
            if (elapsedDelta >= 0 && wallDelta < elapsedDelta - TOLERANCE_MS) tampered = true
        }
        // Tampered: do NOT update lastSeen, so fixing the clock restores access automatically.
        if (tampered) return LicenseEvaluation(LicenseState.ClockTampered(rec), null)

        val updated = if (nowWall >= rec.lastSeenWall)
            rec.copy(lastSeenWall = nowWall, lastElapsed = nowElapsed, lastBootCount = bootCount)
        else rec

        val state = if (nowWall >= updated.expiresAt) LicenseState.Expired(updated)
        else LicenseState.Active(updated, updated.expiresAt - nowWall)
        return LicenseEvaluation(state, updated.takeIf { it != rec })
    }
}
