package com.coachingcenter.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coachingcenter.app.data.db.ClassEntity
import com.coachingcenter.app.data.db.StudentEntity
import com.coachingcenter.app.data.db.StudentRow
import com.coachingcenter.app.data.displayDate
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun StudentsScreen(onManageClasses: () -> Unit) {
    val ctx = LocalContext.current
    val app = appContext()
    val scope = rememberCoroutineScope()
    val students by app.database.studentDao().observeRows().collectAsState(initial = emptyList())
    val classes by app.database.classDao().observeAll().collectAsState(initial = emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var classFilter by rememberSaveable { mutableStateOf(-1L) }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StudentRow?>(null) }
    var deleting by remember { mutableStateOf<StudentRow?>(null) }

    val filtered = students.filter { s ->
        (classFilter < 0 || s.classId == classFilter) &&
            (query.isBlank() || s.name.contains(query, true) || s.fatherName.contains(query, true) || s.parentMobile.contains(query))
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text("Search name, father or mobile") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = classFilter < 0, onClick = { classFilter = -1L }, label = { Text("All (${students.size})") }) }
                items(classes, key = { it.id }) { c ->
                    FilterChip(
                        selected = classFilter == c.id, onClick = { classFilter = c.id },
                        label = { Text("${c.name} (${students.count { it.classId == c.id }})") }
                    )
                }
                item { AssistChip(onClick = onManageClasses, label = { Text("Manage classes") }) }
            }
            if (filtered.isEmpty()) {
                EmptyHint(if (students.isEmpty()) "No students yet.\nTap + to add the first student." else "No student matches.")
            }
            LazyColumn(
                contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { s ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium)
                                Text("S/O ${s.fatherName}  •  ${s.className}", style = MaterialTheme.typography.bodySmall)
                                Text("Fee Rs ${s.monthlyFee}  •  ${s.parentMobile}", style = MaterialTheme.typography.bodySmall)
                                Text("Admitted ${displayDate(s.admissionDate)}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { editing = s; showForm = true }) { Icon(Icons.Default.Edit, "Edit") }
                            IconButton(onClick = { deleting = s }) { Icon(Icons.Default.Delete, "Delete", tint = RedBad) }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = {
                if (classes.isEmpty()) ctx.toast("Create a class first (Manage classes).")
                else { editing = null; showForm = true }
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Icon(Icons.Default.Add, "Add student") }
    }

    if (showForm) {
        StudentFormDialog(
            initial = editing, classes = classes,
            onDismiss = { showForm = false },
            onSave = { name, father, classId, fee, mobile, admission ->
                showForm = false
                scope.launch {
                    val old = editing
                    if (old == null) {
                        app.repo.addStudent(StudentEntity(name = name, fatherName = father, classId = classId,
                            monthlyFee = fee, parentMobile = mobile, admissionDate = admission))
                    } else {
                        val e = app.database.studentDao().get(old.id)
                        if (e != null) app.repo.updateStudent(e.copy(name = name, fatherName = father, classId = classId,
                            monthlyFee = fee, parentMobile = mobile, admissionDate = admission))
                    }
                }
            }
        )
    }
    deleting?.let { s ->
        ConfirmDialog(
            "Delete student?", "${s.name} and all of this student's attendance and fee records will be deleted.",
            "Delete", onConfirm = { scope.launch { app.database.studentDao().delete(s.id) } },
            onDismiss = { deleting = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentFormDialog(
    initial: StudentRow?, classes: List<ClassEntity>, onDismiss: () -> Unit,
    onSave: (String, String, Long, Long, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var father by remember { mutableStateOf(initial?.fatherName ?: "") }
    var classId by remember { mutableLongStateOf(initial?.classId ?: classes.firstOrNull()?.id ?: -1L) }
    var fee by remember { mutableStateOf(initial?.monthlyFee?.toString() ?: "") }
    var mobile by remember { mutableStateOf(initial?.parentMobile ?: "") }
    var admission by remember { mutableStateOf(initial?.admissionDate ?: LocalDate.now().toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add student" else "Edit student") },
        text = {
            Column(Modifier.verticalScrollCompat(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Student name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(father, { father = it }, label = { Text("Father name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Dropdown(
                    items = classes, selectedLabel = classes.firstOrNull { it.id == classId }?.name ?: "Select class",
                    itemLabel = { it.name }, onSelect = { classId = it.id }
                )
                OutlinedTextField(
                    fee, { v -> fee = v.filter { it.isDigit() } }, label = { Text("Monthly fee (Rs)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    mobile, { v -> mobile = v.filter { it.isDigit() || it == '+' } }, label = { Text("Parent mobile number") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Admission date: ${displayDate(admission)}")
                }
                error?.let { Text(it, color = RedBad, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "Enter student name"
                    father.isBlank() -> error = "Enter father name"
                    classId < 0 -> error = "Select a class"
                    fee.isBlank() -> error = "Enter monthly fee"
                    mobile.count { it.isDigit() } < 7 -> error = "Enter a valid parent mobile number"
                    else -> onSave(name.trim(), father.trim(), classId, fee.toLong(), mobile.trim(), admission)
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.parse(admission).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        admission = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }
}

@Composable
fun Modifier.verticalScrollCompat(): Modifier =
    this.then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))

@Composable
fun ClassesScreen() {
    val ctx = LocalContext.current
    val app = appContext()
    val scope = rememberCoroutineScope()
    val rows by app.database.classDao().observeRows().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<com.coachingcenter.app.data.db.ClassRow?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<com.coachingcenter.app.data.db.ClassRow?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (rows.isEmpty()) EmptyHint("No classes yet.\nTap + to add a class, e.g. \"Class 9\".")
        LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows, key = { it.id }) { c ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            Text("${c.studentCount} student(s)", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { editing = c; showForm = true }) { Icon(Icons.Default.Edit, "Edit") }
                        IconButton(onClick = { deleting = c }) { Icon(Icons.Default.Delete, "Delete", tint = RedBad) }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { editing = null; showForm = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Icon(Icons.Default.Add, "Add class") }
    }

    if (showForm) {
        var name by remember { mutableStateOf(editing?.name ?: "") }
        AlertDialog(
            onDismissRequest = { showForm = false },
            title = { Text(if (editing == null) "Add class" else "Rename class") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Class name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    val old = editing
                    if (n.isNotEmpty()) {
                        showForm = false
                        scope.launch {
                            try {
                                if (old == null) app.database.classDao().insert(ClassEntity(name = n))
                                else app.database.classDao().rename(old.id, n)
                            } catch (e: Exception) { ctx.toast("A class named \"$n\" already exists.") }
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showForm = false }) { Text("Cancel") } }
        )
    }
    deleting?.let { c ->
        ConfirmDialog("Delete class?", "Delete \"${c.name}\"? This is only possible when the class has no students.", "Delete",
            onConfirm = {
                scope.launch {
                    if (app.database.classDao().studentCount(c.id) > 0) ctx.toast("Move or delete the students of this class first.")
                    else app.database.classDao().delete(c.id)
                }
            }, onDismiss = { deleting = null })
    }
}
