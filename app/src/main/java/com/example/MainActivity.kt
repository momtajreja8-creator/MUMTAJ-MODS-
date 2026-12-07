package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.PrivateNoteRepository
import com.example.data.authStateFlow
import com.example.data.signOut
import com.example.security.VaultSecurityManager
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.VaultAppsScreen
import com.example.ui.screens.VaultHomeScreen
import com.example.ui.screens.VaultLockScreen
import com.example.ui.theme.VaultNoteTheme
import com.example.ui.viewmodel.VaultLockUiState
import com.example.ui.viewmodel.VaultViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_VAULT_LIST = "vault_list"
const val ROUTE_VAULT_APPS = "vault_apps"
const val ROUTE_NOTE_EDITOR = "note_editor"

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VaultNoteTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedVaultHost(
                currentUserId = user.uid,
                userEmail = user.email,
            )
        }
    }
}

@Composable
private fun AuthenticatedVaultHost(
    currentUserId: String,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: VaultViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VaultViewModel(
                    repository = PrivateNoteRepository(db),
                    securityManager = VaultSecurityManager(app),
                    currentUserId = currentUserId,
                )
            }
        },
    )

    val lockState by viewModel.lockState.collectAsStateWithLifecycle()
    val securityPrefs by viewModel.securityPrefs.collectAsStateWithLifecycle()
    val lockError by viewModel.lockError.collectAsStateWithLifecycle()
    val cooldownSeconds by viewModel.cooldownSeconds.collectAsStateWithLifecycle()

    var isBiometricPromptActive by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isBiometricPromptActive) {
                viewModel.onAppBackgrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val performSignOut: () -> Unit = {
        viewModel.lockVault()
        signOut(credentialManager = credentialManager, scope = scope)
    }

    when (lockState) {
        VaultLockUiState.LoadingPrefs -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        VaultLockUiState.SetupPin,
        VaultLockUiState.ConfirmSetupPin,
        VaultLockUiState.Locked -> {
            VaultLockScreen(
                lockState = lockState,
                userEmail = userEmail,
                biometricEnabled = securityPrefs?.biometricEnabled ?: true,
                errorMessage = lockError,
                cooldownSeconds = cooldownSeconds,
                onSubmitSetupPin = { viewModel.submitSetupPin(it) },
                onSubmitConfirmSetupPin = { viewModel.submitConfirmSetupPin(it) },
                onCancelSetupConfirm = { viewModel.cancelSetupConfirm() },
                onSubmitUnlockPin = { viewModel.submitUnlockPin(it) },
                onBiometricSuccess = { viewModel.unlockWithBiometric() },
                onClearError = { viewModel.clearLockError() },
                onSignOut = performSignOut,
                onBiometricPromptVisibilityChange = { active ->
                    isBiometricPromptActive = active
                },
            )
        }
        VaultLockUiState.Unlocked -> {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route

            val bottomNavBar: @Composable () -> Unit = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    windowInsets = WindowInsets.navigationBars,
                ) {
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_VAULT_LIST,
                        onClick = {
                            navController.navigate(ROUTE_VAULT_LIST) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_description),
                                contentDescription = "Private Notes",
                            )
                        },
                        label = { Text("Notes") },
                        modifier = Modifier.testTag("nav_tab_notes"),
                    )
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_VAULT_APPS,
                        onClick = {
                            navController.navigate(ROUTE_VAULT_APPS) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_apps),
                                contentDescription = "Private Apps",
                            )
                        },
                        label = { Text("Apps") },
                        modifier = Modifier.testTag("nav_tab_apps"),
                    )
                }
            }

            NavHost(
                navController = navController,
                startDestination = ROUTE_VAULT_LIST,
            ) {
                composable(ROUTE_VAULT_LIST) {
                    VaultHomeScreen(
                        viewModel = viewModel,
                        userEmail = userEmail,
                        bottomBar = bottomNavBar,
                        onCreateNote = { navController.navigate("$ROUTE_NOTE_EDITOR?noteId=") },
                        onOpenNote = { noteId -> navController.navigate("$ROUTE_NOTE_EDITOR?noteId=$noteId") },
                        onSignOut = performSignOut,
                    )
                }
                composable(ROUTE_VAULT_APPS) {
                    VaultAppsScreen(
                        viewModel = viewModel,
                        userEmail = userEmail,
                        bottomBar = bottomNavBar,
                        onSignOut = performSignOut,
                    )
                }
                composable(
                    route = "$ROUTE_NOTE_EDITOR?noteId={noteId}",
                    arguments = listOf(
                        navArgument("noteId") {
                            type = NavType.StringType
                            defaultValue = ""
                            nullable = true
                        }
                    ),
                ) { backStackEntry ->
                    val noteId = backStackEntry.arguments?.getString("noteId")?.takeIf { it.isNotBlank() }
                    NoteEditorScreen(
                        noteId = noteId,
                        viewModel = viewModel,
                        onNavigateBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
