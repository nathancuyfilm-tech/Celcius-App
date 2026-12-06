package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ClassModulesRepository
import com.example.data.EmailNotificationRepository
import com.example.data.IdentityRepository
import com.example.data.RosterRepository
import com.example.data.UserPreferencesRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.notifications.CelciusBackgroundScheduler
import com.example.notifications.CelciusNotificationHelper
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BlockedAccountScreen
import com.example.ui.screens.IdentityClaimScreen
import com.example.ui.screens.MainShellScreen
import com.example.ui.theme.CelciusTheme
import com.example.viewmodel.CelciusMainViewModel
import com.example.viewmodel.ClaimGateState
import com.example.viewmodel.ClaimViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    private var pendingNotificationRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CelciusNotificationHelper.ensureChannels(applicationContext)
        pendingNotificationRoute = extractRoute(intent)
        enableEdgeToEdge()
        setContent {
            CelciusTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CelciusAppRoot(
                        pendingNotificationRoute = pendingNotificationRoute,
                        onConsumePendingRoute = { pendingNotificationRoute = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val route = extractRoute(intent)
        if (!route.isNullOrBlank()) {
            pendingNotificationRoute = route
        }
    }

    private fun extractRoute(intent: Intent?): String? {
        return intent?.getStringExtra(CelciusNotificationHelper.EXTRA_TARGET_ROUTE)
            ?.takeIf { it.isNotBlank() }
    }
}

@Composable
fun CelciusAppRoot(
    pendingNotificationRoute: String? = null,
    onConsumePendingRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val db = remember(appContext) {
        val databaseId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(databaseId)
    }

    val identityRepository = remember(db) { IdentityRepository(db = db) }
    val rosterRepository = remember(db) { RosterRepository(db = db) }
    val modulesRepository = remember(db) { ClassModulesRepository(db = db) }
    val emailRepository = remember(db) { EmailNotificationRepository(db = db) }
    val prefsRepository = remember(appContext) { UserPreferencesRepository(appContext) }

    val authUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    val handleSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope
        )
    }

    val user = authUser
    LaunchedEffect(user == null) {
        if (user == null) {
            CelciusBackgroundScheduler.cancelPeriodicSync(appContext)
            CelciusBackgroundScheduler.scheduleLocalReminders(appContext, emptyList())
        }
    }

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateFlow updates automatically */ })
    } else {
        key(user.uid) {
            val claimViewModel: ClaimViewModel = viewModel(
                key = "claim_${user.uid}",
                factory = viewModelFactory {
                    initializer {
                        ClaimViewModel(
                            identityRepository = identityRepository,
                            currentUserId = user.uid
                        )
                    }
                }
            )

            val gateState by claimViewModel.gateState.collectAsStateWithLifecycle()
            val actionLoading by claimViewModel.actionLoading.collectAsStateWithLifecycle()
            val actionMessage by claimViewModel.actionMessage.collectAsStateWithLifecycle()
            val actionError by claimViewModel.actionError.collectAsStateWithLifecycle()

            when (val gate = gateState) {
                is ClaimGateState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        contentAlignment = Alignment.Center
                    ) {
                        LoadingStateView("Memeriksa verifikasi identitas kelas...")
                    }
                }

                is ClaimGateState.Blocked -> {
                    BlockedAccountScreen(
                        blocked = gate.blockedUser,
                        onSignOut = handleSignOut
                    )
                }

                is ClaimGateState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ErrorStateView(message = gate.message)
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(onClick = handleSignOut) {
                            Text("Keluar Akun Google")
                        }
                    }
                }

                is ClaimGateState.NeedsClaim -> {
                    IdentityClaimScreen(
                        userEmail = user.email,
                        needsBootstrap = gate.needsBootstrap,
                        infoBanner = gate.infoBanner,
                        isLoading = actionLoading,
                        errorMessage = actionError,
                        successMessage = actionMessage,
                        onClaim = { name, nim -> claimViewModel.submitClaim(name, nim) },
                        onBootstrap = { cls, adminName, adminNim ->
                            claimViewModel.bootstrapClass(cls, adminName, adminNim)
                        },
                        onSignOut = handleSignOut
                    )
                }

                is ClaimGateState.Claimed -> {
                    key("${user.uid}:${gate.roster.id}:${gate.roster.role}") {
                        val mainViewModel: CelciusMainViewModel = viewModel(
                            key = "main_${user.uid}_${gate.roster.id}_${gate.roster.role}",
                            factory = viewModelFactory {
                                initializer {
                                    CelciusMainViewModel(
                                        appContext = appContext,
                                        identityRepository = identityRepository,
                                        rosterRepository = rosterRepository,
                                        modulesRepository = modulesRepository,
                                        emailRepository = emailRepository,
                                        prefsRepository = prefsRepository,
                                        currentUserId = user.uid,
                                        currentUserEmail = user.email,
                                        className = gate.classConfig?.className ?: "Kelas C",
                                        rosterEntry = gate.roster
                                    )
                                }
                            }
                        )

                        MainShellScreen(
                            viewModel = mainViewModel,
                            className = gate.classConfig?.className ?: "Kelas C",
                            userEmail = user.email,
                            pendingNotificationRoute = pendingNotificationRoute,
                            onConsumePendingRoute = onConsumePendingRoute,
                            onSignOut = handleSignOut
                        )
                    }
                }
            }
        }
    }
}
