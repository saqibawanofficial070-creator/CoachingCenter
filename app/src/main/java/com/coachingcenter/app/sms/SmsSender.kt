package com.coachingcenter.app.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.coachingcenter.app.data.db.SmsQueueEntity

data class SimInfo(val subId: Int, val label: String)

object SmsSender {
    const val EXTRA_ID = "queue_id"
    const val EXTRA_PART = "part"
    const val EXTRA_COUNT = "count"

    @Suppress("DEPRECATION")
    private fun manager(context: Context, subId: Int): SmsManager {
        if (subId >= 0) {
            return if (Build.VERSION.SDK_INT >= 31)
                context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
            else SmsManager.getSmsManagerForSubscriptionId(subId)
        }
        return if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
        else SmsManager.getDefault()
    }

    /** Hands one message to the phone's radio. Returns null on success hand-off or an error text. */
    fun send(context: Context, item: SmsQueueEntity, subId: Int): String? {
        return try {
            val sm = manager(context, subId)
            val parts = sm.divideMessage(item.message)
            val sentIntents = ArrayList<PendingIntent>()
            for (i in parts.indices) {
                val intent = Intent(context, SmsSentReceiver::class.java)
                    .putExtra(EXTRA_ID, item.id).putExtra(EXTRA_PART, i).putExtra(EXTRA_COUNT, parts.size)
                val code = ((item.id % 1_000_000L).toInt() * 50) + i
                sentIntents.add(
                    PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                )
            }
            if (parts.size == 1) sm.sendTextMessage(item.phone, null, item.message, sentIntents[0], null)
            else sm.sendMultipartTextMessage(item.phone, null, parts, sentIntents, null)
            null
        } catch (e: Exception) {
            e.message ?: "Could not send"
        }
    }

    fun listSims(context: Context): List<SimInfo> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
            return emptyList()
        return try {
            val sm = context.getSystemService(SubscriptionManager::class.java)
            @Suppress("MissingPermission")
            sm.activeSubscriptionInfoList.orEmpty().map {
                SimInfo(it.subscriptionId, "SIM ${it.simSlotIndex + 1} - ${it.displayName ?: it.carrierName ?: "Unknown"}")
            }
        } catch (e: Exception) { emptyList() }
    }

    fun errorText(code: Int): String = when (code) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Failed (check SIM balance / SMS package / signal)"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "No network service"
        SmsManager.RESULT_ERROR_NULL_PDU -> "Invalid message"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "Radio off (airplane mode?)"
        5 -> "Blocked by Android SMS limit - tap Allow when asked, then retry"
        else -> "Send error ($code)"
    }
}
