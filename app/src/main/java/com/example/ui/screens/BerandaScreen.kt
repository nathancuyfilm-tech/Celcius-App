package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.ClassRole
import com.example.domain.DomainRules
import com.example.domain.TaskProgressStatus
import com.example.domain.UiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.RoleBadge
import com.example.ui.theme.CelciusDanger
import com.example.ui.theme.CelciusSuccess
import com.example.viewmodel.CelciusMainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BerandaScreen(
    viewModel: CelciusMainViewModel,
    onNavigateToRoute: (String) -> Unit
) {
    val assignmentsState by viewModel.assignmentsState.collectAsStateWithLifecycle()
    val progressState by viewModel.taskProgressState.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val docsState by viewModel.documentationState.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val iuranLocksState by viewModel.iuranLocksState.collectAsStateWithLifecycle()

    var showReleaseDialog by remember { mutableStateOf(false) }

    val assignments = (assignmentsState as? UiState.Success)?.data.orEmpty()
    val progressMap = (progressState as? UiState.Success)?.data.orEmpty()
    val announcements = (announcementsState as? UiState.Success)?.data.orEmpty()
    val docs = (docsState as? UiState.Success)?.data.orEmpty()
    val ledger = (ledgerState as? UiState.Success)?.data.orEmpty()
    val directory = (directoryState as? UiState.Success)?.data.orEmpty()
    val iuranLocks = (iuranLocksState as? UiState.Success)?.data.orEmpty()

    val currentMonth = remember { DomainRules.currentMonthWib() }
    val recent6Months = remember { DomainRules.recentMonthsWib(6) }
    val balance = remember(ledger) { DomainRules.computeLedgerBalance(ledger) }

    val paidThisMonthRosterIds = remember(ledger, iuranLocks, currentMonth) {
        val fromLedger = ledger.filter {
            it.iuranMonth == currentMonth && !it.iuranRosterId.isNullOrBlank() && it.reversedBy.isNullOrBlank()
        }.mapNotNull { it.iuranRosterId }.toSet()
        val fromLocks = iuranLocks.filter { it.iuranMonth == currentMonth }.map { it.rosterId }.toSet()
        fromLedger + fromLocks
    }

    val unpaidCount = remember(directory, paidThisMonthRosterIds) {
        directory.count { it.rosterId !in paidThisMonthRosterIds }
    }

    val finishedTaskCount = remember(assignments, progressMap) {
        assignments.count { progressMap[it.id] == TaskProgressStatus.SELESAI }
    }

    if (showReleaseDialog) {
        ConfirmActionDialog(
            title = "Ganti nama / keluar identitas?",
            message = "Klaim identitas Anda pada perangkat ini akan dilepas sehingga Anda dapat memverifikasi ulang nama dan akhiran NIM.",
            confirmLabel = "Lepas Klaim",
            onConfirm = {
                showReleaseDialog = false
                viewModel.releaseClaim()
            },
            onDismiss = { showReleaseDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Halo, ${viewModel.currentName}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            RoleBadge(role = viewModel.currentRole)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "NIM akhiran ${viewModel.rosterEntry.nimSuffix} • Kelas C",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = { showReleaseDialog = true },
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.testTag("home_change_identity_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ganti nama / keluar")
                        }
                    }
                }
            }
        }

        // Role-specific summary
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Ringkasan ${viewModel.currentRole.label}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    when (viewModel.currentRole) {
                        ClassRole.BENDAHARA, ClassRole.KETUA, ClassRole.WAKIL, ClassRole.ADMIN -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SummaryMetricBox(
                                    title = "Saldo Kas",
                                    value = DomainRules.formatRupiah(balance),
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryMetricBox(
                                    title = "Belum Iuran Bulan Ini",
                                    value = "$unpaidCount orang",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        ClassRole.SEKRETARIS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SummaryMetricBox(
                                    title = "Tugas Aktif",
                                    value = "${assignments.size} tugas",
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryMetricBox(
                                    title = "Pengumuman",
                                    value = "${announcements.size} info",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        ClassRole.PDD -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SummaryMetricBox(
                                    title = "Dokumentasi",
                                    value = "${docs.size} album",
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryMetricBox(
                                    title = "Pengumuman",
                                    value = "${announcements.size} info",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        ClassRole.ANGGOTA -> {
                            Text(
                                text = "Tugas selesai: $finishedTaskCount dari ${assignments.size} tugas",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Status Iuran 6 Bulan Terakhir",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recent6Months.forEach { month ->
                                    val paid = ledger.any {
                                        it.iuranRosterId == viewModel.rosterEntry.id &&
                                            it.iuranMonth == month &&
                                            it.reversedBy.isNullOrBlank()
                                    } || iuranLocks.any {
                                        it.rosterId == viewModel.rosterEntry.id && it.iuranMonth == month
                                    }
                                    Surface(
                                        color = if (paid) CelciusSuccess.copy(alpha = 0.14f) else CelciusDanger.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "${DomainRules.formatShortMonthLabel(month)}: ${if (paid) "Lunas" else "Belum"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (paid) CelciusSuccess else CelciusDanger,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // All-module shortcut chips (read access preserved across every role)
        item {
            Text(
                text = "Akses Cepat Modul Kelas",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            val shortcuts = listOf(
                Triple(ROUTE_PENGUMUMAN, "Pengumuman", Icons.AutoMirrored.Outlined.Announcement),
                Triple(ROUTE_KAS, "Kas", Icons.Outlined.AccountBalanceWallet),
                Triple(ROUTE_IURAN, "Iuran", Icons.Outlined.Payments),
                Triple(ROUTE_KOMUNITAS, "Komunitas", Icons.Outlined.Forum),
                Triple(ROUTE_JADWAL, "Jadwal", Icons.Outlined.CalendarMonth),
                Triple(ROUTE_TUGAS, "Tugas", Icons.AutoMirrored.Outlined.Assignment),
                Triple(ROUTE_DOKUMENTASI, "Dokumentasi", Icons.Outlined.PhotoLibrary),
                Triple(ROUTE_DIREKTORI, "Direktori", Icons.Outlined.Contacts),
                Triple(ROUTE_MATERI, "Materi", Icons.Outlined.MenuBook)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shortcuts.forEach { (route, label, icon) ->
                    AssistChip(
                        onClick = { onNavigateToRoute(route) },
                        label = { Text(label) },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("shortcut_$route")
                    )
                }
            }
        }

        // Latest pinned or recent announcement preview
        if (announcements.isNotEmpty()) {
            item {
                val topAnn = announcements.first()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToRoute(ROUTE_PENGUMUMAN) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (topAnn.pinned) "Pengumuman Disematkan" else "Pengumuman Terbaru",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(topAnn.title, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = topAnn.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricBox(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
