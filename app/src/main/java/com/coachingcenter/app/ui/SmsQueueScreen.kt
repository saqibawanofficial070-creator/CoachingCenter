package com.coachingcenter.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.coachingcenter.app.sms.SmsService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SmsQueueScreen() {
    val ctx = LocalContext.current
    val app = appContext()
    val scope = rememberCoroutineScope()
    val queue by app.database.smsDao().observeAll().collectAsState(initial = emptyList())
    var paused by remember { mutableStateOf(app.prefs.smsPaused) }
    val sent = queue.count { it.status == "SENT" }
    val failed = queue.count { it.status == "FAILED" }
    val pending = queue.count { it.status == "PENDING" || it.status == "SENDING" }
    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    val requestPerms = rememberSmsPermissionRequester { SmsService.start(ctx) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat("Sent", sent.toString(), Modifier.weight(1f), GreenOk)
            MiniStat("Failed", failed.toString(), Modifier.weight(1f), RedBad)
            MiniStat("Pending", pending.toString(), Modifier.weight(1f), OrangeWarn)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (paused) {
                Button(onClick = { app.prefs.smsPaused = false; paused = false; requestPerms() }) { Text("Resume") }
            } else {
                OutlinedButton(onClick = { app.prefs.smsPaused = true; paused = true }) { Text("Pause") }
            }
            OutlinedButton(onClick = {
                scope.launch {
                    app.database.smsDao().retryAllFailed(System.currentTimeMillis())
                    if (!paused) requestPerms()
                }
            }, enabled = failed > 0) { Text("Retry failed ($failed)") }
        }
        if (paused) Text("Sending is paused. Pending messages wait until you press Resume.",
            Modifier.padding(12.dp), color = OrangeWarn, style = MaterialTheme.typography.bodySmall)

        if (queue.isEmpty()) EmptyHint("No SMS yet. Messages appear here after you save attendance or send fee reminders.")
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(queue, key = { it.id }) { m ->
                val color = when (m.status) { "SENT" -> GreenOk; "FAILED" -> RedBad; else -> OrangeWarn }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.phone, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusChip(m.status.lowercase().replaceFirstChar { it.uppercase() }, color)
                        }
                        Text(m.message, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                        Text("${m.type} • ${fmt.format(Date(m.updatedAt))} • attempts ${m.attempts}", style = MaterialTheme.typography.labelSmall)
                        m.error?.let { Text(it, color = RedBad, style = MaterialTheme.typography.labelSmall) }
                        if (m.status == "FAILED") {
                            TextButton(onClick = {
                                scope.launch {
                                    app.database.smsDao().retryOne(m.id, System.currentTimeMillis())
                                    if (!paused) requestPerms()
                                }
                            }) { Text("Retry") }
                        }
                    }
                }
            }
        }
    }
}
