package com.coachingcenter.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coachingcenter.app.backup.BackupManager
import com.coachingcenter.app.data.Defaults
import com.coachingcenter.app.data.db.SettingKeys
import com.coachingcenter.app.license.LicenseState
import com.coachingcenter.app.sms.SmsSender
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(vm: AppViewModel, license: LicenseState.Active) {
    val ctx = LocalContext.current
    val app = appContext()
    val repo = app.repo
    val scope = rememberCoroutineScope()
    val backup = remember { BackupManager(ctx) }

    var name by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var tplP by remember { mutableStateOf("") }
    var tplA by remember { mutableStateOf("") }
    var tplF by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf("3") }
    var loaded by remember { mutableStateOf(false) }
    var sims by remember { mutableStateOf(SmsSender.listSims(ctx)) }
    var simId by remember { mutableIntStateOf(app.prefs.simSubId) }
    var treeUri by remember { mutableStateOf(app.prefs.backupTree) }
    var working by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        name = repo.settingRaw(SettingKeys.CENTER_NAME)
        contact = repo.settingRaw(SettingKeys.CENTER_CONTACT)
        tplP = repo.setting(SettingKeys.TPL_PRESENT, Defaults.PRESENT)
        tplA = repo.setting(SettingKeys.TPL_ABSENT, Defaults.ABSENT)
        tplF = repo.setting(SettingKeys.TPL_FEE, Defaults.FEE)
        interval = repo.setting(SettingKeys.SMS_INTERVAL, Defaults.INTERVAL)
        loaded = true
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        sims = SmsSender.listSims(ctx)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            ctx.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            app.prefs.backupTree = uri.toString()
            treeUri = uri.toString()
            ctx.toast("Backup location saved.")
        }
    }
    val restoreFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val f = backup.findBackupFile(uri)
            if (f == null) ctx.toast("CompleteBackup.db not found. Choose the CoachingCenter folder.")
            else pendingRestore = f
        }
    }
    val restoreFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!loaded) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }

        SectionCard("Coaching center") {
            OutlinedTextField(name, { name = it }, label = { Text("Coaching center name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(contact, { contact = it }, label = { Text("Contact number / address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                scope.launch {
                    repo.saveSetting(SettingKeys.CENTER_NAME, name.trim())
                    repo.saveSetting(SettingKeys.CENTER_CONTACT, contact.trim())
                    ctx.toast("Saved.")
                }
            }) { Text("Save") }
        }

        SectionCard("SMS messages") {
            Text("Placeholders: {student} {father} {class} {center} {contact} {date} {time}. Fee message also: {fee} {paid} {due} {month}",
                style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(tplP, { tplP = it }, label = { Text("Present SMS") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(tplA, { tplA = it }, label = { Text("Absent SMS") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(tplF, { tplF = it }, label = { Text("Fee reminder SMS") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        repo.saveSetting(SettingKeys.TPL_PRESENT, tplP.trim())
                        repo.saveSetting(SettingKeys.TPL_ABSENT, tplA.trim())
                        repo.saveSetting(SettingKeys.TPL_FEE, tplF.trim())
                        ctx.toast("Templates saved.")
                    }
                }) { Text("Save") }
                OutlinedButton(onClick = { tplP = Defaults.PRESENT; tplA = Defaults.ABSENT; tplF = Defaults.FEE }) { Text("Reset defaults") }
            }
        }

        SectionCard("SMS sending") {
            OutlinedTextField(
                interval, { v -> interval = v.filter { it.isDigit() } }, label = { Text("Seconds between SMS (minimum 3)") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = {
                val v = (interval.toIntOrNull() ?: 3).coerceAtLeast(3)
                interval = v.toString()
                scope.launch { repo.saveSetting(SettingKeys.SMS_INTERVAL, v.toString()); ctx.toast("Interval saved: $v s") }
            }) { Text("Save interval") }

            Text("SIM card", style = MaterialTheme.typography.titleSmall)
            if (sims.isEmpty()) {
                Text("SIM list unavailable. Grant phone permission to choose a SIM (the default SMS SIM is used meanwhile).",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { permLauncher.launch(smsPermissions().toTypedArray()) }) { Text("Grant SMS & phone permission") }
            } else {
                val options = listOf(SimInfoOption(-1, "Phone default")) + sims.map { SimInfoOption(it.subId, it.label) }
                options.forEach { o ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(selected = simId == o.id, onClick = { simId = o.id; app.prefs.simSubId = o.id })
                        Text(o.label)
                    }
                }
            }
            Text("Tip: on Xiaomi, Oppo, Vivo, Realme and Samsung phones also set this app to \"Unrestricted\" battery usage so long SMS runs are not killed.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }) { Text("Open battery optimization settings") }
        }

        ChangePasswordCard(vm)

        SectionCard("Backup & restore") {
            val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
            Text("Location: " + (treeUri?.let { backup.folderName(Uri.parse(it)) ?: "chosen folder" } ?: "not chosen yet"))
            val last = app.prefs.lastBackup
            Text("Last backup: " + if (last > 0) fmt.format(Date(last)) else "never", style = MaterialTheme.typography.bodySmall)
            Text("Files are saved in a folder named ${BackupManager.FOLDER}: Students, Classes, Attendance, Fees, Payments, SMS_History (.xlsx) and ${BackupManager.DB_FILE}.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { pickFolder.launch(null) }) { Text("Choose backup location") }
            Button(enabled = treeUri != null && !working, onClick = {
                working = true
                scope.launch {
                    val r = backup.backupAll(Uri.parse(treeUri))
                    working = false; ctx.toast(r.message)
                }
            }) { Text(if (working) "Working..." else "Backup now (Excel + database)") }
            OutlinedButton(enabled = treeUri != null && !working, onClick = {
                working = true
                scope.launch {
                    val r = backup.exportExcelOnly(Uri.parse(treeUri))
                    working = false; ctx.toast(r.message)
                }
            }) { Text("Export Excel reports only") }
            HorizontalDivider()
            Text("Restore (e.g. on a new phone): copy the ${BackupManager.FOLDER} folder to the new phone, install the app, activate it, then restore. The license is never changed by a restore.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { restoreFolder.launch(null) }) { Text("Restore from ${BackupManager.FOLDER} folder") }
            OutlinedButton(onClick = { restoreFile.launch(arrayOf("*/*")) }) { Text("Restore from ${BackupManager.DB_FILE} file") }
        }

        SectionCard("License information") {
            Text("Plan: ${license.record.label}")
            Text("Activated: ${formatDateTime(license.record.activatedAt)}")
            Text("Expires: ${formatDateTime(license.record.expiresAt)}")
            Text("Remaining: ${daysLeft(license.remainingMs)} day(s)")
            Text("When the license expires the app locks, but no data is deleted. The administrator renews it with the master password.",
                style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(24.dp))
    }

    pendingRestore?.let { uri ->
        ConfirmDialog(
            "Restore backup?",
            "ALL current data on this phone will be replaced by the backup. SMS that were pending in the backup will not be sent automatically. License is not affected.",
            "Restore",
            onConfirm = {
                working = true
                scope.launch {
                    val r = backup.restore(uri)
                    working = false
                    ctx.toast(r.message)
                    if (r.ok) BackupManager.restartApp(ctx)
                }
            },
            onDismiss = { pendingRestore = null }
        )
    }
}

private data class SimInfoOption(val id: Int, val label: String)

@Composable
private fun ChangePasswordCard(vm: AppViewModel) {
    val ctx = LocalContext.current
    var old by remember { mutableStateOf("") }
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    SectionCard("Change password") {
        PasswordField(old, { old = it }, "Current password")
        PasswordField(new1, { new1 = it }, "New password")
        PasswordField(new2, { new2 = it }, "Confirm new password")
        msg?.let { Text(it, color = RedBad, style = MaterialTheme.typography.bodySmall) }
        Button(enabled = old.isNotEmpty() && new1.isNotEmpty(), onClick = {
            vm.changePassword(old, new1, new2) { err ->
                msg = err
                if (err == null) { old = ""; new1 = ""; new2 = ""; ctx.toast("Password changed.") }
            }
        }) { Text("Change password") }
    }
}
