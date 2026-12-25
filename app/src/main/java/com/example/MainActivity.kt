package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutGoogle
import com.example.ui.*
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.TravelKhataTheme
import com.example.viewmodel.AiViewModel
import com.example.viewmodel.DistributorLedgerViewModel
import com.example.viewmodel.DriveBackupViewModel
import com.example.viewmodel.TeamViewModel
import com.example.viewmodel.TravelViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(ThemePreferences.getThemeMode(this)) }
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }
            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }
            TravelKhataTheme(darkTheme = isDarkTheme) {
                TravelKhataRoot(
                    themeMode = themeMode,
                    isDarkTheme = isDarkTheme,
                    onThemeModeChange = { newMode ->
                        themeMode = newMode
                        ThemePreferences.setThemeMode(this, newMode)
                    }
                )
            }
        }
    }
}

@Composable
private fun TravelKhataRoot(
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val userId = currentUser?.uid ?: "local_guest_user"
    val userEmail = currentUser?.email.orEmpty()
    val userName = currentUser?.displayName.orEmpty().ifBlank { "Travel Khata User" }

    key(userId) {
        AuthenticatedTravelKhataApp(
            userId = userId,
            userEmail = userEmail,
            userName = userName,
            isSignedIn = currentUser != null,
            themeMode = themeMode,
            isDarkTheme = isDarkTheme,
            onThemeModeChange = onThemeModeChange,
            onSignInWithGoogle = { onSuccess, onError ->
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        currentUser = Firebase.auth.currentUser
                        onSuccess()
                    },
                    onAuthError = onError,
                    scope = scope
                )
            },
            onSignOut = {
                signOutGoogle(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = {
                        currentUser = null
                    }
                )
            }
        )
    }
}

@Composable
private fun AuthenticatedTravelKhataApp(
    userId: String,
    userEmail: String,
    userName: String,
    isSignedIn: Boolean,
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onSignInWithGoogle: (() -> Unit, (String) -> Unit) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val travelViewModel: TravelViewModel = viewModel()
    val distViewModel: DistributorLedgerViewModel = viewModel()
    val teamViewModel: TeamViewModel = viewModel(key = userId)
    val aiViewModel: AiViewModel = viewModel(key = userId)
    val driveViewModel: DriveBackupViewModel = viewModel(key = userId)

    val parties by travelViewModel.parties.collectAsStateWithLifecycle()
    val items by travelViewModel.teaItems.collectAsStateWithLifecycle()
    val transactions by travelViewModel.transactions.collectAsStateWithLifecycle()
    val uiMessage by travelViewModel.uiMessage.collectAsStateWithLifecycle()

    // Completely separate Distributor Ledger data (distributor_ledger.db)
    val distParties by distViewModel.parties.collectAsStateWithLifecycle()
    val distTransactions by distViewModel.transactions.collectAsStateWithLifecycle()
    val distMessage by distViewModel.uiMessage.collectAsStateWithLifecycle()

    // Offline + Online Synced Team data (team_sync.db + Firestore)
    val teamMembers by teamViewModel.members.collectAsStateWithLifecycle()
    val teamEntries by teamViewModel.entries.collectAsStateWithLifecycle()
    val teamPendingCount by teamViewModel.pendingCount.collectAsStateWithLifecycle()
    val teamSyncState by teamViewModel.syncState.collectAsStateWithLifecycle()
    val activeTeamId by teamViewModel.activeTeamId.collectAsStateWithLifecycle()
    val activeTeamName by teamViewModel.activeTeamName.collectAsStateWithLifecycle()
    val activeJoinCode by teamViewModel.activeJoinCode.collectAsStateWithLifecycle()
    val myTeams by teamViewModel.myTeams.collectAsStateWithLifecycle()
    val teamMessage by teamViewModel.uiMessage.collectAsStateWithLifecycle()
    val ledgerSyncState by travelViewModel.ledgerSyncState.collectAsStateWithLifecycle()
    val stockSyncState by travelViewModel.stockSyncState.collectAsStateWithLifecycle()
    val warehouses by travelViewModel.warehouses.collectAsStateWithLifecycle()

    LaunchedEffect(userId, isSignedIn, activeTeamId, activeTeamName) {
        if (isSignedIn) {
            teamViewModel.attachCloudSync(userId)
            travelViewModel.attachCloudSync(userId, activeTeamId, activeTeamName)
        } else {
            teamViewModel.stopCloudSync()
            travelViewModel.stopCloudSync()
        }
    }

    val driveState by driveViewModel.uiState.collectAsStateWithLifecycle()

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        driveViewModel.handleConsentResult(
            context = context,
            intentData = activityResult.data,
            email = userEmail,
            uid = userId
        )
    }

    LaunchedEffect(userId) {
        driveViewModel.loadForUser(userId)
        delay(1500)
        runCatching {
            com.example.util.LocalDailyBackupManager.performDailyLocalBackup(context, userId, userEmail)
        }
    }

    LaunchedEffect(driveState.pendingConsentIntent) {
        driveState.pendingConsentIntent?.let { pendingIntent ->
            runCatching {
                consentLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
            }
        }
    }

    // Silent check for Drive backup when signed in and phone has no bills yet
    LaunchedEffect(userId, driveState.isDriveConnected, transactions.size, distTransactions.size) {
        if (isSignedIn && driveState.isDriveConnected && transactions.isEmpty() && distTransactions.isEmpty()) {
            driveViewModel.checkBackupsForRestore(
                context = context,
                email = userEmail,
                uid = userId,
                openPickerDialog = false,
                allowConsentPrompt = false
            )
        }
    }

    // Debounced automatic Google Drive backup whenever data changes
    var hasInitialEmitSettled by remember { mutableStateOf(false) }
    val dataFingerprint = remember(
        parties.size, items.size, transactions.size,
        distParties.size, distTransactions.size,
        teamMembers.size, teamEntries.size,
        transactions.firstOrNull()?.id, transactions.firstOrNull()?.date,
        distTransactions.firstOrNull()?.id, distTransactions.firstOrNull()?.date,
        items.firstOrNull()?.stockKgs
    ) {
        buildString(64) {
            append(parties.size).append(':')
            append(items.size).append(':')
            append(transactions.size).append(':')
            append(transactions.firstOrNull()?.id.orEmpty()).append(':')
            append(transactions.firstOrNull()?.date ?: 0L).append(':')
            append(distParties.size).append(':')
            append(distTransactions.size).append(':')
            append(distTransactions.firstOrNull()?.id.orEmpty()).append(':')
            append(teamMembers.size).append(':')
            append(teamEntries.size)
        }
    }

    LaunchedEffect(dataFingerprint, driveState.autoBackupEnabled, driveState.isDriveConnected, isSignedIn) {
        if (!hasInitialEmitSettled) {
            delay(2500)
            hasInitialEmitSettled = true
            return@LaunchedEffect
        }
        if (isSignedIn && driveState.autoBackupEnabled && driveState.isDriveConnected) {
            delay(4000)
            driveViewModel.trySilentAutoBackup(
                context = context,
                email = userEmail,
                uid = userId
            )
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiMessage) {
        uiMessage?.let {
            snackbarHostState.showSnackbar(it)
            travelViewModel.clearMessage()
        }
    }
    LaunchedEffect(distMessage) {
        distMessage?.let {
            snackbarHostState.showSnackbar(it)
            distViewModel.clearMessage()
        }
    }
    LaunchedEffect(teamMessage) {
        teamMessage?.let {
            snackbarHostState.showSnackbar(it)
            teamViewModel.clearMessage()
        }
    }
    LaunchedEffect(driveState.statusMessage, driveState.errorMessage) {
        val msg = driveState.statusMessage ?: driveState.errorMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            driveViewModel.clearMessages()
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var dashboardSection by remember { mutableStateOf(DashboardSection.HOME) }
    var reportsInitialTab by remember { mutableIntStateOf(0) }
    var teamReturnTab by remember { mutableIntStateOf(0) }

    val triggerDriveBackup: () -> Unit = {
        if (!isSignedIn) {
            scope.launch { snackbarHostState.showSnackbar("Pehle Settings mein 'Sign in with Google' karein") }
            Unit
        } else {
            driveViewModel.backupNow(context = context, email = userEmail, uid = userId)
        }
    }
    val triggerDriveRestoreCheck: () -> Unit = {
        if (!isSignedIn) {
            scope.launch { snackbarHostState.showSnackbar("Pehle Settings mein 'Sign in with Google' karein") }
            Unit
        } else {
            driveViewModel.checkBackupsForRestore(
                context = context,
                email = userEmail,
                uid = userId,
                openPickerDialog = true,
                allowConsentPrompt = true
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_app_background_1798041939284),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    MaterialTheme.colorScheme.background.copy(
                        alpha = if (isDarkTheme) 0.90f else 0.14f
                    )
                )
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0 || selectedTab == 3 || selectedTab == 6 || selectedTab == 7 || selectedTab == 8 || selectedTab == 9 || selectedTab == 10 || selectedTab == 11 || selectedTab == 12,
                        onClick = {
                            selectedTab = 0
                            dashboardSection = DashboardSection.HOME
                        },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = "Home") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Speed, contentDescription = "App Optimization") },
                        label = { Text("Optimize") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        icon = { Icon(Icons.Default.SmartToy, contentDescription = "AI Help") },
                        label = { Text("AI Help") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 5,
                        onClick = { selectedTab = 5 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                when (selectedTab) {
                    0 -> DashboardScreen(
                        parties = parties,
                        items = items,
                        transactions = transactions,
                        onNavigateTab = { selectedTab = it },
                        onSaveParty = { party, cb -> travelViewModel.saveParty(party, cb) },
                        onAddTransaction = { tx, cb -> travelViewModel.addTransaction(tx, cb) },
                        onUpdateTransaction = { oldTx, newTx, cb -> travelViewModel.updateTransaction(oldTx, newTx, cb) },
                        onDeleteTransaction = { tx -> travelViewModel.deleteTransaction(tx) },
                        onOpenWarehouse = { selectedTab = 3 },
                        onOpenReports = {
                            reportsInitialTab = 0
                            selectedTab = 6
                        },
                        onOpenExpenses = { selectedTab = 7 },
                        onOpenDistributorLedger = { selectedTab = 8 },
                        onOpenTeam = {
                            teamReturnTab = 0
                            selectedTab = 9
                        },
                        onOpenDistribution = { selectedTab = 10 },
                        onOpenDailyLedger = { selectedTab = 11 },
                        onOpenTeaGradeAnalytics = { selectedTab = 12 },
                        onOpenProfitLoss = {
                            reportsInitialTab = 3
                            selectedTab = 6
                        },
                        currentSection = dashboardSection,
                        onSectionChange = { dashboardSection = it },
                        isDarkTheme = isDarkTheme,
                        onToggleDarkTheme = {
                            onThemeModeChange(if (isDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK)
                        },
                        userEmail = if (isSignedIn) userEmail else "",
                        driveState = driveState,
                        onBackupToDrive = triggerDriveBackup,
                        onRestoreFromDrive = triggerDriveRestoreCheck,
                        distParties = distParties,
                        distTransactions = distTransactions,
                        onSaveDistParty = { party, cb -> distViewModel.saveParty(party, cb) },
                        onAddDistTransaction = { tx, cb -> distViewModel.addTransaction(tx, cb) }
                    )
                    1 -> AppOptimizationScreen(
                        parties = parties,
                        items = items,
                        transactions = transactions
                    )
                    3 -> StockScreen(
                        items = items,
                        warehouses = warehouses,
                        stockSyncState = stockSyncState,
                        onAddWarehouse = { name, cb -> travelViewModel.addWarehouse(name, cb) },
                        onDeleteWarehouse = { name -> travelViewModel.deleteWarehouse(name) },
                        onTransferStock = { srcId, targetWh, ctns, pkts, bdls, kgs, cb ->
                            travelViewModel.transferStock(srcId, targetWh, ctns, pkts, bdls, kgs, cb)
                        },
                        onSyncAllStock = if (isSignedIn) {
                            { travelViewModel.syncAllStockNow() }
                        } else null,
                        onSaveItem = { item, cb -> travelViewModel.saveTeaItem(item, cb) },
                        onAdjustStock = { id, ctns, pkts, bdls, kgs, label, cb ->
                            travelViewModel.adjustStock(id, ctns, pkts, bdls, kgs, label, cb)
                        },
                        onDeleteItem = { id -> travelViewModel.deleteTeaItem(id) },
                        onBack = { selectedTab = 0 }
                    )
                    4 -> AiAssistantScreen(
                        aiViewModel = aiViewModel,
                        parties = parties,
                        items = items
                    )
                    5 -> SettingsScreen(
                        parties = parties,
                        items = items,
                        transactions = transactions,
                        userEmail = userEmail,
                        userName = userName,
                        userId = userId,
                        isSignedIn = isSignedIn,
                        themeMode = themeMode,
                        isDarkTheme = isDarkTheme,
                        onThemeModeChange = onThemeModeChange,
                        onOpenTeam = {
                            teamReturnTab = 5
                            selectedTab = 9
                        },
                        driveState = driveState,
                        onSignInWithGoogle = onSignInWithGoogle,
                        onBackupToDrive = triggerDriveBackup,
                        onRestoreFromDrive = triggerDriveRestoreCheck,
                        onToggleAutoBackup = { enabled -> driveViewModel.toggleAutoBackup(userId, enabled) },
                        onSwitchAccount = {
                            teamViewModel.stopCloudSync()
                            travelViewModel.stopCloudSync()
                            onSignOut()
                        },
                        onJsonRestoreComplete = { summary ->
                            driveViewModel.notifyManualRestoreComplete(summary)
                        }
                    )
                    6 -> ReportsScreen(
                        parties = parties,
                        items = items,
                        transactions = transactions,
                        initialTab = reportsInitialTab,
                        onBack = { selectedTab = 0 }
                    )
                    7 -> ExpensesScreen(
                        transactions = transactions,
                        onAddExpense = { tx, cb -> travelViewModel.addTransaction(tx, cb) },
                        onDeleteExpense = { tx -> travelViewModel.deleteTransaction(tx) },
                        onBack = { selectedTab = 0 }
                    )
                    8 -> DistributorLedgerScreen(
                        // Isolated separate database: never shares or alters main app parties/bills/stock
                        parties = distParties,
                        items = items,
                        transactions = distTransactions,
                        onAddRecovery = { tx, cb -> distViewModel.addTransaction(tx, cb) },
                        onAddTransaction = { tx, cb -> distViewModel.addTransaction(tx, cb) },
                        onUpdateTransaction = { oldTx, newTx, cb -> distViewModel.updateTransaction(oldTx, newTx, cb) },
                        onDeleteTransaction = { tx -> distViewModel.deleteTransaction(tx) },
                        onSaveParty = { party, cb -> distViewModel.saveParty(party, cb) },
                        onDeleteParty = { id -> distViewModel.deleteParty(id) },
                        onBack = { selectedTab = 0 }
                    )
                    9 -> TeamScreen(
                        members = teamMembers,
                        entries = teamEntries,
                        pendingCount = teamPendingCount,
                        syncState = teamSyncState,
                        ledgerSyncState = ledgerSyncState,
                        activeTeamName = activeTeamName,
                        activeJoinCode = activeJoinCode,
                        myTeams = myTeams,
                        onAttachCloudSync = { uid ->
                            teamViewModel.attachCloudSync(uid)
                            travelViewModel.attachCloudSync(uid, activeTeamId, activeTeamName)
                        },
                        onSyncNow = {
                            teamViewModel.syncNow()
                            travelViewModel.syncAllLedgerNow()
                        },
                        onSyncAllLedger = { travelViewModel.syncAllLedgerNow() },
                        onSaveMember = { m, cb -> teamViewModel.saveMember(m, cb) },
                        onDeleteMember = { id -> teamViewModel.deleteMember(id) },
                        onSaveEntry = { e, cb -> teamViewModel.saveEntry(e, cb) },
                        onDeleteEntry = { id -> teamViewModel.deleteEntry(id) },
                        onCreateSharedTeam = { name, cb -> teamViewModel.createSharedTeam(name, cb) },
                        onJoinSharedTeam = { code, cb -> teamViewModel.joinSharedTeam(code, cb) },
                        onSwitchWorkspace = { team -> teamViewModel.switchWorkspace(team) },
                        onBack = { selectedTab = teamReturnTab }
                    )
                    10 -> DailyDistributionReportScreen(
                        parties = parties,
                        items = items,
                        transactions = transactions,
                        onBack = { selectedTab = 0 }
                    )
                    11 -> DailyLedgerScreen(
                        parties = parties,
                        transactions = transactions,
                        ledgerSyncState = ledgerSyncState,
                        onSyncNow = if (isSignedIn) {
                            { travelViewModel.syncAllLedgerNow() }
                        } else null,
                        onDeleteTransaction = { tx -> travelViewModel.deleteTransaction(tx) },
                        onBack = { selectedTab = 0 }
                    )
                    12 -> TeaGradeAnalyticsScreen(
                        transactions = transactions,
                        items = items,
                        onBack = { selectedTab = 0 }
                    )
                }
            }
        }
    }

    if (driveState.showRestorePickerDialog) {
        DriveRestorePickerDialog(
            userEmail = userEmail,
            backups = driveState.availableBackups,
            isBusy = driveState.isBusy,
            onSelectBackup = { file ->
                driveViewModel.restoreFromFile(
                    context = context,
                    fileId = file.fileId,
                    uid = userId
                )
            },
            onDismiss = { driveViewModel.dismissRestoreDialog() }
        )
    }
}
