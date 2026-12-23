package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutGoogle
import com.example.ui.*
import com.example.ui.theme.TravelKhataTheme
import com.example.viewmodel.AiViewModel
import com.example.viewmodel.DistributorLedgerViewModel
import com.example.viewmodel.DriveBackupViewModel
import com.example.viewmodel.TeamViewModel
import com.example.viewmodel.TravelViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            TravelKhataTheme {
                TravelKhataRoot()
            }
        }
    }
}

@Composable
private fun TravelKhataRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isCheckingAutoSignIn by remember { mutableStateOf(currentUser == null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                isCheckingAutoSignIn = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                    isCheckingAutoSignIn = false
                },
                onUnauthenticated = {
                    isCheckingAutoSignIn = false
                },
                scope = scope
            )
        } else {
            isCheckingAutoSignIn = false
        }
    }

    if (currentUser == null) {
        GmailAuthScreen(
            isCheckingAutoSignIn = isCheckingAutoSignIn,
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
                isCheckingAutoSignIn = false
            }
        )
    } else {
        val signedInUser = currentUser!!
        key(signedInUser.uid) {
            AuthenticatedTravelKhataApp(
                user = signedInUser,
                onSwitchAccount = {
                    signOutGoogle(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = {
                            currentUser = null
                            isCheckingAutoSignIn = false
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedTravelKhataApp(
    user: FirebaseUser,
    onSwitchAccount: () -> Unit
) {
    val context = LocalContext.current
    val userEmail = user.email.orEmpty().ifBlank { user.displayName.orEmpty() }
    val userName = user.displayName.orEmpty().ifBlank { "Travel Khata User" }

    val travelViewModel: TravelViewModel = viewModel()
    val distViewModel: DistributorLedgerViewModel = viewModel()
    val teamViewModel: TeamViewModel = viewModel(key = user.uid)
    val aiViewModel: AiViewModel = viewModel(key = user.uid)
    val driveViewModel: DriveBackupViewModel = viewModel(key = user.uid)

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
    val activeTeamName by teamViewModel.activeTeamName.collectAsStateWithLifecycle()
    val activeJoinCode by teamViewModel.activeJoinCode.collectAsStateWithLifecycle()
    val myTeams by teamViewModel.myTeams.collectAsStateWithLifecycle()
    val teamMessage by teamViewModel.uiMessage.collectAsStateWithLifecycle()

    val driveState by driveViewModel.uiState.collectAsStateWithLifecycle()

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        driveViewModel.handleConsentResult(
            context = context,
            intentData = activityResult.data,
            email = userEmail,
            uid = user.uid
        )
    }

    LaunchedEffect(user.uid) {
        driveViewModel.loadForUser(user.uid)
    }

    LaunchedEffect(driveState.pendingConsentIntent) {
        driveState.pendingConsentIntent?.let { pendingIntent ->
            runCatching {
                consentLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
            }
        }
    }

    // Silent check for Drive backup when phone has no bills yet (helpful on new phone)
    LaunchedEffect(user.uid, driveState.isDriveConnected, transactions.size, distTransactions.size) {
        if (driveState.isDriveConnected && transactions.isEmpty() && distTransactions.isEmpty()) {
            driveViewModel.checkBackupsForRestore(
                context = context,
                email = userEmail,
                uid = user.uid,
                openPickerDialog = false,
                allowConsentPrompt = false
            )
        }
    }

    // Debounced automatic Google Drive backup whenever data changes
    var hasInitialEmitSettled by remember { mutableStateOf(false) }
    val dataFingerprint = remember(
        parties, items, transactions, distParties, distTransactions, teamMembers, teamEntries
    ) {
        listOf(
            parties.hashCode(),
            items.hashCode(),
            transactions.hashCode(),
            distParties.hashCode(),
            distTransactions.hashCode(),
            teamMembers.hashCode(),
            teamEntries.hashCode()
        ).joinToString(":")
    }

    LaunchedEffect(dataFingerprint, driveState.autoBackupEnabled, driveState.isDriveConnected) {
        if (!hasInitialEmitSettled) {
            delay(2500)
            hasInitialEmitSettled = true
            return@LaunchedEffect
        }
        if (driveState.autoBackupEnabled && driveState.isDriveConnected) {
            delay(4000)
            driveViewModel.trySilentAutoBackup(
                context = context,
                email = userEmail,
                uid = user.uid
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

    val triggerDriveBackup = {
        driveViewModel.backupNow(context = context, email = userEmail, uid = user.uid)
    }
    val triggerDriveRestoreCheck = {
        driveViewModel.checkBackupsForRestore(
            context = context,
            email = userEmail,
            uid = user.uid,
            openPickerDialog = true,
            allowConsentPrompt = true
        )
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
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.14f))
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
                        selected = selectedTab == 0 || selectedTab == 3 || selectedTab == 6 || selectedTab == 7 || selectedTab == 8 || selectedTab == 9,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = "Home") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.People, contentDescription = "Parties") },
                        label = { Text("Parties") }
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
                        onOpenReports = { selectedTab = 6 },
                        onOpenExpenses = { selectedTab = 7 },
                        onOpenDistributorLedger = { selectedTab = 8 },
                        onOpenTeam = { selectedTab = 9 },
                        userEmail = userEmail,
                        driveState = driveState,
                        onBackupToDrive = triggerDriveBackup,
                        onRestoreFromDrive = triggerDriveRestoreCheck
                    )
                    1 -> PartiesScreen(
                        parties = parties,
                        onSaveParty = { party, cb -> travelViewModel.saveParty(party, cb) },
                        onDeleteParty = { id -> travelViewModel.deleteParty(id) }
                    )
                    3 -> StockScreen(
                        items = items,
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
                        driveState = driveState,
                        onBackupToDrive = triggerDriveBackup,
                        onRestoreFromDrive = triggerDriveRestoreCheck,
                        onToggleAutoBackup = { enabled -> driveViewModel.toggleAutoBackup(user.uid, enabled) },
                        onSwitchAccount = {
                            teamViewModel.stopCloudSync()
                            onSwitchAccount()
                        }
                    )
                    6 -> ReportsScreen(
                        parties = parties,
                        items = items,
                        transactions = transactions,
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
                        onBack = { selectedTab = 0 }
                    )
                    9 -> TeamScreen(
                        members = teamMembers,
                        entries = teamEntries,
                        pendingCount = teamPendingCount,
                        syncState = teamSyncState,
                        activeTeamName = activeTeamName,
                        activeJoinCode = activeJoinCode,
                        myTeams = myTeams,
                        onAttachCloudSync = { uid -> teamViewModel.attachCloudSync(uid) },
                        onSyncNow = { teamViewModel.syncNow() },
                        onSaveMember = { m, cb -> teamViewModel.saveMember(m, cb) },
                        onDeleteMember = { id -> teamViewModel.deleteMember(id) },
                        onSaveEntry = { e, cb -> teamViewModel.saveEntry(e, cb) },
                        onDeleteEntry = { id -> teamViewModel.deleteEntry(id) },
                        onCreateSharedTeam = { name, cb -> teamViewModel.createSharedTeam(name, cb) },
                        onJoinSharedTeam = { code, cb -> teamViewModel.joinSharedTeam(code, cb) },
                        onSwitchWorkspace = { team -> teamViewModel.switchWorkspace(team) },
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
                    uid = user.uid
                )
            },
            onDismiss = { driveViewModel.dismissRestoreDialog() }
        )
    }
}
