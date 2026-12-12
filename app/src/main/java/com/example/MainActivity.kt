package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.GeminiAiService
import com.example.data.audio.LiveSpeechEngine
import com.example.data.audio.NativeTtsEngine
import com.example.data.firebase.FirestoreRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.local.UserPreferencesRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.DialogueScreen
import com.example.ui.screens.DocumentAnalyzerScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveTranslatorScreen
import com.example.ui.screens.MapsExploreScreen
import com.example.ui.theme.VocaLiveTheme
import com.example.ui.viewmodel.VocaLiveViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

const val ROUTE_LIVE = "live"
const val ROUTE_DIALOGUE = "dialogue"
const val ROUTE_DOCS = "docs"
const val ROUTE_EXPLORE = "explore"
const val ROUTE_HISTORY = "history"

private data class VocaLiveDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val destinations = listOf(
    VocaLiveDestination(
        route = ROUTE_LIVE,
        labelRes = R.string.nav_live,
        selectedIcon = Icons.Rounded.Translate,
        unselectedIcon = Icons.Outlined.Translate,
        testTag = "nav_item_live"
    ),
    VocaLiveDestination(
        route = ROUTE_DIALOGUE,
        labelRes = R.string.nav_dialogue,
        selectedIcon = Icons.Rounded.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        testTag = "nav_item_dialogue"
    ),
    VocaLiveDestination(
        route = ROUTE_DOCS,
        labelRes = R.string.nav_docs,
        selectedIcon = Icons.Rounded.Description,
        unselectedIcon = Icons.Outlined.Description,
        testTag = "nav_item_docs"
    ),
    VocaLiveDestination(
        route = ROUTE_EXPLORE,
        labelRes = R.string.nav_explore,
        selectedIcon = Icons.Rounded.Map,
        unselectedIcon = Icons.Outlined.Map,
        testTag = "nav_item_explore"
    ),
    VocaLiveDestination(
        route = ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_item_history"
    )
)

private fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val auth = Firebase.auth
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    awaitClose { auth.removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run immediately after super.onCreate before any Firebase SDK operations or setContent.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            VocaLiveRoot()
        }
    }
}

@Composable
fun VocaLiveRoot() {
    val context = LocalContext.current
    val currentUser by remember { authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val prefsRepo = remember(context) { UserPreferencesRepository(context) }
    val settings by prefsRepo.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.UserSettings()
    )

    VocaLiveTheme(darkTheme = settings.darkTheme) {
        val user = currentUser
        if (user == null) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                AuthScreen(
                    onAuthSuccess = {},
                    modifier = Modifier.padding(innerPadding)
                )
            }
        } else {
            key(user.uid) {
                AuthenticatedVocaLiveShell(user = user)
            }
        }
    }
}

@Composable
private fun AuthenticatedVocaLiveShell(user: FirebaseUser) {
    val viewModel: VocaLiveViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                VocaLiveViewModel(
                    currentUserId = user.uid,
                    firestoreRepository = FirestoreRepository(db, Firebase.auth),
                    aiService = GeminiAiService(),
                    speechEngine = LiveSpeechEngine(app),
                    ttsEngine = NativeTtsEngine(app),
                    preferencesRepository = UserPreferencesRepository(app)
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val docAnalysesState by viewModel.docAnalysesState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == dest.route
                            } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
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
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == dest.route
                            } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_LIVE,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_LIVE) {
                        LiveTranslatorScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            snackbarHostState = snackbarHostState
                        )
                    }
                    composable(ROUTE_DIALOGUE) {
                        DialogueScreen(
                            uiState = uiState,
                            viewModel = viewModel
                        )
                    }
                    composable(ROUTE_DOCS) {
                        DocumentAnalyzerScreen(
                            uiState = uiState,
                            docAnalysesState = docAnalysesState,
                            viewModel = viewModel
                        )
                    }
                    composable(ROUTE_EXPLORE) {
                        MapsExploreScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            snackbarHostState = snackbarHostState
                        )
                    }
                    composable(ROUTE_HISTORY) {
                        HistoryScreen(
                            uiState = uiState,
                            historyState = historyState,
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }
}
