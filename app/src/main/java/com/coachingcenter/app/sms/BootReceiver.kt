package com.coachingcenter.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.coachingcenter.app.CoachingApp
import com.coachingcenter.app.license.LicenseState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** After a phone restart, continue the unfinished SMS queue (if the OS allows it; otherwise it resumes when the app opens). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as CoachingApp
                app.licenseManager.refresh()
                if (app.licenseManager.state.value is LicenseState.Active &&
                    !app.prefs.smsPaused && app.database.smsDao().pendingCount() > 0
                ) SmsService.start(context)
            } catch (e: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
