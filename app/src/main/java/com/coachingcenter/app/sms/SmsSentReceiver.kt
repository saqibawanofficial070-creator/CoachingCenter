package com.coachingcenter.app.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.coachingcenter.app.CoachingApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Receives the radio's result for each SMS part and updates the persistent queue. */
class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(SmsSender.EXTRA_ID, -1L)
        if (id < 0) return
        val part = intent.getIntExtra(SmsSender.EXTRA_PART, 0)
        val count = intent.getIntExtra(SmsSender.EXTRA_COUNT, 1)
        val code = resultCode
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = (context.applicationContext as CoachingApp).database.smsDao()
                val now = System.currentTimeMillis()
                if (code != Activity.RESULT_OK) {
                    dao.setStatus(id, "FAILED", SmsSender.errorText(code), 0, now)
                } else if (part == count - 1) {
                    val cur = dao.get(id)
                    if (cur != null && cur.status == "SENDING") dao.setStatus(id, "SENT", null, 0, now)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
