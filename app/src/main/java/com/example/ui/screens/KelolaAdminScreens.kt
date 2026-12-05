package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.ClassRole
import com.example.domain.DomainRules
import com.example.domain.Permission
import com.example.domain.RosterEntry
import com.example.domain.UiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.RoleBadge
import com.example.viewmodel.CelciusMainViewModel

private data class KelolaToolItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val permission: Permission
)

@Composable
fun KelolaHubScreen(
    viewModel: CelciusMainViewModel,
    onNavigateToRoute: (String) -> Unit
) {
    val role = viewModel.currentRole
    val allTools = listOf(
        KelolaToolItem(ROUTE_KAS, "Kas Kelas", "Catat pemasukan, pengeluaran, balik & hapus", Icons.Outlined.AccountBalanceWallet, Permission.MANAGE_LEDGER),
        KelolaToolItem(ROUTE_IURAN, "Iuran Bulanan", "Tandai lunas dan pantau tunggakan", Icons.Outlined.Payments, Permission.MANAGE_DUES),
        KelolaToolItem(ROUTE_JADWAL, "Jadwal Kuliah", "Atur jadwal mingguan dan ruangan", Icons.Outlined.CalendarMonth, Permission.MANAGE_SCHEDULE),
        KelolaToolItem(ROUTE_TUGAS, "Daftar Tugas", "Tambah dan perbarui tugas kelas", Icons.AutoMirrored.Outlined.Assignment, Permission.MANAGE_ASSIGNMENTS),
        KelolaToolItem(ROUTE_PENGUMUMAN, "Pengumuman", "Publikasikan dan sematkan info penting", Icons.AutoMirrored.Outlined.Announcement, Permission.MANAGE_ANNOUNCEMENTS),
        KelolaToolItem(ROUTE_MATERI, "Materi Kuliah", "Kelola tautan referensi belajar", Icons.Outlined.MenuBook, Permission.MANAGE_MATERIALS),
        KelolaToolItem(ROUTE_DOKUMENTASI, "Dokumentasi", "Kelola tautan Google Drive & Photos", Icons.Outlined.PhotoLibrary, Permission.MANAGE_DOCUMENTATION),
        KelolaToolItem(ROUTE_POLLING, "Polling Kelas", "Buat pemungutan suara anggota", Icons.Outlined.HowToVote, Permission.CREATE_POLLS),
        KelolaToolItem(ROUTE_KOMUNITAS, "Moderasi Forum", "Sembunyikan atau hapus postingan forum", Icons.Outlined.Forum, Permission.MODERATE_FORUM),
        KelolaToolItem(ROUTE_STRUKTUR_KELAS, "Struktur kelas", "Daftar kelas, tambah/ubah/hapus & impor CSV", Icons.Outlined.Group, Permission.MANAGE_ROSTER_ROLES),
        KelolaToolItem(ROUTE_PERAN_AKSES, "Peran & Akses", "Ubah peran, blokir akun & peringatan nama kembar", Icons.Outlined.AdminPanelSettings, Permission.MANAGE_ROSTER_ROLES)
    )
    val allowed = allTools.filter { role.hasPermission(it.permission) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Alat Pengurus (${role.label})", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Hanya menampilkan fitur pengelolaan yang diizinkan untuk peran Anda.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(allowed, key = { it.title }) { tool ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToRoute(tool.route) }
                    .testTag("kelola_tool_${tool.route}"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = tool.icon,
                            contentDescription = tool.title,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tool.title, style = MaterialTheme.typography.titleMedium)
                        Text(tool.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrukturKelasScreen(viewModel: CelciusMainViewModel) {
    val rosterState by viewModel.rosterState.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<RosterEntry?>(null) }
    var showFormSheet by remember { mutableStateOf(false) }
    var showBulkSheet by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<RosterEntry?>(null) }

    if (deleting != null) {
        ConfirmActionDialog(
            title = "Hapus Anggota",
            message = "Hapus ${deleting!!.fullName} dari daftar kelas?",
            confirmLabel = "Hapus",
            onConfirm = { viewModel.deleteRosterEntry(deleting!!); deleting = null },
            onDismiss = { deleting = null }
        )
    }

    if (showFormSheet) {
        RosterEntrySheet(
            existing = editing,
            onDismiss = { showFormSheet = false },
            onSave = { name, nim, role ->
                viewModel.upsertRosterEntry(editing, name, nim, role)
                showFormSheet = false
            }
        )
    }

    if (showBulkSheet) {
        BulkImportSheet(
            onDismiss = { showBulkSheet = false },
            onImport = { text ->
                viewModel.bulkImportRoster(text)
                showBulkSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showFormSheet = true },
                modifier = Modifier.testTag("add_roster_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Anggota")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daftar Kelas Resmi", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { showBulkSheet = true },
                    modifier = Modifier.testTag("bulk_import_button")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Impor CSV")
                }
            }

            when (val rs = rosterState) {
                is UiState.Loading -> LoadingStateView("Memuat daftar kelas...")
                is UiState.Error -> ErrorStateView(rs.message)
                is UiState.Success -> {
                    if (rs.data.isEmpty()) {
                        EmptyStateView("Daftar kelas kosong", "Tambahkan atau impor anggota kelas melalui CSV.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(rs.data, key = { it.id }) { entry ->
                                val missingNim = !DomainRules.isValidRosterNimSuffix(entry.nimSuffix)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.fullName, style = MaterialTheme.typography.titleMedium)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                RoleBadge(role = entry.roleEnum())
                                                Text(
                                                    text = if (missingNim) "Tanpa NIM" else "NIM: ${entry.nimSuffix}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (missingNim) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (missingNim) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "Peringatan: Tanpa akhiran NIM, entri ini tidak dapat diklaim.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        IconButton(onClick = { editing = entry; showFormSheet = true }) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Ubah anggota")
                                        }
                                        IconButton(onClick = { deleting = entry }) {
                                            Icon(Icons.Outlined.Delete, contentDescription = "Hapus anggota", tint = MaterialTheme.colorScheme.error)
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
private fun RosterEntrySheet(
    existing: RosterEntry?,
    onDismiss: () -> Unit,
    onSave: (name: String, nim: String, role: ClassRole) -> Unit
) {
    var name by remember { mutableStateOf(existing?.fullName.orEmpty()) }
    var nim by remember { mutableStateOf(existing?.nimSuffix.orEmpty()) }
    var role by remember { mutableStateOf(existing?.roleEnum() ?: ClassRole.ANGGOTA) }
    var err by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing == null) "Tambah Anggota Kelas" else "Ubah Anggota Kelas", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Lengkap") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = nim,
                onValueChange = { nim = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("Akhiran NIM (2–6 digit, misal 041)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Peran:", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ClassRole.entries.forEach { r ->
                    FilterChip(
                        selected = role == r,
                        onClick = { role = r },
                        label = { Text(r.label) }
                    )
                }
            }
            if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    when {
                        DomainRules.normaliseName(name).length < 2 -> err = "Nama lengkap minimal 2 huruf."
                        nim.isNotEmpty() && !DomainRules.isValidRosterNimSuffix(nim) -> err = "Akhiran NIM harus 2–6 digit angka."
                        else -> onSave(name, nim, role)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Simpan Anggota") }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkImportSheet(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var previewError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Impor Massal Daftar Kelas", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Tempel baris CSV atau teks dengan format:\nNama | Akhiran NIM | Peran\nPemisah yang didukung: | , ; = atau tab.\nPeran valid: ketua, wakil, admin, sekretaris, bendahara, pdd, anggota.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it; previewError = null },
                label = { Text("Data Daftar Kelas") },
                minLines = 6,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth().testTag("bulk_import_input")
            )
            if (previewError != null) {
                Text(previewError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val parsed = DomainRules.parseRosterBulkImport(rawText)
                    if (parsed.errors.isNotEmpty()) {
                        previewError = parsed.errors.first()
                    } else if (parsed.rows.isEmpty()) {
                        previewError = "Masukkan minimal 1 baris data."
                    } else {
                        onImport(rawText)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("bulk_import_confirm_button")
            ) {
                Text("Impor Sekarang")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun PeranAksesScreen(viewModel: CelciusMainViewModel) {
    val rosterState by viewModel.rosterState.collectAsStateWithLifecycle()
    val claimsState by viewModel.rosterClaimsState.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val conflictsState by viewModel.claimConflictsState.collectAsStateWithLifecycle()

    var roleChangingEntry by remember { mutableStateOf<RosterEntry?>(null) }
    var blockingTarget by remember { mutableStateOf<Pair<String, RosterEntry>?>(null) }

    if (roleChangingEntry != null) {
        RolePickerDialog(
            entry = roleChangingEntry!!,
            onDismiss = { roleChangingEntry = null },
            onSelect = { newRole ->
                viewModel.setRosterRole(roleChangingEntry!!, newRole)
                roleChangingEntry = null
            }
        )
    }

    if (blockingTarget != null) {
        BlockAccountDialog(
            memberName = blockingTarget!!.second.fullName,
            onDismiss = { blockingTarget = null },
            onConfirm = { reason ->
                viewModel.blockAccount(blockingTarget!!.first, blockingTarget!!.second.id, reason)
                blockingTarget = null
            }
        )
    }

    val claims = (claimsState as? UiState.Success)?.data.orEmpty()
    val blocked = (blockedState as? UiState.Success)?.data.orEmpty()
    val conflicts = (conflictsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (conflicts.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Peringatan \"Nama Kembar\" (${conflicts.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        conflicts.forEach { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${c.rosterName} dicoba oleh ${c.attemptedByEmail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.dismissConflict(c.id) }) {
                                    Text("Tutup")
                                }
                            }
                        }
                    }
                }
            }
        }

        when (val rs = rosterState) {
            is UiState.Loading -> item { LoadingStateView("Memuat peran & akses...") }
            is UiState.Error -> item { ErrorStateView(rs.message) }
            is UiState.Success -> {
                items(rs.data, key = { it.id }) { entry ->
                    val claim = claims.firstOrNull { it.rosterId == entry.id }
                    val hasConflict = conflicts.any { it.rosterId == entry.id }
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.fullName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (claim != null) "Sudah diklaim • NIM ${entry.nimSuffix}"
                                        else "Belum diklaim • NIM ${entry.nimSuffix.ifBlank { "-" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                RoleBadge(role = entry.roleEnum())
                            }
                            if (hasConflict) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Peringatan nama kembar: ada akun lain yang mencoba mengklaim nama ini.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { roleChangingEntry = entry }) {
                                    Text("Ubah Peran")
                                }
                                if (claim != null && claim.userId != viewModel.currentUserId) {
                                    OutlinedButton(
                                        onClick = { blockingTarget = claim.userId to entry },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Blokir Akun")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (blocked.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Akun Diblokir (${blocked.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(blocked, key = { it.userId }) { b ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("UID: ${b.userId.take(12)}...", style = MaterialTheme.typography.labelMedium)
                            Text("Alasan: ${b.reason}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { viewModel.unblockAccount(b.userId) }) {
                            Text("Buka Blokir")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RolePickerDialog(
    entry: RosterEntry,
    onDismiss: () -> Unit,
    onSelect: (ClassRole) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Peran ${entry.fullName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ClassRole.entries.forEach { role ->
                    OutlinedButton(
                        onClick = { onSelect(role) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(role.label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun BlockAccountDialog(
    memberName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Blokir Pemegang $memberName?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Akun tersebut akan kehilangan akses segera dan nama \"$memberName\" dapat diklaim ulang oleh pemilik aslinya.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; err = null },
                    label = { Text("Alasan pemblokiran") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reason.trim().length < 3) err = "Alasan minimal 3 karakter." else onConfirm(reason)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text("Blokir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
