package com.coachingcenter.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.coachingcenter.app.license.LicenseState
import com.coachingcenter.app.sms.SmsService
import kotlinx.coroutines.delay

@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    val license by vm.license.collectAsState()

    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppStarted() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onAppStopped() }
    LaunchedEffect(Unit) {
        while (true) { delay(30_000); vm.refreshLicense() }   // locks the moment the license expires
    }

    val current = license
    if (current !is LicenseState.Active) { ActivationScreen(vm, current); return }
    if (!vm.hasPassword) { SetPasswordScreen(vm); return }
    if (!vm.unlocked) { UnlockScreen(vm, current); return }
    MainShell(vm, current)
}

private data class NavTab(val label: String, val icon: ImageVector)

private val navTabs = listOf(
    NavTab("Dashboard", Icons.Default.Dashboard),
    NavTab("Students", Icons.Default.People),
    NavTab("Attendance", Icons.Default.HowToReg),
    NavTab("Fees", Icons.Default.Payments)
)

private enum class Route(val title: String) {
    HOME(""), CLASSES("Classes"), SETTINGS("Settings"), SMS("SMS queue")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(vm: AppViewModel, state: LicenseState.Active) {
    val ctx = LocalContext.current
    val app = appContext()
    var selected by rememberSaveable { mutableStateOf(0) }
    var route by rememberSaveable { mutableStateOf(Route.HOME) }
    val centerName by vm.centerName.collectAsState()

    BackHandler(enabled = route != Route.HOME) { route = Route.HOME }

    // Continue an unfinished SMS queue when the app opens.
    LaunchedEffect(Unit) {
        if (!app.prefs.smsPaused && app.database.smsDao().pendingCount() > 0) SmsService.start(ctx)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (route == Route.HOME) centerName else route.title) },
                navigationIcon = {
                    if (route != Route.HOME) IconButton(onClick = { route = Route.HOME }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                actions = {
                    IconButton(onClick = { route = Route.SMS }) { Icon(Icons.Default.Sms, "SMS queue") }
                    IconButton(onClick = { route = Route.SETTINGS }) { Icon(Icons.Default.Settings, "Settings") }
                    IconButton(onClick = { vm.lock() }) { Icon(Icons.Default.Lock, "Lock app") }
                }
            )
        },
        bottomBar = {
            if (route == Route.HOME) NavigationBar {
                navTabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = selected == i, onClick = { selected = i },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val days = daysLeft(state.remainingMs)
            if (days <= 3) {
                Card(
                    Modifier.fillMaxWidth().padding(12.dp, 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text("License expires in $days day(s). Contact the administrator to renew.",
                        Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (route) {
                    Route.CLASSES -> ClassesScreen()
                    Route.SETTINGS -> SettingsScreen(vm, state)
                    Route.SMS -> SmsQueueScreen()
                    Route.HOME -> when (selected) {
                        0 -> DashboardScreen(state)
                        1 -> StudentsScreen(onManageClasses = { route = Route.CLASSES })
                        2 -> AttendanceScreen()
                        else -> FeesScreen()
                    }
                }
            }
        }
    }
}
