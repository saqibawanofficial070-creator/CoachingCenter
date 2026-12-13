package com.coachingcenter.app.sms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.coachingcenter.app.CoachingApp
import com.coachingcenter.app.R
import com.coachingcenter.app.data.Defaults
import com.coachingcenter.app.data.db.SettingKeys
import com.coachingcenter.app.license.LicenseState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service: drains the persistent SMS queue one message at a time,
 * waits for the radio result, then waits the configured interval (minimum 3 s).
 */
class SmsService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val n = buildNotification("Preparing to send SMS...")
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)

        if (job?.isActive != true) {
            job = scope.launch {
                acquireWakeLock()
                try { process() } finally { releaseWakeLock() }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private suspend fun process() {
        val app = application as CoachingApp
        val dao = app.database.smsDao()
        val prefs = app.prefs
        dao.failInterrupted(System.currentTimeMillis())

        while (currentCoroutineContext().isActive) {
            if (prefs.smsPaused) break
            app.licenseManager.refresh()
            if (app.licenseManager.state.value !is LicenseState.Active) break
            val item = dao.nextPending() ?: break

            if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                dao.setStatus(item.id, "FAILED", "SMS permission not granted", 1, System.currentTimeMillis())
                continue
            }
            notify("Sending SMS... ${dao.pendingCount()} waiting")
            dao.setStatus(item.id, "SENDING", null, 1, System.currentTimeMillis())
            val err = SmsSender.send(this, item, prefs.simSubId)
            if (err != null) {
                dao.setStatus(item.id, "FAILED", err, 0, System.currentTimeMillis())
            } else {
                var waited = 0
                while (waited < 80) {              // up to 40 s for the radio result
                    delay(500); waited++
                    if (dao.get(item.id)?.status != "SENDING") break
                }
                if (dao.get(item.id)?.status == "SENDING")
                    dao.setStatus(item.id, "FAILED", "No result from network - check Messages app, then retry", 0, System.currentTimeMillis())
            }
            if (dao.pendingCount() == 0) break
            val seconds = (app.repo.setting(SettingKeys.SMS_INTERVAL, Defaults.INTERVAL).toIntOrNull() ?: 3).coerceAtLeast(3)
            delay(seconds * 1000L)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "coachingcenter:sms").apply {
            acquire(3 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (e: Exception) { }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "SMS sending", NotificationManager.IMPORTANCE_LOW))
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Coaching Center SMS")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun notify(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "sms_queue"
        private const val NOTIF_ID = 4101

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, SmsService::class.java))
            } catch (e: Exception) { /* queue stays saved; resumes next time the app opens */ }
        }
    }
}
