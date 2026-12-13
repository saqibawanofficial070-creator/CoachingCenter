package com.coachingcenter.app.ui

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.coachingcenter.app.CoachingApp
import com.coachingcenter.app.data.db.SettingKeys
import com.coachingcenter.app.license.LicenseDuration
import com.coachingcenter.app.license.LicenseState
import com.coachingcenter.app.security.AttemptLimiter
import com.coachingcenter.app.security.PasswordStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CoachingApp
    private val licenseManager = app.licenseManager
    private val passwords = PasswordStore(application)
    private val masterLimiter = AttemptLimiter()
    private val userLimiter = AttemptLimiter()

    val license: StateFlow<LicenseState> = licenseManager.state

    val centerName: StateFlow<String> = app.database.settingDao()
        .observe(SettingKeys.CENTER_NAME)
        .map { it?.takeIf(String::isNotBlank) ?: "Coaching Center" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Coaching Center")

    var hasPassword by mutableStateOf(passwords.hasPassword()); private set
    var unlocked by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    private var stoppedAt = 0L

    fun clearError() { error = null }

    fun refreshLicense() {
        licenseManager.refresh()
        if (license.value !is LicenseState.Active) unlocked = false
    }

    fun onAppStopped() { stoppedAt = SystemClock.elapsedRealtime() }

    fun onAppStarted() {
        if (unlocked && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > RELOCK_AFTER_MS) unlocked = false
        refreshLicense()
    }

    fun lock() { unlocked = false }

    fun activate(adminPassword: String, duration: LicenseDuration) {
        if (busy) return
        val wait = masterLimiter.lockedSeconds()
        if (wait > 0) { error = "Too many attempts. Try again in $wait s."; return }
        busy = true; error = null
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { licenseManager.verifyMaster(adminPassword) }
            if (!ok) {
                masterLimiter.recordFailure()
                error = "Wrong administrator password."
            } else {
                masterLimiter.reset()
                val done = withContext(Dispatchers.Default) { licenseManager.activate(duration) }
                if (!done) error = "Activation failed. Check the phone's date and time."
                unlocked = false
            }
            busy = false
        }
    }

    fun setPassword(newPassword: String, confirm: String) {
        if (busy) return
        when {
            newPassword.length < 4 -> { error = "Password must be at least 4 characters."; return }
            newPassword != confirm -> { error = "Passwords do not match."; return }
        }
        busy = true; error = null
        viewModelScope.launch {
            withContext(Dispatchers.Default) { passwords.set(newPassword) }
            hasPassword = true
            unlocked = true
            busy = false
        }
    }

    fun unlock(password: String) {
        if (busy) return
        val wait = userLimiter.lockedSeconds()
        if (wait > 0) { error = "Too many attempts. Try again in $wait s."; return }
        busy = true; error = null
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { passwords.verify(password) }
            if (ok) { userLimiter.reset(); unlocked = true }
            else { userLimiter.recordFailure(); error = "Wrong password." }
            busy = false
        }
    }

    /** "Forgot password": the seller's admin password sets a new app password. Data is untouched. */
    fun resetPasswordWithAdmin(adminPassword: String, newPassword: String) {
        if (busy) return
        if (newPassword.length < 4) { error = "New password must be at least 4 characters."; return }
        val wait = masterLimiter.lockedSeconds()
        if (wait > 0) { error = "Too many attempts. Try again in $wait s."; return }
        busy = true; error = null
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { licenseManager.verifyMaster(adminPassword) }
            if (!ok) {
                masterLimiter.recordFailure(); error = "Wrong administrator password."
            } else {
                masterLimiter.reset()
                withContext(Dispatchers.Default) { passwords.set(newPassword) }
                hasPassword = true
                unlocked = true
            }
            busy = false
        }
    }

    fun changePassword(old: String, new: String, confirm: String, onResult: (String?) -> Unit) {
        when {
            new.length < 4 -> { onResult("New password must be at least 4 characters."); return }
            new != confirm -> { onResult("New passwords do not match."); return }
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { passwords.verify(old) }
            if (!ok) { onResult("Current password is wrong."); return@launch }
            withContext(Dispatchers.Default) { passwords.set(new) }
            onResult(null)
        }
    }

    companion object { private const val RELOCK_AFTER_MS = 60_000L }
}
