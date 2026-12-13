package com.coachingcenter.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.coachingcenter.app.data.db.StudentRow
import com.coachingcenter.app.data.displayDate
import com.coachingcenter.app.sms.SmsService
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun AttendanceScreen() {
    val ctx = LocalContext.current
    val app = appContext()
    val scope = rememberCoroutineScope()
    val classes by app.database.classDao().observeAll().collectAsState(initial = emptyList())
    var classId by rememberSaveable { mutableStateOf(-1L) }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var students by remember { mutableStateOf<List<StudentRow>>(emptyList()) }
    val marks = remember { mutableStateMapOf<Long, Boolean>() }
    var locked by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var reload by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(classes) {
        if (classes.isNotEmpty() && classes.none { it.id == classId }) classId = classes.first().id
    }
    LaunchedEffect(classId, date, reload) {
        marks.clear()
        locked = emptySet()
        if (classId > 0) {
            students = app.database.studentDao().rowsByClass(classId)
            val existing = app.database.attendanceDao().forClassDate(classId, date)
            existing.forEach { marks[it.studentId] = it.present }
            locked = existing.map { it.studentId }.toSet()
        } else students = emptyList()
    }

    val editable = students.filter { it.id !in locked }
    val unmarked = editable.count { !marks.containsKey(it.id) }
    val present = students.count { marks[it.id] == true }
    val absent = students.count { marks[it.id] == false }
    val isToday = date == LocalDate.now().toString()

    val doSave = rememberSmsPermissionRequester {
        scope.launch {
            saving = true
            val toSave = marks.filterKeys { it !in locked }.toMap()
            val queued = app.repo.saveAttendance(classId, date, toSave)
            if (queued > 0) SmsService.start(ctx)
            saving = false
            ctx.toast("Attendance saved. $queued SMS queued.")
            reload++
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Dropdown(
                items = classes, selectedLabel = classes.firstOrNull { it.id == classId }?.name ?: "Select class",
                itemLabel = { it.name }, onSelect = { classId = it.id }
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { date = LocalDate.parse(date).minusDays(1).toString() }) { Icon(Icons.Default.ChevronLeft, "Previous day") }
                Text(displayDate(date) + if (isToday) " (Today)" else "", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { date = LocalDate.parse(date).plusDays(1).toString() }, enabled = !isToday) {
                    Icon(Icons.Default.ChevronRight, "Next day")
                }
            }
            if (students.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Present $present", color = GreenOk)
                    Text("Absent $absent", color = RedBad)
                    if (unmarked > 0) Text("Unmarked $unmarked", color = OrangeWarn)
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = { editable.forEach { marks[it.id] = true } }, enabled = editable.isNotEmpty()) {
                        Text("Select All Present")
                    }
                }
            }
        }

        if (classes.isEmpty()) EmptyHint("Create a class and add students first.")
        else if (students.isEmpty()) EmptyHint("This class has no students.")

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(students, key = { it.id }) { s ->
                val isLocked = s.id in locked
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleSmall)
                            Text("S/O ${s.fatherName}", style = MaterialTheme.typography.bodySmall)
                            if (isLocked) Text("Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        FilterChip(
                            selected = marks[s.id] == true, enabled = !isLocked,
                            onClick = { marks[s.id] = true }, label = { Text("P") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = GreenOk, selectedLabelColor = Color.White)
                        )
                        Spacer(Modifier.width(6.dp))
                        FilterChip(
                            selected = marks[s.id] == false, enabled = !isLocked,
                            onClick = { marks[s.id] = false }, label = { Text("A") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RedBad, selectedLabelColor = Color.White)
                        )
                    }
                }
            }
        }

        if (students.isNotEmpty()) {
            Surface(shadowElevation = 8.dp) {
                Column(Modifier.padding(12.dp)) {
                    if (editable.isEmpty()) {
                        Text("Attendance for this class and date is already saved. SMS were queued once; duplicates are blocked.",
                            style = MaterialTheme.typography.bodySmall)
                    } else {
                        Button(
                            onClick = { confirm = true },
                            enabled = unmarked == 0 && !saving,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text(if (unmarked > 0) "Mark all students to save ($unmarked left)" else "Save & Send SMS") }
                    }
                }
            }
        }
    }

    if (confirm) {
        ConfirmDialog(
            "Save attendance?",
            "Saves ${editable.size} student(s) and sends one SMS to each parent (Present: $present, Absent: $absent). This cannot be repeated for the same day.",
            "Save & Send", onConfirm = { doSave() }, onDismiss = { confirm = false }
        )
    }
}
