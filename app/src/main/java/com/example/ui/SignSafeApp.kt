package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ai.ContractAnalysisAiService
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.SignSafeRepository
import com.example.ui.components.AllowanceModalSheet
import com.example.ui.components.BrandedSplashOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.ScanningScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.theme.ChampagneBright
import com.example.ui.theme.ChampagneContainer
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IvoryMuted
import com.example.ui.theme.IvoryPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleGoldBorder
import com.example.viewmodel.ScanUiState
import com.example.viewmodel.SignSafeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable
data object UploadRoute

@Serializable
data object ScanningRoute

@Serializable
data object ResultsRoute

@Serializable
data object HistoryRoute

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var showSplash by rememberSaveable { mutableStateOf(true) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (user == null) {
            AuthScreen(onAuthSuccess = { /* AuthStateListener transitions automatically */ })
        } else {
            key(user.uid) {
                SignSafeMainShell(
                    currentUserId = user.uid,
                    userEmail = user.email
                )
            }
        }

        BrandedSplashOverlay(
            visible = showSplash,
            onFinished = { showSplash = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignSafeMainShell(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SignSafeViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SignSafeViewModel(
                    repository = SignSafeRepository(db),
                    aiService = ContractAnalysisAiService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val quotaState by viewModel.quotaState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val selectedReport by viewModel.selectedReport.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    var showAllowanceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    // Automatically move from Scanning -> Results when analysis succeeds
    LaunchedEffect(scanState) {
        if (scanState is ScanUiState.Success && currentDest?.hasRoute<ScanningRoute>() == true) {
            navController.navigate(ResultsRoute) {
                popUpTo(UploadRoute) { inclusive = false }
            }
        }
    }

    if (showAllowanceSheet) {
        AllowanceModalSheet(
            onDismiss = { showAllowanceSheet = false },
            onGrantDevTestCredit = { viewModel.grantDevTestCredit() }
        )
    }

    val showBottomBar = currentDest?.hasRoute<UploadRoute>() == true ||
        currentDest?.hasRoute<HistoryRoute>() == true

    Scaffold(
        containerColor = ObsidianBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (showBottomBar) {
                Column {
                    CenterAlignedTopAppBar(
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = ObsidianBackground,
                            titleContentColor = IvoryPrimary
                        ),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(R.drawable.ic_signsafe_3d_icon_1798380293592),
                                    contentDescription = "SignSafe 3D shield emblem",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .border(0.8.dp, SubtleGoldBorder, RoundedCornerShape(7.dp))
                                )
                                Spacer(modifier = Modifier.width(9.dp))
                                Text(
                                    text = "SignSafe",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = IvoryPrimary
                                )
                            }
                        }
                    )
                    HorizontalDivider(color = HairlineBorder, thickness = 0.8.dp)
                }
            }
        },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = HairlineBorder, thickness = 0.8.dp)
                    NavigationBar(
                        containerColor = SlateSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        val onUpload = currentDest?.hasRoute<UploadRoute>() == true
                        val onHistory = currentDest?.hasRoute<HistoryRoute>() == true

                        NavigationBarItem(
                            selected = onUpload,
                            onClick = {
                                navController.navigate(UploadRoute) {
                                    popUpTo(UploadRoute) { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (onUpload) Icons.Filled.UploadFile else Icons.Outlined.UploadFile,
                                    contentDescription = "Upload"
                                )
                            },
                            label = { Text("Upload") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ChampagneBright,
                                selectedTextColor = ChampagneBright,
                                indicatorColor = ChampagneContainer,
                                unselectedIconColor = IvoryMuted,
                                unselectedTextColor = IvoryMuted
                            ),
                            modifier = Modifier.testTag("nav_upload_tab")
                        )

                        NavigationBarItem(
                            selected = onHistory,
                            onClick = {
                                navController.navigate(HistoryRoute) {
                                    popUpTo(UploadRoute) { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (onHistory) Icons.Filled.History else Icons.Outlined.History,
                                    contentDescription = "History"
                                )
                            },
                            label = { Text("History") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ChampagneBright,
                                selectedTextColor = ChampagneBright,
                                indicatorColor = ChampagneContainer,
                                unselectedIconColor = IvoryMuted,
                                unselectedTextColor = IvoryMuted
                            ),
                            modifier = Modifier.testTag("nav_history_tab")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = UploadRoute
            ) {
                composable<UploadRoute> {
                    UploadScreen(
                        quotaState = quotaState,
                        onScanFile = { uri, filename ->
                            navController.navigate(ScanningRoute) { launchSingleTop = true }
                            viewModel.analyzeFile(context, uri, filename)
                        },
                        onScanPastedText = { rawText ->
                            navController.navigate(ScanningRoute) { launchSingleTop = true }
                            viewModel.analyzePastedText(context, rawText)
                        },
                        onOpenAllowanceSheet = { showAllowanceSheet = true },
                        onGrantDevTestCredit = { viewModel.grantDevTestCredit() }
                    )
                }

                composable<ScanningRoute> {
                    ScanningScreen(
                        scanState = scanState,
                        onBackToUpload = {
                            viewModel.resetScanState()
                            navController.popBackStack(UploadRoute, inclusive = false)
                        },
                        onOpenAllowanceSheet = { showAllowanceSheet = true }
                    )
                }

                composable<ResultsRoute> {
                    val report = selectedReport
                    if (report != null) {
                        ResultsScreen(
                            report = report,
                            onBack = {
                                viewModel.resetScanState()
                                navController.popBackStack()
                            },
                            onDeleteAnalysis = { analysisId ->
                                viewModel.deleteAnalysis(analysisId) {
                                    viewModel.resetScanState()
                                    navController.popBackStack()
                                }
                            }
                        )
                    } else {
                        LaunchedEffect(Unit) {
                            navController.popBackStack()
                        }
                    }
                }

                composable<HistoryRoute> {
                    HistoryScreen(
                        historyState = historyState,
                        userEmail = userEmail,
                        onOpenReport = { report ->
                            viewModel.selectHistoryReport(report)
                            navController.navigate(ResultsRoute) { launchSingleTop = true }
                        },
                        onDeleteAnalysis = { id -> viewModel.deleteAnalysis(id) },
                        onDeleteAllMyData = { viewModel.deleteAllMyData() },
                        onSignOut = {
                            signOut(credentialManager, scope)
                        }
                    )
                }
            }
        }
    }
}
