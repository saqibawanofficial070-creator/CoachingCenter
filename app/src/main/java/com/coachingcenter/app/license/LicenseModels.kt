package com.coachingcenter.app.license

import java.util.Calendar

enum class LicenseDuration(val label: String, private val field: Int, private val amount: Int) {
    D7("7 Days", Calendar.DAY_OF_YEAR, 7),
    D15("15 Days", Calendar.DAY_OF_YEAR, 15),
    D30("30 Days", Calendar.DAY_OF_YEAR, 30),
    M3("3 Months", Calendar.MONTH, 3),
    M6("6 Months", Calendar.MONTH, 6),
    Y1("1 Year", Calendar.YEAR, 1);

    fun expiryFrom(startMs: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = startMs
        c.add(field, amount)
        return c.timeInMillis
    }
}

data class LicenseRecord(
    val activatedAt: Long,
    val expiresAt: Long,
    val lastSeenWall: Long,
    val lastElapsed: Long,
    val lastBootCount: Int,
    val label: String
) {
    fun payload() = "$activatedAt|$expiresAt|$lastSeenWall|$lastElapsed|$lastBootCount|$label"
}

sealed interface LicenseState {
    data object NotActivated : LicenseState
    data class Active(val record: LicenseRecord, val remainingMs: Long) : LicenseState
    data class Expired(val record: LicenseRecord) : LicenseState
    data class ClockTampered(val record: LicenseRecord) : LicenseState
}
