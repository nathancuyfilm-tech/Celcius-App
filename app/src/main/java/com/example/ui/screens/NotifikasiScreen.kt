package com.example.ui.screens

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.EmailNotificationRepository
import com.example.domain.DomainRules
import com.example.domain.Permission
import com.example.domain.UiState
import com.example.notifications.AppNotificationItem
import com.example.notifications.CelciusBackgroundScheduler
import com.example.notifications.CelciusNotificationHelper
import com.example.notifications.NotificationCategory
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.CelciusDanger
import com.example.ui.theme.CelciusSuccess
import com.example.ui.theme.CelciusWarning
import com.example.viewmodel.CelciusMainViewModel
import com.google.firebase.Timestamp
import java.util.Date

@Composable
fun NotifikasiScreen(
    viewModel: CelciusMainViewModel,
    onNavigateToRoute: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by viewModel.notificationSettings.collectAsStateWithLifecycle()
    val inbox by viewModel.notificationInbox.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val lastBackgroundSync by viewModel.lastBackgroundSync.collectAsStateWithLifecycle()
    val myEmailSubState by viewModel.myEmailSubscriptionState.collectAsStateWithLifecycle()
    val emailWebhookConfigState by viewModel.emailWebhookConfigState.collectAsStateWithLifecycle()
    val canManageEmailWebhook = viewModel.currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)

    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    var hasOsPermission by remember {
        mutableStateOf(CelciusNotificationHelper.hasNotificationPermission(context))
    }
    var isIgnoringBatteryOpt by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerManager != null) {
                runCatching { powerManager.isIgnoringBatteryOptimizations(context.packageName) }
                    .getOrDefault(true)
            } else {
                true
            }
        )
    }
    var canExactAlarms by remember {
        mutableStateOf(CelciusBackgroundScheduler.canScheduleExactReminders(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOsPermission = CelciusNotificationHelper.hasNotificationPermission(context)
                isIgnoringBatteryOpt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerManager != null) {
                    runCatching { powerManager.isIgnoringBatteryOptimizations(context.packageName) }
                        .getOrDefault(true)
                } else {
                    true
                }
                canExactAlarms = CelciusBackgroundScheduler.canScheduleExactReminders(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasOsPermission = granted && CelciusNotificationHelper.hasNotificationPermission(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (hasOsPermission) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = if (hasOsPermission) CelciusSuccess else CelciusDanger
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Status Notifikasi HP", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (hasOsPermission) "Izin sistem aktif" else "Izin notifikasi belum aktif",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            color = (if (hasOsPermission) CelciusSuccess else CelciusDanger).copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (hasOsPermission) "Aktif" else "Nonaktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasOsPermission) CelciusSuccess else CelciusDanger,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (!hasOsPermission) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Button(
                                    onClick = {
                                        viewModel.markPermissionPrompted()
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("grant_notification_permission_button")
                                ) {
                                    Text("Aktifkan Izin")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    runCatching { context.startActivity(intent) }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_notification_settings_button")
                            ) {
                                Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Setelan HP")
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.sendTestNotification() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("test_notification_button")
                            ) {
                                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Kirim Notifikasi Uji Coba")
                            }
                            OutlinedButton(
                                onClick = { viewModel.scheduleDelayedTestNotification() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("test_delayed_notification_button")
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Uji Saat Keluar (10 detik)")
                            }
                        }
                    }
                }
            }
        }

        item {
            val myEmail = viewModel.currentUserEmail.orEmpty()
            val hasValidEmail = EmailNotificationRepository.isValidEmailAddress(myEmail)
            val remoteSub = (myEmailSubState as? UiState.Success)?.data
            val emailEnabled = hasValidEmail && (remoteSub?.enabled ?: true)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (emailEnabled) Icons.Outlined.MarkEmailRead else Icons.Outlined.Email,
                                contentDescription = null,
                                tint = if (emailEnabled) CelciusSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Notifikasi Email", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (hasValidEmail) myEmail else "Email login Google belum tersedia",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            color = (if (emailEnabled) CelciusSuccess else CelciusWarning).copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (emailEnabled) "Aktif" else "Nonaktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (emailEnabled) CelciusSuccess else CelciusWarning,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Setiap ada pengumuman, tugas kuliah, atau polling baru di Celcius, pemberitahuan dapat dikirim otomatis ke email Google Anda meski aplikasi sedang ditutup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    NotificationToggleRow(
                        label = "Kirim pemberitahuan ke email saya",
                        subtitle = "Email anggota dijaga privat dan dikirim lewat BCC",
                        checked = emailEnabled,
                        enabled = hasValidEmail,
                        testTag = "notif_email_switch",
                        onCheckedChange = { checked -> viewModel.toggleEmailNotifications(checked) }
                    )
                }
            }
        }

        if (canManageEmailWebhook) {
            item {
                val remoteWebhook = (emailWebhookConfigState as? UiState.Success)?.data
                var webhookUrlInput by rememberSaveable { mutableStateOf("") }
                var secretInput by rememberSaveable { mutableStateOf("celcius2026") }
                var webhookEnabled by rememberSaveable { mutableStateOf(true) }
                var hasSyncedWebhook by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(remoteWebhook) {
                    if (remoteWebhook != null && !hasSyncedWebhook) {
                        webhookUrlInput = remoteWebhook.webhookUrl
                        secretInput = remoteWebhook.secret
                        webhookEnabled = remoteWebhook.enabled
                        hasSyncedWebhook = true
                    }
                }

                val isWebhookActive = remoteWebhook?.enabled == true && remoteWebhook.webhookUrl.isNotBlank()
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Outlined.Send,
                                    contentDescription = null,
                                    tint = if (isWebhookActive) CelciusSuccess else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Pengaturan Email Otomatis", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Khusus Admin / Ketua Kelas (via Google Apps Script gratis)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = (if (isWebhookActive) CelciusSuccess else CelciusWarning).copy(alpha = 0.14f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = if (isWebhookActive) "Terhubung" else "Belum Aktif",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isWebhookActive) CelciusSuccess else CelciusWarning,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "Cara aktivasi (1 kali saja):\n" +
                                "1. Buka script.google.com → Project baru.\n" +
                                "2. Tekan \"Salin Skrip Google Apps Script\" di bawah, hapus kode lama, lalu tempel.\n" +
                                "3. Klik Terapkan (Deploy) → Deployment baru → Jenis: Aplikasi Web (Web app).\n" +
                                "4. Atur 'Yang memiliki akses (Who has access)' ke 'Siapa saja (Anyone)'.\n" +
                                "5. Salin URL Web App (/exec) ke kolom di bawah lalu tekan Simpan & Uji.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = webhookUrlInput,
                            onValueChange = { webhookUrlInput = it },
                            label = { Text("URL Web App Google Apps Script") },
                            placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_webhook_url_input")
                        )

                        OutlinedTextField(
                            value = secretInput,
                            onValueChange = { secretInput = it },
                            label = { Text("Kunci Rahasia") },
                            placeholder = { Text("Minimal 4 karakter, harus sama dengan skrip") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_webhook_secret_input")
                        )

                        NotificationToggleRow(
                            label = "Aktifkan pengiriman email otomatis",
                            subtitle = "Kirim email ke anggota setiap ada pengumuman/tugas/polling baru",
                            checked = webhookEnabled,
                            enabled = true,
                            testTag = "email_webhook_enabled_switch",
                            onCheckedChange = { checked -> webhookEnabled = checked }
                        )

                        OutlinedButton(
                            onClick = {
                                val script = EmailNotificationRepository.buildAppsScriptTemplate(secretInput)
                                clipboardManager.setText(AnnotatedString(script))
                                Toast.makeText(
                                    context,
                                    "Skrip Google Apps Script disalin ke clipboard.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("copy_apps_script_button")
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Salin Skrip Google Apps Script")
                        }

                        Button(
                            onClick = {
                                viewModel.saveEmailWebhookAndTest(
                                    webhookUrl = webhookUrlInput,
                                    secret = secretInput,
                                    enabled = webhookEnabled,
                                    sendTest = true
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_test_email_webhook_button")
                        ) {
                            Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Simpan & Uji Kirim Email")
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.saveEmailWebhookAndTest(
                                    webhookUrl = webhookUrlInput,
                                    secret = secretInput,
                                    enabled = webhookEnabled,
                                    sendTest = false
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_email_webhook_button")
                        ) {
                            Text("Simpan Pengaturan Saja")
                        }
                    }
                }
            }
        }

        item {
            val (lastSyncMillis, lastSyncStatus) = lastBackgroundSync
            val syncTimeLabel = if (lastSyncMillis > 0L) {
                DomainRules.formatWibDateTime(Timestamp(Date(lastSyncMillis)))
            } else {
                "Menunggu sinkronisasi berkala pertama"
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val isReady = isIgnoringBatteryOpt && canExactAlarms
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = null,
                                tint = if (isReady) CelciusSuccess else CelciusWarning
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Latar Belakang & Baterai", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = when {
                                        !canExactAlarms -> "Izin Alarm & Pengingat belum aktif"
                                        !isIgnoringBatteryOpt -> "Penghemat baterai dapat menunda notif"
                                        else -> "Baterai & alarm tepat waktu aktif"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            color = (if (isReady) CelciusSuccess else CelciusWarning).copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (isReady) "Optimal" else "Perlu Diatur",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isReady) CelciusSuccess else CelciusWarning,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val manufacturer = remember { Build.MANUFACTURER.orEmpty().lowercase() }
                    val isOemStrict = remember(manufacturer) {
                        manufacturer in setOf("xiaomi", "redmi", "poco", "oppo", "realme", "vivo", "oneplus", "infinix", "tecno")
                    }
                    Text(
                        text = buildString {
                            append("Pengingat deadline & jadwal memakai Alarm HP ")
                            append(if (canExactAlarms) "(tepat waktu aktif). " else "(waktu perkiraan sistem). ")
                            append("Info pengumuman/tugas baru dari teman dicek otomatis oleh Alarm & sistem setiap ±15 menit saat aplikasi ditutup (untuk push instan 1 detik diperlukan server Cloud Functions/FCM).")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isOemStrict) {
                        Text(
                            text = "Tips HP ${Build.MANUFACTURER}: aktifkan Mulai Otomatis (Autostart) & Penghemat baterai: Tidak dibatasi. Jika ingin menggeser buang dari Recent Apps tapi tetap menerima alarm lokal, kunci kartu aplikasi Celcius di Recent Apps (ikon gembok).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = buildString {
                            append("Sinkronisasi latar belakang terakhir: ")
                            append(syncTimeLabel)
                            if (lastSyncStatus.isNotBlank()) {
                                append(" ($lastSyncStatus)")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.syncNowFromServer() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_now_button")
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cek Info Baru Sekarang")
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarms) {
                            Button(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    val launched = runCatching { context.startActivity(intent) }.isSuccess
                                    if (!launched) {
                                        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                        runCatching { context.startActivity(fallback) }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("exact_alarm_settings_button")
                            ) {
                                Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Izinkan Alarm & Pengingat")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("battery_optimization_settings_button")
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Atur Baterai (Pilih Tidak Dibatasi)")
                        }
                        if (isOemStrict) {
                            OutlinedButton(
                                onClick = { openOemAutostartOrAppDetails(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("autostart_settings_button")
                            ) {
                                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Aktifkan Mulai Otomatis (Autostart)")
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Preferensi Pengingat", style = MaterialTheme.typography.titleMedium)
                    NotificationToggleRow(
                        label = "Aktifkan semua notifikasi",
                        subtitle = "Terima info kelas & pengingat otomatis",
                        checked = settings.notificationsEnabled,
                        enabled = true,
                        testTag = "notif_master_switch",
                        onCheckedChange = { checked ->
                            viewModel.updateNotificationSettings { it.copy(notificationsEnabled = checked) }
                        }
                    )
                    HorizontalDivider()
                    NotificationToggleRow(
                        label = "Pengumuman baru",
                        subtitle = "Info dan pengumuman disematkan dari pengurus",
                        checked = settings.announcementsEnabled,
                        enabled = settings.notificationsEnabled,
                        testTag = "notif_announcements_switch",
                        onCheckedChange = { checked ->
                            viewModel.updateNotificationSettings { it.copy(announcementsEnabled = checked) }
                        }
                    )
                    NotificationToggleRow(
                        label = "Tugas baru",
                        subtitle = "Pemberitahuan saat ada tugas kuliah baru",
                        checked = settings.assignmentsEnabled,
                        enabled = settings.notificationsEnabled,
                        testTag = "notif_assignments_switch",
                        onCheckedChange = { checked ->
                            viewModel.updateNotificationSettings { it.copy(assignmentsEnabled = checked) }
                        }
                    )
                    NotificationToggleRow(
                        label = "Pengingat tenggat tugas",
                        subtitle = "Pengingat H-3, H-2, H-1 hari & H-3 jam sebelum tenggat",
                        checked = settings.deadlineRemindersEnabled,
                        enabled = settings.notificationsEnabled,
                        testTag = "notif_deadline_switch",
                        onCheckedChange = { checked ->
                            viewModel.updateNotificationSettings { it.copy(deadlineRemindersEnabled = checked) }
                        }
                    )
                    NotificationToggleRow(
                        label = "Pengingat jadwal kuliah",
                        subtitle = "Notifikasi 30 menit sebelum kelas dimulai (WIB)",
                        checked = settings.scheduleRemindersEnabled,
                        enabled = settings.notificationsEnabled,
                        testTag = "notif_schedule_switch",
                        onCheckedChange = { checked ->
                            viewModel.updateNotificationSettings { it.copy(scheduleRemindersEnabled = checked) }
                        }
                    )
                    NotificationToggleRow(
                        label = "Polling kelas baru",
                        subtitle = "Ajak memberi suara pada polling kelas aktif",
                        checked = settings.pollsEnabled,
                        enabled = settings.notificationsEnabled,
                        testTag = "notif_polls_switch",
                        onCheckedChange = { checked ->
                            viewModel.updateNotificationSettings { it.copy(pollsEnabled = checked) }
                        }
                    )
                    NotificationToggleRow(
                        label = "Diskusi forum baru",
                        subtitle = "Notifikasi setiap ada topik forum baru",
                        checked = settings.forumEnabled,
                        enabled = settings.notificationsEnabled,
                        testTag = "notif_forum_switch",
                        onCheckedChange = { checked ->
                            viewModel.updateNotificationSettings { it.copy(forumEnabled = checked) }
                        }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (unreadCount > 0) "Aktivitas & Pengingat ($unreadCount baru)" else "Aktivitas & Pengingat",
                    style = MaterialTheme.typography.titleMedium
                )
                if (unreadCount > 0) {
                    TextButton(
                        onClick = { viewModel.markAllNotificationsRead() },
                        modifier = Modifier.testTag("mark_all_read_button")
                    ) {
                        Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tandai dibaca")
                    }
                }
            }
        }

        if (inbox.isEmpty()) {
            item {
                EmptyStateView(
                    title = "Belum ada aktivitas terbaru",
                    subtitle = "Pengumuman baru, pengingat tenggat tugas, jadwal hari ini, dan polling akan tampil di sini.",
                    icon = Icons.Outlined.NotificationsNone
                )
            }
        } else {
            items(inbox, key = { it.id }) { item ->
                NotificationInboxCard(
                    item = item,
                    onClick = {
                        viewModel.markNotificationRead(item.id)
                        onNavigateToRoute(item.targetRoute)
                    }
                )
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun NotificationInboxCard(
    item: AppNotificationItem,
    onClick: () -> Unit
) {
    val icon: ImageVector = when (item.category) {
        NotificationCategory.ANNOUNCEMENT -> Icons.AutoMirrored.Outlined.Announcement
        NotificationCategory.ASSIGNMENT -> Icons.AutoMirrored.Outlined.Assignment
        NotificationCategory.DEADLINE -> Icons.Outlined.Alarm
        NotificationCategory.SCHEDULE -> Icons.Outlined.CalendarMonth
        NotificationCategory.POLL -> Icons.Outlined.HowToVote
        NotificationCategory.FORUM -> Icons.Outlined.Forum
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("notif_item_${item.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isUnread) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = item.category.label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (item.isUnread) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (item.isUnread) FontWeight.Bold else FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.timestampLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun openOemAutostartOrAppDetails(context: Context) {
    val candidates = listOf(
        Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
        Intent().setComponent(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
        ),
        Intent().setComponent(
            ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity"
            )
        ),
        Intent().setComponent(
            ComponentName(
                "com.oplus.safecenter",
                "com.oplus.safecenter.permission.startup.StartupAppListActivity"
            )
        ),
        Intent().setComponent(
            ComponentName(
                "com.iqoo.secure",
                "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
            )
        ),
        Intent().setComponent(
            ComponentName(
                "com.vivo.permissionmanager",
                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
            )
        )
    )

    for (candidate in candidates) {
        val launched = runCatching {
            candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(candidate)
        }.isSuccess
        if (launched) return
    }

    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    runCatching { context.startActivity(fallback) }
}

