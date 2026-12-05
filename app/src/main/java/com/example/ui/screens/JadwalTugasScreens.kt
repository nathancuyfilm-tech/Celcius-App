package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.Assignment
import com.example.domain.DomainRules
import com.example.domain.Permission
import com.example.domain.ScheduleEntry
import com.example.domain.TaskProgressStatus
import com.example.domain.UiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.openExternalHttpsUrl
import com.example.ui.theme.CelciusDanger
import com.example.ui.theme.CelciusSuccess
import com.example.viewmodel.CelciusMainViewModel
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JadwalScreen(viewModel: CelciusMainViewModel) {
    val schedulesState by viewModel.schedulesState.collectAsStateWithLifecycle()
    val canManage = viewModel.currentRole.hasPermission(Permission.MANAGE_SCHEDULE)

    val initialDay = remember {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"))
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SUNDAY) 7 else dow - 1
    }
    var selectedDay by remember { mutableIntStateOf(initialDay) }
    var editingSchedule by remember { mutableStateOf<ScheduleEntry?>(null) }
    var showFormSheet by remember { mutableStateOf(false) }
    var deletingSchedule by remember { mutableStateOf<ScheduleEntry?>(null) }

    if (deletingSchedule != null) {
        ConfirmActionDialog(
            title = "Hapus Jadwal",
            message = "Hapus mata kuliah ${deletingSchedule!!.courseName} dari jadwal?",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deleteSchedule(deletingSchedule!!.id)
                deletingSchedule = null
            },
            onDismiss = { deletingSchedule = null }
        )
    }

    if (showFormSheet && canManage) {
        ScheduleFormSheet(
            existing = editingSchedule,
            defaultDay = selectedDay,
            onDismiss = { showFormSheet = false },
            onSave = { course, lecturer, room, day, startMin, endMin ->
                viewModel.saveSchedule(editingSchedule?.id, course, lecturer, room, day, startMin, endMin)
                showFormSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = {
                        editingSchedule = null
                        showFormSheet = true
                    },
                    modifier = Modifier.testTag("add_schedule_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Jadwal")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (1..7).forEach { day ->
                    FilterChip(
                        selected = selectedDay == day,
                        onClick = { selectedDay = day },
                        label = { Text(DomainRules.dayNameIndonesian(day)) },
                        modifier = Modifier.testTag("day_chip_$day")
                    )
                }
            }

            when (val state = schedulesState) {
                is UiState.Loading -> LoadingStateView("Memuat jadwal kuliah...")
                is UiState.Error -> ErrorStateView(state.message)
                is UiState.Success -> {
                    val dayItems = state.data.filter { it.dayOfWeek.toInt() == selectedDay }
                    if (dayItems.isEmpty()) {
                        EmptyStateView(
                            title = "Tidak ada kelas di hari ${DomainRules.fullDayNameIndonesian(selectedDay)}",
                            subtitle = if (canManage) "Ketuk tombol + untuk menambahkan mata kuliah." else "Pilih hari lain untuk melihat jadwal mingguan.",
                            icon = Icons.Outlined.CalendarMonth
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(dayItems, key = { it.id }) { item ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = DomainRules.formatMinutes(item.startMinutes.toInt()),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                                Text(
                                                    text = DomainRules.formatMinutes(item.endMinutes.toInt()),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.courseName, style = MaterialTheme.typography.titleMedium)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = item.lecturer,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "Ruang: ${item.room}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        if (canManage) {
                                            IconButton(onClick = {
                                                editingSchedule = item
                                                showFormSheet = true
                                            }) {
                                                Icon(Icons.Outlined.Edit, contentDescription = "Ubah jadwal")
                                            }
                                            IconButton(onClick = { deletingSchedule = item }) {
                                                Icon(Icons.Outlined.Delete, contentDescription = "Hapus jadwal")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleFormSheet(
    existing: ScheduleEntry?,
    defaultDay: Int,
    onDismiss: () -> Unit,
    onSave: (course: String, lecturer: String, room: String, day: Int, startMin: Int, endMin: Int) -> Unit
) {
    var course by remember { mutableStateOf(existing?.courseName.orEmpty()) }
    var lecturer by remember { mutableStateOf(existing?.lecturer.orEmpty()) }
    var room by remember { mutableStateOf(existing?.room.orEmpty()) }
    var day by remember { mutableIntStateOf(existing?.dayOfWeek?.toInt() ?: defaultDay) }
    var startStr by remember { mutableStateOf(DomainRules.formatMinutes(existing?.startMinutes?.toInt() ?: 480)) }
    var endStr by remember { mutableStateOf(DomainRules.formatMinutes(existing?.endMinutes?.toInt() ?: 600)) }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "Tambah Jadwal Kuliah" else "Ubah Jadwal Kuliah",
                style = MaterialTheme.typography.titleLarge
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..7).forEach { d ->
                    FilterChip(
                        selected = day == d,
                        onClick = { day = d },
                        label = { Text(DomainRules.dayNameIndonesian(d)) }
                    )
                }
            }
            OutlinedTextField(
                value = course,
                onValueChange = { course = it },
                label = { Text("Mata Kuliah") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = lecturer,
                onValueChange = { lecturer = it },
                label = { Text("Dosen Pengampu") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = room,
                onValueChange = { room = it },
                label = { Text("Ruangan") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = startStr,
                    onValueChange = { startStr = it },
                    label = { Text("Mulai (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = endStr,
                    onValueChange = { endStr = it },
                    label = { Text("Selesai (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            if (!localError.isNullOrBlank()) {
                Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val startMin = parseHhMm(startStr)
                    val endMin = parseHhMm(endStr)
                    when {
                        course.trim().length < 2 -> localError = "Nama mata kuliah wajib diisi."
                        lecturer.trim().length < 2 -> localError = "Nama dosen wajib diisi."
                        room.trim().isEmpty() -> localError = "Ruangan wajib diisi."
                        startMin == null || endMin == null -> localError = "Format jam harus HH:mm (misal 08:00)."
                        endMin <= startMin -> localError = "Jam selesai harus lebih akhir dari jam mulai."
                        else -> onSave(course, lecturer, room, day, startMin, endMin)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Jadwal")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun parseHhMm(raw: String): Int? {
    val parts = raw.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TugasScreen(viewModel: CelciusMainViewModel) {
    val context = LocalContext.current
    val assignmentsState by viewModel.assignmentsState.collectAsStateWithLifecycle()
    val progressState by viewModel.taskProgressState.collectAsStateWithLifecycle()
    val canManage = viewModel.currentRole.hasPermission(Permission.MANAGE_ASSIGNMENTS)

    var statusFilter by remember { mutableStateOf<TaskProgressStatus?>(null) }
    var editingAssignment by remember { mutableStateOf<Assignment?>(null) }
    var showFormSheet by remember { mutableStateOf(false) }
    var deletingAssignment by remember { mutableStateOf<Assignment?>(null) }

    if (deletingAssignment != null) {
        ConfirmActionDialog(
            title = "Hapus Tugas",
            message = "Hapus tugas \"${deletingAssignment!!.title}\"?",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deleteAssignment(deletingAssignment!!.id)
                deletingAssignment = null
            },
            onDismiss = { deletingAssignment = null }
        )
    }

    if (showFormSheet && canManage) {
        AssignmentFormSheet(
            existing = editingAssignment,
            onDismiss = { showFormSheet = false },
            onSave = { course, title, desc, deadline, link ->
                viewModel.saveAssignment(editingAssignment?.id, course, title, desc, deadline, link)
                showFormSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = {
                        editingAssignment = null
                        showFormSheet = true
                    },
                    modifier = Modifier.testTag("add_assignment_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Tugas")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("Semua") }
                )
                TaskProgressStatus.entries.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text(st.label) }
                    )
                }
            }

            when (val state = assignmentsState) {
                is UiState.Loading -> LoadingStateView("Memuat daftar tugas...")
                is UiState.Error -> ErrorStateView(state.message)
                is UiState.Success -> {
                    val progressMap = (progressState as? UiState.Success)?.data.orEmpty()
                    val filtered = state.data.filter { item ->
                        val myStatus = progressMap[item.id] ?: TaskProgressStatus.BELUM_DIMULAI
                        statusFilter == null || myStatus == statusFilter
                    }
                    if (filtered.isEmpty()) {
                        EmptyStateView(
                            title = "Belum ada tugas",
                            subtitle = "Daftar tugas kelas dan status progres pribadi Anda akan tampil di sini.",
                            icon = Icons.AutoMirrored.Outlined.Assignment
                        )
                    } else {
                        val nowDate = Date()
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                val myStatus = progressMap[item.id] ?: TaskProgressStatus.BELUM_DIMULAI
                                val isOverdue = item.deadline?.toDate()?.before(nowDate) == true &&
                                    myStatus != TaskProgressStatus.SELESAI
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.course,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            if (isOverdue) {
                                                Surface(
                                                    color = CelciusDanger.copy(alpha = 0.14f),
                                                    shape = MaterialTheme.shapes.small
                                                ) {
                                                    Text(
                                                        text = "Lewat Tenggat",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = CelciusDanger,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                                        if (item.description.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = item.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Outlined.Schedule,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (isOverdue) CelciusDanger else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Tenggat: ${DomainRules.formatWibDateTime(item.deadline)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isOverdue) CelciusDanger else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (!item.link.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            OutlinedButton(onClick = { openExternalHttpsUrl(context, item.link) }) {
                                                Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Buka Tautan Tugas")
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "Progres Pribadi (hanya Anda yang melihat):",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            TaskProgressStatus.entries.forEach { st ->
                                                FilterChip(
                                                    selected = myStatus == st,
                                                    onClick = { viewModel.setTaskStatus(item.id, st) },
                                                    label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }

                                        if (canManage) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = {
                                                    editingAssignment = item
                                                    showFormSheet = true
                                                }) {
                                                    Text("Ubah")
                                                }
                                                TextButton(onClick = { deletingAssignment = item }) {
                                                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignmentFormSheet(
    existing: Assignment?,
    onDismiss: () -> Unit,
    onSave: (course: String, title: String, desc: String, deadline: Timestamp, link: String?) -> Unit
) {
    val wib = remember { TimeZone.getTimeZone("Asia/Jakarta") }
    val defaultDeadlineStr = remember(existing) {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = wib }
        val date = existing?.deadline?.toDate() ?: Date(System.currentTimeMillis() + 3L * 24 * 3600 * 1000)
        sdf.format(date)
    }

    var course by remember { mutableStateOf(existing?.course.orEmpty()) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var deadlineStr by remember { mutableStateOf(defaultDeadlineStr) }
    var link by remember { mutableStateOf(existing?.link.orEmpty()) }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (existing == null) "Tambah Tugas Baru" else "Ubah Tugas",
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedTextField(value = course, onValueChange = { course = it }, label = { Text("Mata Kuliah") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Tugas") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Deskripsi") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = deadlineStr,
                onValueChange = { deadlineStr = it },
                label = { Text("Tenggat WIB (YYYY-MM-DD HH:mm)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                label = { Text("Tautan Opsional (https://...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (!localError.isNullOrBlank()) {
                Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val parsedDate = try {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                            timeZone = wib
                            isLenient = false
                        }.parse(deadlineStr.trim())
                    } catch (_: Exception) {
                        null
                    }
                    when {
                        course.trim().length < 2 -> localError = "Mata kuliah wajib diisi."
                        title.trim().length < 2 -> localError = "Judul tugas wajib diisi."
                        parsedDate == null -> localError = "Format tenggat harus YYYY-MM-DD HH:mm."
                        link.isNotBlank() && !DomainRules.isValidHttpsUrl(link) -> localError = "Tautan harus diawali https://."
                        else -> onSave(course, title, description, Timestamp(parsedDate), link.takeIf { it.isNotBlank() })
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Tugas")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
