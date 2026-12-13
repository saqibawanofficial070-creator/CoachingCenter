package com.coachingcenter.app.license

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.coachingcenter.app.BuildConfig
import com.coachingcenter.app.security.Crypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LicenseManager(private val context: Context) {
    private val store = LicenseStore(context)
    private val _state = MutableStateFlow<LicenseState>(LicenseState.NotActivated)
    val state: StateFlow<LicenseState> = _state.asStateFlow()

    private fun bootCount(): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    @Synchronized
    fun refresh() {
        val eval = LicenseLogic.evaluate(
            store.load(), System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount()
        )
        eval.updatedRecord?.let { store.save(it) }
        _state.value = eval.state
    }

    /** Heavy (PBKDF2): call off the main thread. */
    fun verifyMaster(password: String): Boolean {
        val h = Crypto.pbkdf2Hex(password, BuildConfig.MASTER_SALT, BuildConfig.MASTER_ITERATIONS)
        return Crypto.constantTimeEquals(h, BuildConfig.MASTER_HASH)
    }

    /** Caller must have verified the master password. Renewal while active extends from current expiry. */
    @Synchronized
    fun activate(duration: LicenseDuration): Boolean {
        refresh()
        val current = _state.value
        if (current is LicenseState.ClockTampered) return false
        val now = System.currentTimeMillis()
        val base = if (current is LicenseState.Active) maxOf(now, current.record.expiresAt) else now
        val rec = LicenseRecord(
            activatedAt = now,
            expiresAt = duration.expiryFrom(base),
            lastSeenWall = now,
            lastElapsed = SystemClock.elapsedRealtime(),
            lastBootCount = bootCount(),
            label = duration.label
        )
        if (!store.save(rec)) return false
        refresh()
        return true
    }
}
