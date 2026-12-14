package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.BlitzFireRepository
import com.example.data.GameMode
import com.example.data.PlayerProfile
import com.example.ui.ArsenalScreen
import com.example.ui.AuthScreen
import com.example.ui.BlitzFireViewModel
import com.example.ui.CombatArenaScreen
import com.example.ui.LeaderboardScreen
import com.example.ui.LobbyScreen
import com.example.ui.MultiplayerScreen
import com.example.ui.UiState
import com.example.ui.signOutUser
import com.example.ui.theme.BlitzFireTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_LOBBY = "lobby"
const val ROUTE_MULTIPLAYER = "multiplayer"
const val ROUTE_ARSENAL = "arsenal"
const val ROUTE_RANKS = "ranks"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BlitzFireTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedShell(
                currentUserId = uid,
                onSignedOut = { currentUser = null },
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BlitzFireViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                BlitzFireViewModel(BlitzFireRepository(db), currentUserId)
            }
        },
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val openRoomsState by viewModel.openRoomsState.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoomState.collectAsStateWithLifecycle()
    val roomEvents by viewModel.roomEventsState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val matchHistoryState by viewModel.matchHistoryState.collectAsStateWithLifecycle()
    val isInSoloMatch by viewModel.isInSoloMatch.collectAsStateWithLifecycle()
    val isInMultiplayerMatch by viewModel.isInMultiplayerMatch.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    // Auto-enter multiplayer match when host switches room status to PLAYING
    LaunchedEffect(activeRoom?.status) {
        if (activeRoom?.status == "PLAYING" && !isInMultiplayerMatch) {
            viewModel.enterStartedMultiplayerMatch()
        }
    }

    val activeProfile = (profileState as? UiState.Success)?.data ?: PlayerProfile(
        id = currentUserId,
        userId = currentUserId,
        callsign = "Striker",
    )

    // Full-Screen Combat Mode
    if (isInSoloMatch || isInMultiplayerMatch) {
        val combatMode = if (isInMultiplayerMatch && activeRoom != null) {
            if (activeRoom!!.mode == "CLASH_SQUAD") GameMode.CLASH_SQUAD else GameMode.BATTLE_ROYALE
        } else {
            selectedMode
        }
        CombatArenaScreen(
            mode = combatMode,
            profile = activeProfile,
            currentUserId = currentUserId,
            activeRoom = if (isInMultiplayerMatch) activeRoom else null,
            roomEvents = roomEvents,
            onSyncPlayerState = viewModel::syncPlayerStateInRoom,
            onSyncZone = viewModel::syncZoneInRoom,
            onPostRoomEvent = viewModel::postEventInRoom,
            onFinishRoomMatch = viewModel::finishMultiplayerRoom,
            onMatchCompleted = viewModel::recordMatchCompleted,
            onExitMatch = {
                viewModel.exitCombatMatch()
                if (isInMultiplayerMatch) {
                    viewModel.leaveActiveRoom()
                }
            },
        )
        return
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_LOBBY

    val tabs = remember {
        listOf(
            NavTab(ROUTE_LOBBY, "Lobby", Icons.Filled.Home, Icons.Outlined.Home, "nav_lobby"),
            NavTab(ROUTE_MULTIPLAYER, "Squads", Icons.Filled.Groups, Icons.Outlined.Groups, "nav_multiplayer"),
            NavTab(ROUTE_ARSENAL, "Arsenal", Icons.Filled.Shield, Icons.Outlined.Shield, "nav_arsenal"),
            NavTab(ROUTE_RANKS, "Ranks", Icons.Filled.EmojiEvents, Icons.Outlined.EmojiEvents, "nav_ranks"),
        )
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openRoomsCount = (openRoomsState as? UiState.Success)?.data?.size ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_LOBBY,
                    ) {
                        composable(ROUTE_LOBBY) {
                            LobbyScreen(
                                profileState = profileState,
                                selectedMode = selectedMode,
                                openRoomsCount = openRoomsCount,
                                onSelectMode = viewModel::selectMode,
                                onDeployMatch = viewModel::startSoloMatch,
                                onOpenMultiplayer = { navigateToTab(ROUTE_MULTIPLAYER) },
                                onOpenArsenal = { navigateToTab(ROUTE_ARSENAL) },
                            )
                        }
                        composable(ROUTE_MULTIPLAYER) {
                            MultiplayerScreen(
                                currentUserId = currentUserId,
                                openRoomsState = openRoomsState,
                                activeRoom = activeRoom,
                                isBusy = isBusy,
                                onCreateRoom = viewModel::createMultiplayerRoom,
                                onJoinRoom = viewModel::joinMultiplayerRoom,
                                onJoinByCode = viewModel::joinRoomByCode,
                                onLeaveRoom = viewModel::leaveActiveRoom,
                                onToggleReady = viewModel::toggleReadyInRoom,
                                onStartMatch = viewModel::startMultiplayerMatch,
                            )
                        }
                        composable(ROUTE_ARSENAL) {
                            ArsenalScreen(
                                profileState = profileState,
                                isBusy = isBusy,
                                onSaveLoadout = viewModel::saveLoadout,
                            )
                        }
                        composable(ROUTE_RANKS) {
                            LeaderboardScreen(
                                currentUserId = currentUserId,
                                leaderboardState = leaderboardState,
                                matchHistoryState = matchHistoryState,
                                onSignOut = {
                                    signOutUser(credentialManager, scope, onSignOutComplete = onSignedOut)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
