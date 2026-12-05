package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.ClassRole
import com.example.domain.Permission
import com.example.notifications.CelciusNotificationHelper
import com.example.ui.components.CelciusTopBar
import com.example.ui.components.EmptyStateView
import com.example.viewmodel.CelciusMainViewModel

const val ROUTE_BERANDA = "beranda"
const val ROUTE_JADWAL = "jadwal"
const val ROUTE_TUGAS = "tugas"
const val ROUTE_KOMUNITAS = "komunitas"
const val ROUTE_POLLING = "polling"
const val ROUTE_PROFIL = "profil"
const val ROUTE_KAS = "kas"
const val ROUTE_IURAN = "iuran"
const val ROUTE_PENGUMUMAN = "pengumuman"
const val ROUTE_MATERI = "materi"
const val ROUTE_DOKUMENTASI = "dokumentasi"
const val ROUTE_KELOLA = "kelola"
const val ROUTE_DIREKTORI = "direktori"
const val ROUTE_STRUKTUR_KELAS = "struktur_kelas"
const val ROUTE_PERAN_AKSES = "peran_akses"
const val ROUTE_NOTIFIKASI = "notifikasi"

private data class NavTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private fun navItemsForRole(role: ClassRole): List<NavTabItem> {
    val home = NavTabItem(ROUTE_BERANDA, "Beranda", Icons.Outlined.Home)
    val jadwal = NavTabItem(ROUTE_JADWAL, "Jadwal", Icons.Outlined.CalendarMonth)
    val tugas = NavTabItem(ROUTE_TUGAS, "Tugas", Icons.AutoMirrored.Outlined.Assignment)
    val profil = NavTabItem(ROUTE_PROFIL, "Profil", Icons.Outlined.Person)
    val pengumuman = NavTabItem(ROUTE_PENGUMUMAN, "Info", Icons.AutoMirrored.Outlined.Announcement)

    return when (role) {
        ClassRole.ANGGOTA -> listOf(
            home,
            jadwal,
            tugas,
            NavTabItem(ROUTE_KOMUNITAS, "Komunitas", Icons.Outlined.Forum),
            profil
        )
        ClassRole.BENDAHARA -> listOf(
            home,
            jadwal,
            NavTabItem(ROUTE_KAS, "Kas", Icons.Outlined.AccountBalanceWallet),
            NavTabItem(ROUTE_IURAN, "Iuran", Icons.Outlined.Payments),
            profil
        )
        ClassRole.SEKRETARIS -> listOf(
            home,
            jadwal,
            tugas,
            pengumuman,
            profil
        )
        ClassRole.PDD -> listOf(
            home,
            pengumuman,
            NavTabItem(ROUTE_MATERI, "Materi", Icons.AutoMirrored.Outlined.MenuBook),
            NavTabItem(ROUTE_DOKUMENTASI, "Dokumentasi", Icons.Outlined.PhotoLibrary),
            profil
        )
        ClassRole.KETUA, ClassRole.WAKIL, ClassRole.ADMIN -> listOf(
            home,
            jadwal,
            tugas,
            NavTabItem(ROUTE_KELOLA, "Kelola", Icons.Outlined.Build),
            profil
        )
    }
}

private fun titleForRoute(route: String?, className: String): Pair<String, String?> {
    return when (route) {
        ROUTE_BERANDA -> "CELCIUS" to className
        ROUTE_JADWAL -> "Jadwal Kuliah" to "Waktu Indonesia Barat (WIB)"
        ROUTE_TUGAS -> "Daftar Tugas" to "Progres pribadi terjaga"
        ROUTE_KOMUNITAS -> "Komunitas" to "Forum & Polling kelas"
        ROUTE_POLLING -> "Polling Kelas" to "Satu suara per anggota"
        ROUTE_PROFIL -> "Profil Saya" to null
        ROUTE_KAS -> "Kas Kelas" to "Transparansi keuangan"
        ROUTE_IURAN -> "Iuran Bulanan" to "Status pembayaran kelas"
        ROUTE_PENGUMUMAN -> "Pengumuman" to "Informasi resmi kelas"
        ROUTE_MATERI -> "Materi Kuliah" to "Referensi belajar (HTTPS)"
        ROUTE_DOKUMENTASI -> "Dokumentasi" to "Album Google Drive & Photos"
        ROUTE_KELOLA -> "Hub Kelola" to "Alat pengurus sesuai peran"
        ROUTE_DIREKTORI -> "Direktori Anggota" to "Daftar resmi kelas"
        ROUTE_STRUKTUR_KELAS -> "Struktur Kelas" to "Daftar kelas & impor CSV"
        ROUTE_PERAN_AKSES -> "Peran & Akses" to "Manajemen peran & blokir akun"
        ROUTE_NOTIFIKASI -> "Notifikasi" to "Pengingat & aktivitas kelas"
        else -> "CELCIUS" to className
    }
}

@Composable
fun MainShellScreen(
    viewModel: CelciusMainViewModel,
    className: String,
    userEmail: String?,
    pendingNotificationRoute: String? = null,
    onConsumePendingRoute: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_BERANDA

    val navItems = remember(viewModel.currentRole) { navItemsForRole(viewModel.currentRole) }
    val primaryRoutes = remember(navItems) { navItems.map { it.route }.toSet() }
    val canNavigateBack = currentRoute !in primaryRoutes && navController.previousBackStackEntry != null

    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val unreadNotifCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val permissionPrompted by viewModel.notificationPermissionPrompted.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var lastSnackbarIsError by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission status reflected dynamically when user opens NotifikasiScreen */ }

    LaunchedEffect(permissionPrompted) {
        if (!permissionPrompted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !CelciusNotificationHelper.hasNotificationPermission(context)
        ) {
            viewModel.markPermissionPrompted()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            lastSnackbarIsError = false
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(errorMessage) {
        val msg = errorMessage
        if (!msg.isNullOrBlank()) {
            lastSnackbarIsError = true
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Long)
            viewModel.clearFeedback()
        }
    }

    val navigateToTab: (String) -> Unit = { targetRoute ->
        if (targetRoute in primaryRoutes) {
            navController.navigate(targetRoute) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(targetRoute) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(pendingNotificationRoute) {
        val target = pendingNotificationRoute
        if (!target.isNullOrBlank()) {
            navigateToTab(target)
            onConsumePendingRoute()
        }
    }

    val (barTitle, barSubtitle) = titleForRoute(currentRoute, className)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column {
                    CelciusTopBar(
                        title = barTitle,
                        subtitle = barSubtitle,
                        canNavigateBack = canNavigateBack,
                        onNavigateBack = { navController.navigateUp() },
                        actions = {
                            if (currentRoute != ROUTE_NOTIFIKASI) {
                                IconButton(
                                    onClick = { navigateToTab(ROUTE_NOTIFIKASI) },
                                    modifier = Modifier.testTag("top_notifications_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadNotifCount > 0) {
                                                Badge {
                                                    Text(
                                                        text = if (unreadNotifCount > 99) "99+" else unreadNotifCount.toString()
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Notifications,
                                            contentDescription = "Notifikasi Kelas"
                                        )
                                    }
                                }
                            }
                        }
                    )
                    if (isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (lastSnackbarIsError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.inverseSurface,
                        contentColor = if (lastSnackbarIsError) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.inverseOnSurface
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route ||
                                (item.route == ROUTE_KOMUNITAS && currentRoute == ROUTE_POLLING)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_${item.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route ||
                                (item.route == ROUTE_KOMUNITAS && currentRoute == ROUTE_POLLING)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_${item.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_BERANDA
                    ) {
                        composable(ROUTE_BERANDA) {
                            BerandaScreen(
                                viewModel = viewModel,
                                onNavigateToRoute = navigateToTab
                            )
                        }
                        composable(ROUTE_JADWAL) {
                            JadwalScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_TUGAS) {
                            TugasScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_KOMUNITAS) {
                            KomunitasScreen(viewModel = viewModel, initialTab = 0)
                        }
                        composable(ROUTE_POLLING) {
                            KomunitasScreen(viewModel = viewModel, initialTab = 1)
                        }
                        composable(ROUTE_KAS) {
                            KasScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_IURAN) {
                            IuranScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_PENGUMUMAN) {
                            PengumumanScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_MATERI) {
                            MateriScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_DOKUMENTASI) {
                            DokumentasiScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_DIREKTORI) {
                            DirektoriScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_PROFIL) {
                            ProfilScreen(
                                viewModel = viewModel,
                                userEmail = userEmail,
                                onOpenNotifications = { navigateToTab(ROUTE_NOTIFIKASI) },
                                onSignOut = onSignOut
                            )
                        }
                        composable(ROUTE_NOTIFIKASI) {
                            NotifikasiScreen(
                                viewModel = viewModel,
                                onNavigateToRoute = navigateToTab
                            )
                        }
                        composable(ROUTE_KELOLA) {
                            KelolaHubScreen(
                                viewModel = viewModel,
                                onNavigateToRoute = navigateToTab
                            )
                        }
                        composable(ROUTE_STRUKTUR_KELAS) {
                            if (viewModel.currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)) {
                                StrukturKelasScreen(viewModel = viewModel)
                            } else {
                                EmptyStateView(
                                    title = "Akses Dibatasi",
                                    subtitle = "Hanya Ketua atau Admin yang dapat mengelola struktur daftar kelas."
                                )
                            }
                        }
                        composable(ROUTE_PERAN_AKSES) {
                            if (viewModel.currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)) {
                                PeranAksesScreen(viewModel = viewModel)
                            } else {
                                EmptyStateView(
                                    title = "Akses Dibatasi",
                                    subtitle = "Hanya Ketua atau Admin yang dapat mengatur peran dan akses akun."
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
