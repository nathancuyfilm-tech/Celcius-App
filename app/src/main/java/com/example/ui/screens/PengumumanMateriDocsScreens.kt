package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import com.example.domain.Announcement
import com.example.domain.AnnouncementCategory
import com.example.domain.DocumentationItem
import com.example.domain.DomainRules
import com.example.domain.LearningMaterial
import com.example.domain.Permission
import com.example.domain.UiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.openExternalHttpsUrl
import com.example.viewmodel.CelciusMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PengumumanScreen(viewModel: CelciusMainViewModel) {
    val state by viewModel.announcementsState.collectAsStateWithLifecycle()
    val canManage = viewModel.currentRole.hasPermission(Permission.MANAGE_ANNOUNCEMENTS)

    var editing by remember { mutableStateOf<Announcement?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Announcement?>(null) }

    if (deleting != null) {
        ConfirmActionDialog(
            title = "Hapus Pengumuman",
            message = "Hapus pengumuman \"${deleting!!.title}\"?",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deleteAnnouncement(deleting!!.id)
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }

    if (showSheet && canManage) {
        AnnouncementFormSheet(
            existing = editing,
            onDismiss = { showSheet = false },
            onSave = { title, body, category, pinned ->
                viewModel.saveAnnouncement(editing?.id, title, body, category, pinned)
                showSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = {
                        editing = null
                        showSheet = true
                    },
                    modifier = Modifier.testTag("add_announcement_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Pengumuman")
                }
            }
        }
    ) { padding ->
        when (val s = state) {
            is UiState.Loading -> LoadingStateView("Memuat pengumuman...")
            is UiState.Error -> ErrorStateView(s.message)
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    EmptyStateView(
                        title = "Belum ada pengumuman",
                        subtitle = "Informasi penting kelas akan tampil di sini.",
                        icon = Icons.AutoMirrored.Outlined.Announcement
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(s.data, key = { it.id }) { item ->
                            val cat = AnnouncementCategory.fromRaw(item.category)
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
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = cat.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (item.pinned) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Outlined.PushPin,
                                                    contentDescription = "Disematkan",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Disematkan",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(item.body, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "${item.createdByName} • ${DomainRules.formatWibDateTime(item.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (canManage) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(onClick = {
                                                editing = item
                                                showSheet = true
                                            }) { Text("Ubah") }
                                            TextButton(onClick = { deleting = item }) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementFormSheet(
    existing: Announcement?,
    onDismiss: () -> Unit,
    onSave: (title: String, body: String, category: AnnouncementCategory, pinned: Boolean) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var body by remember { mutableStateOf(existing?.body.orEmpty()) }
    var category by remember { mutableStateOf(AnnouncementCategory.fromRaw(existing?.category)) }
    var pinned by remember { mutableStateOf(existing?.pinned ?: false) }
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
                text = if (existing == null) "Buat Pengumuman" else "Ubah Pengumuman",
                style = MaterialTheme.typography.titleLarge
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnnouncementCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) }
                    )
                }
            }
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Isi Pengumuman") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                Text("Sematkan di atas daftar", style = MaterialTheme.typography.bodyMedium)
            }
            if (!localError.isNullOrBlank()) {
                Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> localError = "Judul wajib diisi."
                        body.trim().length < 2 -> localError = "Isi pengumuman wajib diisi."
                        else -> onSave(title, body, category, pinned)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Pengumuman")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MateriScreen(viewModel: CelciusMainViewModel) {
    val context = LocalContext.current
    val state by viewModel.materialsState.collectAsStateWithLifecycle()
    val canManage = viewModel.currentRole.hasPermission(Permission.MANAGE_MATERIALS)

    var editing by remember { mutableStateOf<LearningMaterial?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<LearningMaterial?>(null) }

    if (deleting != null) {
        ConfirmActionDialog(
            title = "Hapus Materi",
            message = "Hapus materi \"${deleting!!.title}\"?",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deleteMaterial(deleting!!.id)
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }

    if (showSheet && canManage) {
        MaterialFormSheet(
            existing = editing,
            onDismiss = { showSheet = false },
            onSave = { course, title, desc, link ->
                viewModel.saveMaterial(editing?.id, course, title, desc, link)
                showSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = {
                        editing = null
                        showSheet = true
                    },
                    modifier = Modifier.testTag("add_material_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Materi")
                }
            }
        }
    ) { padding ->
        when (val s = state) {
            is UiState.Loading -> LoadingStateView("Memuat materi kuliah...")
            is UiState.Error -> ErrorStateView(s.message)
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    EmptyStateView(
                        title = "Belum ada materi belajar",
                        subtitle = "Tautan slide, modul, dan referensi mata kuliah akan muncul di sini.",
                        icon = Icons.Outlined.MenuBook
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(s.data, key = { it.id }) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = item.course,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                                    if (item.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(onClick = { openExternalHttpsUrl(context, item.link) }) {
                                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Buka Tautan Materi")
                                    }
                                    if (canManage) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = { editing = item; showSheet = true }) { Text("Ubah") }
                                            TextButton(onClick = { deleting = item }) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialFormSheet(
    existing: LearningMaterial?,
    onDismiss: () -> Unit,
    onSave: (course: String, title: String, desc: String, link: String) -> Unit
) {
    var course by remember { mutableStateOf(existing?.course.orEmpty()) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var desc by remember { mutableStateOf(existing?.description.orEmpty()) }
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
            Text(if (existing == null) "Tambah Materi Kuliah" else "Ubah Materi", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = course, onValueChange = { course = it }, label = { Text("Mata Kuliah") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Materi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = link, onValueChange = { link = it }, label = { Text("Tautan (wajib https://)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (!localError.isNullOrBlank()) {
                Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    when {
                        course.trim().length < 2 -> localError = "Mata kuliah wajib diisi."
                        title.trim().length < 2 -> localError = "Judul materi wajib diisi."
                        !DomainRules.isValidHttpsUrl(link) -> localError = "Tautan wajib diawali https://."
                        else -> onSave(course, title, desc, link)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Simpan Materi") }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DokumentasiScreen(viewModel: CelciusMainViewModel) {
    val context = LocalContext.current
    val state by viewModel.documentationState.collectAsStateWithLifecycle()
    val canManage = viewModel.currentRole.hasPermission(Permission.MANAGE_DOCUMENTATION)

    var editing by remember { mutableStateOf<DocumentationItem?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DocumentationItem?>(null) }

    if (deleting != null) {
        ConfirmActionDialog(
            title = "Hapus Dokumentasi",
            message = "Hapus album \"${deleting!!.title}\"?",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deleteDocumentation(deleting!!.id)
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }

    if (showSheet && canManage) {
        DocumentationFormSheet(
            existing = editing,
            onDismiss = { showSheet = false },
            onSave = { title, actName, actDate, link, note ->
                viewModel.saveDocumentation(editing?.id, title, actName, actDate, link, note)
                showSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = {
                        editing = null
                        showSheet = true
                    },
                    modifier = Modifier.testTag("add_doc_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Dokumentasi")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pastikan setelan berbagi folder Google Drive / Google Photos mengizinkan akses anggota kelas.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            when (val s = state) {
                is UiState.Loading -> LoadingStateView("Memuat dokumentasi...")
                is UiState.Error -> ErrorStateView(s.message)
                is UiState.Success -> {
                    if (s.data.isEmpty()) {
                        EmptyStateView(
                            title = "Belum ada dokumentasi",
                            subtitle = "Album Google Drive dan Google Photos kegiatan kelas akan tampil di sini.",
                            icon = Icons.Outlined.PhotoLibrary
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(s.data, key = { it.id }) { item ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = "${item.activityName} • ${item.activityDate}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                                        if (!item.note.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(item.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedButton(onClick = { openExternalHttpsUrl(context, item.link) }) {
                                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Buka Google Drive / Photos")
                                        }
                                        if (canManage) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                TextButton(onClick = { editing = item; showSheet = true }) { Text("Ubah") }
                                                TextButton(onClick = { deleting = item }) {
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
private fun DocumentationFormSheet(
    existing: DocumentationItem?,
    onDismiss: () -> Unit,
    onSave: (title: String, actName: String, actDate: String, link: String, note: String?) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var actName by remember { mutableStateOf(existing?.activityName.orEmpty()) }
    var actDate by remember { mutableStateOf(existing?.activityDate ?: DomainRules.todayDateWib()) }
    var link by remember { mutableStateOf(existing?.link.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing == null) "Tambah Dokumentasi" else "Ubah Dokumentasi", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = actName, onValueChange = { actName = it }, label = { Text("Nama Kegiatan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = actDate, onValueChange = { actDate = it }, label = { Text("Tanggal Kegiatan (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                label = { Text("Tautan Google Drive / Docs / Photos (https://)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan Opsional") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (!localError.isNullOrBlank()) {
                Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> localError = "Judul wajib diisi."
                        actName.trim().length < 2 -> localError = "Nama kegiatan wajib diisi."
                        !actDate.trim().matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")) -> localError = "Format tanggal harus YYYY-MM-DD."
                        !DomainRules.isAllowedGoogleDocUrl(link) -> localError = "Hanya tautan HTTPS resmi Google Drive, Docs, atau Photos yang diizinkan."
                        else -> onSave(title, actName, actDate.trim(), link.trim(), note.takeIf { it.isNotBlank() })
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Simpan Dokumentasi") }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
