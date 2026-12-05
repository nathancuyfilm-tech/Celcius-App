package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.DirectoryMember
import com.example.domain.DomainRules
import com.example.domain.LedgerEntry
import com.example.domain.LedgerType
import com.example.domain.Permission
import com.example.domain.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.IncomeExpenseBarChart
import com.example.ui.components.LoadingStateView
import com.example.ui.components.RoleBadge
import com.example.ui.components.openExternalHttpsUrl
import com.example.ui.theme.CelciusDanger
import com.example.ui.theme.CelciusSuccess
import com.example.viewmodel.CelciusMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KasScreen(viewModel: CelciusMainViewModel) {
    val context = LocalContext.current
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val deletionsState by viewModel.ledgerDeletionsState.collectAsStateWithLifecycle()
    val canManage = viewModel.currentRole.hasPermission(Permission.MANAGE_LEDGER)

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddSheet by remember { mutableStateOf(false) }
    var reversingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<LedgerEntry?>(null) }

    if (reversingEntry != null) {
        ReasonDialog(
            title = "Balik Transaksi Kas",
            subtitle = "Membuat transaksi lawan untuk \"${reversingEntry!!.description}\" (${DomainRules.formatRupiah(reversingEntry!!.amount)}).",
            confirmLabel = "Balik Transaksi",
            onDismiss = { reversingEntry = null },
            onConfirm = { reason ->
                viewModel.reverseLedgerEntry(reversingEntry!!, reason)
                reversingEntry = null
            }
        )
    }

    if (deletingEntry != null) {
        ReasonDialog(
            title = "Hapus Transaksi (Audit Log)",
            subtitle = "Penghapusan dicatat permanen di Riwayat Penghapusan. Jika terkait pembalikan, keduanya dihapus bersama.",
            confirmLabel = "Hapus & Catat Audit",
            isDestructive = true,
            onDismiss = { deletingEntry = null },
            onConfirm = { reason ->
                viewModel.deleteLedgerEntry(deletingEntry!!, reason)
                deletingEntry = null
            }
        )
    }

    if (showAddSheet && canManage) {
        LedgerFormSheet(
            onDismiss = { showAddSheet = false },
            onSave = { type, amount, cat, desc, date, receipt ->
                viewModel.addLedgerEntry(type, amount, cat, desc, date, receipt)
                showAddSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (canManage && selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showAddSheet = true },
                    modifier = Modifier.testTag("add_ledger_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Catat Transaksi Kas")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Buku Kas") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Riwayat Penghapusan") }
                )
            }

            if (selectedTab == 0) {
                when (val s = ledgerState) {
                    is UiState.Loading -> LoadingStateView("Memuat buku kas...")
                    is UiState.Error -> ErrorStateView(s.message)
                    is UiState.Success -> {
                        val entries = s.data
                        val balance = remember(entries) { DomainRules.computeLedgerBalance(entries) }
                        val months = remember { DomainRules.recentMonthsWib(6) }
                        val monthlySummary = remember(entries, months) {
                            DomainRules.computeMonthlySummary(entries, months)
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Column(modifier = Modifier.padding(20.dp)) {
                                        Text(
                                            text = "Saldo Kas Kelas Saat Ini",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = DomainRules.formatRupiah(balance),
                                            style = MaterialTheme.typography.displaySmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        OutlinedButton(
                                            onClick = {
                                                val csv = DomainRules.exportLedgerToCsv(entries)
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/csv"
                                                    putExtra(Intent.EXTRA_SUBJECT, "Laporan Kas Kelas Celcius")
                                                    putExtra(Intent.EXTRA_TEXT, csv)
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, "Ekspor CSV Kas"))
                                            },
                                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)
                                            ),
                                            modifier = Modifier.testTag("export_csv_button")
                                        ) {
                                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Ekspor CSV")
                                        }
                                    }
                                }
                            }

                            item {
                                IncomeExpenseBarChart(summaries = monthlySummary)
                            }

                            if (entries.isEmpty()) {
                                item {
                                    EmptyStateView(
                                        title = "Belum ada transaksi kas",
                                        subtitle = "Pemasukan, iuran, dan pengeluaran kas kelas akan tercatat di sini.",
                                        icon = Icons.Outlined.AccountBalanceWallet
                                    )
                                }
                            } else {
                                items(entries, key = { it.id }) { entry ->
                                    val isIncome = entry.typeEnum() == LedgerType.INCOME
                                    val isReversed = !entry.reversedBy.isNullOrBlank()
                                    val isReversal = !entry.reversalOf.isNullOrBlank()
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
                                                    text = "${entry.category} • ${entry.entryDate}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = (if (isIncome) "+" else "-") + DomainRules.formatRupiah(entry.amount),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isIncome) CelciusSuccess else CelciusDanger
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(entry.description, style = MaterialTheme.typography.bodyLarge)
                                            if (!entry.reversalReason.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "Alasan balik: ${entry.reversalReason}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Oleh: ${entry.createdByName}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (isReversed || isReversal) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                                        shape = MaterialTheme.shapes.small
                                                    ) {
                                                        Text(
                                                            text = if (isReversed) "Sudah Dibalik" else "Entri Pembalikan",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (!entry.receiptUrl.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                TextButton(onClick = { openExternalHttpsUrl(context, entry.receiptUrl) }) {
                                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Lihat Bukti")
                                                }
                                            }
                                            if (canManage) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End
                                                ) {
                                                    if (!isReversed && !isReversal) {
                                                        TextButton(onClick = { reversingEntry = entry }) {
                                                            Icon(Icons.Outlined.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("Balik")
                                                        }
                                                    }
                                                    TextButton(onClick = { deletingEntry = entry }) {
                                                        Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                                        Spacer(modifier = Modifier.width(4.dp))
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
            } else {
                when (val ds = deletionsState) {
                    is UiState.Loading -> LoadingStateView("Memuat riwayat penghapusan...")
                    is UiState.Error -> ErrorStateView(ds.message)
                    is UiState.Success -> {
                        if (ds.data.isEmpty()) {
                            EmptyStateView(
                                title = "Belum ada penghapusan kas",
                                subtitle = "Setiap entri kas yang dihapus akan tercatat permanen di audit log ini.",
                                icon = Icons.Outlined.History
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(ds.data, key = { it.id }) { audit ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${audit.category} (${audit.entryDate})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                Text(
                                                    text = DomainRules.formatRupiah(audit.amount),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(audit.description, style = MaterialTheme.typography.bodyMedium)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Alasan: ${audit.reason}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Dihapus oleh ${audit.deletedByName} • ${DomainRules.formatWibDateTime(audit.deletedAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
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

@Composable
private fun ReasonDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    isDestructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; err = null },
                    label = { Text("Alasan wajib (min. 5 karakter)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) {
                    Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reason.trim().length < 5) {
                        err = "Alasan minimal 5 karakter."
                    } else {
                        onConfirm(reason.trim())
                    }
                },
                colors = if (isDestructive) {
                    androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    androidx.compose.material3.ButtonDefaults.buttonColors()
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerFormSheet(
    onDismiss: () -> Unit,
    onSave: (type: LedgerType, amount: Long, category: String, desc: String, date: String, receipt: String?) -> Unit
) {
    var type by remember { mutableStateOf(LedgerType.INCOME) }
    var amountStr by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Kas Umum") }
    var desc by remember { mutableStateOf("") }
    var dateStr by remember { mutableStateOf(DomainRules.todayDateWib()) }
    var receiptUrl by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Catat Transaksi Kas", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t },
                        label = { Text(t.label) }
                    )
                }
            }
            OutlinedTextField(
                value = amountStr,
                onValueChange = { amountStr = it.filter { ch -> ch.isDigit() } },
                label = { Text("Nominal (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = dateStr, onValueChange = { dateStr = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = receiptUrl, onValueChange = { receiptUrl = it }, label = { Text("Tautan Struk Opsional (https://)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (!localError.isNullOrBlank()) {
                Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val amt = amountStr.toLongOrNull() ?: 0L
                    when {
                        amt <= 0L -> localError = "Nominal harus lebih dari Rp0."
                        category.trim().length < 2 -> localError = "Kategori wajib diisi."
                        desc.trim().length < 2 -> localError = "Deskripsi wajib diisi."
                        !dateStr.trim().matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")) -> localError = "Format tanggal harus YYYY-MM-DD."
                        receiptUrl.isNotBlank() && !DomainRules.isValidHttpsUrl(receiptUrl) -> localError = "Tautan struk harus diawali https://."
                        else -> onSave(type, amt, category, desc, dateStr.trim(), receiptUrl.takeIf { it.isNotBlank() })
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Simpan Transaksi") }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IuranScreen(viewModel: CelciusMainViewModel) {
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val locksState by viewModel.iuranLocksState.collectAsStateWithLifecycle()
    val defaultAmount by viewModel.defaultIuranAmount.collectAsStateWithLifecycle()
    val canManage = viewModel.currentRole.hasPermission(Permission.MANAGE_DUES)

    val months = remember { DomainRules.recentMonthsWib(6) }
    var selectedMonth by remember { mutableStateOf(months.first()) }
    var payingMember by remember { mutableStateOf<DirectoryMember?>(null) }

    if (payingMember != null && canManage) {
        MarkIuranSheet(
            member = payingMember!!,
            monthLabel = DomainRules.formatMonthLabel(selectedMonth),
            defaultAmount = defaultAmount,
            onDismiss = { payingMember = null },
            onConfirm = { amt ->
                viewModel.markIuranPaid(payingMember!!, selectedMonth, amt)
                payingMember = null
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            months.forEach { m ->
                FilterChip(
                    selected = selectedMonth == m,
                    onClick = { selectedMonth = m },
                    label = { Text(DomainRules.formatMonthLabel(m)) }
                )
            }
        }

        when (val dirState = directoryState) {
            is UiState.Loading -> LoadingStateView("Memuat daftar iuran...")
            is UiState.Error -> ErrorStateView(dirState.message)
            is UiState.Success -> {
                val members = dirState.data
                val ledger = (ledgerState as? UiState.Success)?.data.orEmpty()
                val locks = (locksState as? UiState.Success)?.data.orEmpty()

                val paidEntriesForMonth = remember(ledger, selectedMonth) {
                    ledger.filter {
                        it.iuranMonth == selectedMonth &&
                            !it.iuranRosterId.isNullOrBlank() &&
                            it.reversedBy.isNullOrBlank()
                    }
                }
                val paidIds = remember(paidEntriesForMonth, locks, selectedMonth) {
                    paidEntriesForMonth.mapNotNull { it.iuranRosterId }.toSet() +
                        locks.filter { it.iuranMonth == selectedMonth }.map { it.rosterId }.toSet()
                }
                val collectedTotal = remember(paidEntriesForMonth) {
                    paidEntriesForMonth.sumOf { it.amount }
                }
                val paidCount = members.count { it.rosterId in paidIds }
                val progress = if (members.isEmpty()) 0f else paidCount.toFloat() / members.size.toFloat()

                if (members.isEmpty()) {
                    EmptyStateView(
                        title = "Daftar kelas masih kosong",
                        subtitle = "Tambahkan anggota di Struktur Kelas terlebih dahulu.",
                        icon = Icons.Outlined.Payments
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "Terkumpul ${DomainRules.formatMonthLabel(selectedMonth)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = DomainRules.formatRupiah(collectedTotal),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = CelciusSuccess
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth().height(8.dp),
                                        color = CelciusSuccess
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "$paidCount dari ${members.size} anggota sudah Lunas",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(members, key = { it.rosterId }) { member ->
                            val isPaid = member.rosterId in paidIds
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.fullName, style = MaterialTheme.typography.titleMedium)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        RoleBadge(role = member.roleEnum())
                                    }
                                    if (isPaid) {
                                        Surface(
                                            color = CelciusSuccess.copy(alpha = 0.14f),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "Lunas",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CelciusSuccess,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    } else if (canManage) {
                                        Button(onClick = { payingMember = member }) {
                                            Text("Tandai Lunas")
                                        }
                                    } else {
                                        Surface(
                                            color = CelciusDanger.copy(alpha = 0.12f),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "Belum",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CelciusDanger,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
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
private fun MarkIuranSheet(
    member: DirectoryMember,
    monthLabel: String,
    defaultAmount: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var amountStr by remember(defaultAmount) { mutableStateOf(defaultAmount.toString()) }
    var err by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Catat Iuran Lunas", style = MaterialTheme.typography.titleLarge)
            Text("${member.fullName} • $monthLabel", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = amountStr,
                onValueChange = { amountStr = it.filter { c -> c.isDigit() }; err = null },
                label = { Text("Nominal Iuran (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (err != null) {
                Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val amt = amountStr.toLongOrNull() ?: 0L
                    if (amt <= 0L) err = "Nominal harus lebih dari Rp0." else onConfirm(amt)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Pembayaran")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
