package com.coachingcenter.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coachingcenter.app.data.db.FeeRow
import com.coachingcenter.app.data.db.balance
import com.coachingcenter.app.data.monthLabel
import com.coachingcenter.app.sms.SmsService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.util.Date
import java.util.Locale

@Composable
fun FeesScreen() {
    val ctx = LocalContext.current
    val app = appContext()
    val scope = rememberCoroutineScope()
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val ym = YearMonth.parse(month)
    var tab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = remember { mutableStateListOf<Long>() }
    var payFor by remember { mutableStateOf<FeeRow?>(null) }
    var confirmSend by remember { mutableStateOf(false) }

    LaunchedEffect(month) {
        selected.clear()
        app.repo.ensureFeeRecords(ym)
    }
    val rows by remember(month) { app.database.feeDao().observeMonth(month) }.collectAsState(initial = emptyList())
    val payments by remember(month) { app.database.paymentDao().observeMonth(month) }.collectAsState(initial = emptyList())

    val filtered = rows.filter { query.isBlank() || it.studentName.contains(query, true) || it.className.contains(query, true) }
    val expected = rows.sumOf { it.amountDue }
    val received = rows.sumOf { it.amountPaid }

    val send = rememberSmsPermissionRequester {
        scope.launch {
            val chosen = rows.filter { it.studentId in selected && it.outstanding > 0 }
            val n = app.repo.enqueueFeeReminders(chosen)
            if (n > 0) SmsService.start(ctx)
            ctx.toast(if (n > 0) "$n fee reminder(s) queued." else "Nothing new to send (already queued today).")
            selected.clear()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { month = ym.minusMonths(1).toString() }) { Icon(Icons.Default.ChevronLeft, "Previous month") }
            Text(monthLabel(ym), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { month = ym.plusMonths(1).toString() }, enabled = ym.isBefore(YearMonth.now())) {
                Icon(Icons.Default.ChevronRight, "Next month")
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat("Expected", "Rs $expected", Modifier.weight(1f))
            MiniStat("Received", "Rs $received", Modifier.weight(1f), GreenOk)
            MiniStat("Remaining", "Rs ${(expected - received).coerceAtLeast(0)}", Modifier.weight(1f), RedBad)
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Fees") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Payments (${payments.size})") })
        }

        if (tab == 0) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, label = { Text("Search student or class") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    selected.clear()
                    selected.addAll(filtered.filter { it.outstanding > 0 }.map { it.studentId })
                }) { Text("Select All Due") }
                if (selected.isNotEmpty()) TextButton(onClick = { selected.clear() }) { Text("Clear") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { confirmSend = true }, enabled = selected.isNotEmpty()) { Text("Send SMS (${selected.size})") }
            }
            if (filtered.isEmpty()) EmptyHint("No fee records for this month.\nAdd students first.")
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered, key = { it.recordId }) { r ->
                    val status = if (r.balance <= 0) "Paid" else if (r.amountPaid > 0) "Partial" else "Due"
                    val color = when (status) { "Paid" -> GreenOk; "Partial" -> OrangeWarn; else -> RedBad }
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = r.studentId in selected, enabled = r.outstanding > 0,
                                onCheckedChange = { c -> if (c) selected.add(r.studentId) else selected.remove(r.studentId) }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(r.studentName, style = MaterialTheme.typography.titleSmall)
                                Text("${r.className}  •  Fee Rs ${r.amountDue}  •  Paid Rs ${r.amountPaid}", style = MaterialTheme.typography.bodySmall)
                                Text("Balance Rs ${r.balance}" + if (r.outstanding > r.balance) "  •  Total outstanding Rs ${r.outstanding}" else "",
                                    style = MaterialTheme.typography.bodySmall, color = if (r.outstanding > 0) RedBad else GreenOk)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StatusChip(status, color)
                                if (r.balance > 0) {
                                    TextButton(onClick = { payFor = r }) { Text("Mark Received") }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (payments.isEmpty()) EmptyHint("No payments recorded for this month.")
            val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(payments, key = { it.id }) { p ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.studentName, style = MaterialTheme.typography.titleSmall)
                                Text("${p.className}  •  ${fmt.format(Date(p.paidAt))}", style = MaterialTheme.typography.bodySmall)
                                if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Rs ${p.amount}", color = GreenOk, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }

    payFor?.let { r ->
        var amount by remember(r.recordId) { mutableStateOf(r.balance.toString()) }
        var note by remember(r.recordId) { mutableStateOf("") }
        var err by remember(r.recordId) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { payFor = null },
            title = { Text("Payment: ${r.studentName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Balance for ${monthLabel(ym)}: Rs ${r.balance}")
                    OutlinedTextField(
                        amount, { v -> amount = v.filter { it.isDigit() } }, label = { Text("Amount received (Rs)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Text("Enter a smaller amount for a partial payment.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
                    err?.let { Text(it, color = RedBad, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val a = amount.toLongOrNull() ?: 0L
                    if (a <= 0 || a > r.balance) err = "Enter an amount between 1 and ${r.balance}"
                    else {
                        payFor = null
                        scope.launch {
                            val ok = app.repo.recordPayment(r, a, note.trim())
                            ctx.toast(if (ok) "Payment of Rs $a saved." else "Payment not saved.")
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { payFor = null }) { Text("Cancel") } }
        )
    }

    if (confirmSend) {
        ConfirmDialog(
            "Send fee reminders?",
            "One SMS will be queued for each of the ${selected.size} selected student(s), using their saved fee and outstanding balance.",
            "Send", onConfirm = { send() }, onDismiss = { confirmSend = false }
        )
    }
}

@Composable
fun MiniStat(title: String, value: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    Card(modifier) {
        Column(Modifier.padding(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.titleSmall, color = color)
        }
    }
}
