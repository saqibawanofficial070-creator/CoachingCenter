package com.coachingcenter.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.coachingcenter.app.license.LicenseDuration
import com.coachingcenter.app.license.LicenseState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDateTime(ms: Long): String =
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(ms))

fun daysLeft(remainingMs: Long): Long = (remainingMs + 86_399_999L) / 86_400_000L

@Composable
private fun AuthLayout(icon: ImageVector, title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(40.dp))
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(icon, null, Modifier.padding(20.dp).size(40.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        content()
    }
}

@Composable
fun PasswordField(value: String, onChange: (String) -> Unit, label: String, enabled: Boolean = true) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show or hide")
            }
        }
    )
}

@Composable
private fun ErrorText(message: String?) {
    if (message != null) {
        Spacer(Modifier.height(8.dp))
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivationScreen(vm: AppViewModel, state: LicenseState) {
    var password by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf(LicenseDuration.D30) }
    LaunchedEffect(Unit) { vm.clearError() }

    val (title, subtitle) = when (state) {
        is LicenseState.Expired ->
            "License expired" to "Expired on ${formatDateTime(state.record.expiresAt)}. All your data is safe. Ask the administrator to renew."
        is LicenseState.ClockTampered ->
            "Date & time problem" to "The phone's clock was set back. Turn on automatic date & time (or correct it) and reopen the app. All your data is safe."
        else -> "Activate app" to "Enter the administrator password and choose the license period."
    }

    AuthLayout(Icons.Default.Lock, title, subtitle) {
        if (state is LicenseState.ClockTampered) {
            Button(onClick = { vm.refreshLicense() }) { Text("Check again") }
        } else {
            PasswordField(password, { password = it }, "Administrator password", enabled = !vm.busy)
            Spacer(Modifier.height(16.dp))
            Text("License period", style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.Start))
            Spacer(Modifier.height(8.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LicenseDuration.entries.forEach { d ->
                    FilterChip(selected = d == duration, onClick = { duration = d }, label = { Text(d.label) })
                }
            }
            ErrorText(vm.error)
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { vm.activate(password, duration); password = "" },
                enabled = password.isNotEmpty() && !vm.busy,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) { Text(if (vm.busy) "Please wait…" else "Activate for ${duration.label}") }
        }
    }
}

@Composable
fun SetPasswordScreen(vm: AppViewModel) {
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.clearError() }
    AuthLayout(Icons.Default.Lock, "Create app password",
        "This password opens the app every time. Remember it; the administrator can reset it if forgotten.") {
        PasswordField(p1, { p1 = it }, "New password", !vm.busy)
        Spacer(Modifier.height(12.dp))
        PasswordField(p2, { p2 = it }, "Confirm password", !vm.busy)
        ErrorText(vm.error)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { vm.setPassword(p1, p2) },
            enabled = p1.isNotEmpty() && !vm.busy,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("Save & continue") }
    }
}

@Composable
fun UnlockScreen(vm: AppViewModel, state: LicenseState.Active) {
    var pw by remember { mutableStateOf("") }
    var showReset by remember { mutableStateOf(false) }
    val centerName by vm.centerName.collectAsState()
    LaunchedEffect(Unit) { vm.clearError() }

    AuthLayout(Icons.Default.School, centerName,
        "License valid · ${daysLeft(state.remainingMs)} day(s) left") {
        PasswordField(pw, { pw = it }, "Password", !vm.busy)
        ErrorText(vm.error)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { vm.unlock(pw); pw = "" },
            enabled = pw.isNotEmpty() && !vm.busy,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("Unlock") }
        TextButton(onClick = { vm.clearError(); showReset = true }) { Text("Forgot password?") }
    }
    if (showReset) ResetPasswordDialog(vm) { showReset = false }
}

@Composable
private fun ResetPasswordDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var admin by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset password") },
        text = {
            Column {
                Text("Administrator password required. Your data is not affected.",
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                PasswordField(admin, { admin = it }, "Administrator password", !vm.busy)
                Spacer(Modifier.height(8.dp))
                PasswordField(newPw, { newPw = it }, "New app password", !vm.busy)
                ErrorText(vm.error)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.resetPasswordWithAdmin(admin, newPw) },
                enabled = admin.isNotEmpty() && newPw.isNotEmpty() && !vm.busy) { Text("Reset") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
