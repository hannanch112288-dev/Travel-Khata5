package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutGoogle
import com.example.data.LedgerSyncState
import com.example.data.LedgerSyncStatus
import com.example.data.TeamEntry
import com.example.data.TeamMember
import com.example.data.TeamWorkspace
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.formatInvoiceDate
import com.example.util.formatRs
import com.example.viewmodel.SyncBannerState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import java.util.Calendar

private enum class TeamTab(val label: String) {
    MEMBERS("Members"),
    ACTIVITY("Activity"),
    TODAY("Today")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamScreen(
    members: List<TeamMember>,
    entries: List<TeamEntry>,
    pendingCount: Int,
    syncState: SyncBannerState,
    ledgerSyncState: LedgerSyncState = LedgerSyncState(),
    activeTeamName: String,
    activeJoinCode: String,
    myTeams: List<TeamWorkspace>,
    onAttachCloudSync: (String?) -> Unit,
    onSyncNow: () -> Unit,
    onSyncAllLedger: () -> Unit = {},
    onSaveMember: (TeamMember, (Boolean) -> Unit) -> Unit,
    onDeleteMember: (String) -> Unit,
    onSaveEntry: (TeamEntry, (Boolean) -> Unit) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onCreateSharedTeam: (String, (TeamWorkspace?) -> Unit) -> Unit,
    onJoinSharedTeam: (String, (TeamWorkspace?) -> Unit) -> Unit,
    onSwitchWorkspace: (TeamWorkspace?) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var authError by remember { mutableStateOf<String?>(null) }
    var isSigningIn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(currentUser?.uid) {
        onAttachCloudSync(currentUser?.uid)
    }

    var selectedTab by remember { mutableStateOf(TeamTab.MEMBERS) }
    var showMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<TeamMember?>(null) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var showWorkspaceDialog by remember { mutableStateOf(false) }
    var pendingDeleteMember by remember { mutableStateOf<TeamMember?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<TeamEntry?>(null) }

    val todayEntries = remember(entries) {
        val now = Calendar.getInstance()
        entries.filter { e ->
            val cal = Calendar.getInstance().apply { timeInMillis = e.dateMillis }
            cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        }
    }
    val todaySale = remember(todayEntries) { todayEntries.filter { it.entryType == "SALE" }.sumOf { it.amount } }
    val todayRecovery = remember(todayEntries) { todayEntries.filter { it.entryType == "RECOVERY" }.sumOf { it.amount } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Team & Sync", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = if (activeTeamName.isNotBlank()) "Team: $activeTeamName" else "Offline & Online Sync",
                            fontSize = 11.sp,
                            color = TeaGreenPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("team_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSyncNow,
                        modifier = Modifier.testTag("team_sync_now_button")
                    ) {
                        Icon(
                            imageVector = if (pendingCount > 0) Icons.Default.CloudUpload else Icons.Default.CloudDone,
                            contentDescription = "Sync Team Data",
                            tint = if (pendingCount > 0) Color(0xFFD97706) else TeaGreenPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Cloud Sync / Google Auth Status Banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (currentUser == null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.CloudOff, contentDescription = null, tint = TeaGold, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Offline Mode Active", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        "Team data works offline right now. Sign in with Google to sync online.",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            authError?.let {
                                Text(it, color = Color(0xFFFDE68A), fontSize = 11.sp)
                            }
                            Button(
                                onClick = {
                                    isSigningIn = true
                                    authError = null
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isSigningIn = false
                                            currentUser = Firebase.auth.currentUser
                                        },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            authError = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = { isSigningIn = false }
                                    )
                                },
                                enabled = !isSigningIn,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TeaGreenDark),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("team_google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = TeaGreenDark, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sign in with Google to Sync", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    } else {
                        val user = currentUser!!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.16f), modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = when (syncState) {
                                                is SyncBannerState.Syncing -> Icons.Default.Sync
                                                is SyncBannerState.Synced -> Icons.Default.CloudDone
                                                else -> Icons.Default.CloudQueue
                                            },
                                            contentDescription = "Sync Status",
                                            tint = TeaGold,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = when (syncState) {
                                            is SyncBannerState.Syncing -> "Syncing..."
                                            is SyncBannerState.Synced -> syncState.label
                                            is SyncBannerState.Error -> "Offline — Saved Locally"
                                            SyncBannerState.OfflineLocal -> "Offline Mode"
                                        },
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = (user.email ?: user.displayName ?: "Signed in") +
                                            if (pendingCount > 0) " • $pendingCount pending" else "",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onAttachCloudSync(null)
                                    signOutGoogle(credentialManager, scope) {
                                        currentUser = null
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out", tint = Color.White)
                            }
                        }
                    }
                }
            }

            // KPI Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamKpiCard("Members", "${members.size}", TeaGreenPrimary, Modifier.weight(1f))
                TeamKpiCard("Today Sale", formatRs(todaySale), TeaGreen, Modifier.weight(1f))
                TeamKpiCard("Recovery", formatRs(todayRecovery), Color(0xFFD97706), Modifier.weight(1f))
            }

            // Real-Time Firestore Ledger Sync Card (Customers, Invoices & Ledger)
            RealTimeLedgerSyncCard(
                ledgerSyncState = ledgerSyncState,
                isSignedIn = currentUser != null,
                onSyncAllLedger = onSyncAllLedger
            )

            // 4 Quick Action Buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamActionBtn("Add\nMember", Icons.Default.PersonAdd, TeaGreenPrimary, Modifier.weight(1f), "team_add_member_button") {
                    editingMember = null
                    showMemberDialog = true
                }
                TeamActionBtn("Add\nEntry", Icons.Default.AddTask, TeaGreen, Modifier.weight(1f), "team_add_entry_button") {
                    showEntryDialog = true
                }
                TeamActionBtn("Team\nCode", Icons.Default.GroupAdd, Color(0xFF0F766E), Modifier.weight(1f), "team_code_button") {
                    showWorkspaceDialog = true
                }
                TeamActionBtn("Sync\nNow", Icons.Default.Sync, Color(0xFFD97706), Modifier.weight(1f), "team_sync_action_button") {
                    onSyncNow()
                }
            }

            // Tabs
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TeaGreenPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Content List
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                when (selectedTab) {
                    TeamTab.MEMBERS -> {
                        if (members.isEmpty()) {
                            item {
                                TeamEmptyCard("No team members added yet. Tap Add Member to start offline or online!")
                            }
                        } else {
                            items(members, key = { it.id }) { m ->
                                TeamMemberCard(
                                    member = m,
                                    onEdit = { editingMember = m; showMemberDialog = true },
                                    onDelete = { pendingDeleteMember = m }
                                )
                            }
                        }
                    }

                    TeamTab.ACTIVITY -> {
                        if (entries.isEmpty()) {
                            item { TeamEmptyCard("No team activity entries yet. Tap Add Entry to record sales, recovery, or visits.") }
                        } else {
                            items(entries, key = { it.id }) { entry ->
                                TeamEntryCard(entry = entry, onDelete = { pendingDeleteEntry = entry })
                            }
                        }
                    }

                    TeamTab.TODAY -> {
                        if (todayEntries.isEmpty()) {
                            item { TeamEmptyCard("No team activity recorded today.") }
                        } else {
                            items(todayEntries, key = { "${it.id}_today" }) { entry ->
                                TeamEntryCard(entry = entry, onDelete = { pendingDeleteEntry = entry })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMemberDialog) {
        AddEditTeamMemberDialog(
            member = editingMember,
            onDismiss = { showMemberDialog = false; editingMember = null },
            onSave = onSaveMember
        )
    }

    if (showEntryDialog) {
        AddTeamEntryDialog(
            members = members,
            onDismiss = { showEntryDialog = false },
            onSave = onSaveEntry
        )
    }

    if (showWorkspaceDialog) {
        if (currentUser == null) {
            AlertDialog(
                onDismissRequest = { showWorkspaceDialog = false },
                title = { Text("Sign in Required", fontWeight = FontWeight.Bold) },
                text = { Text("Please sign in with Google first to create or join a shared Team Code.") },
                confirmButton = {
                    Button(onClick = { showWorkspaceDialog = false }) { Text("OK") }
                }
            )
        } else {
            TeamWorkspaceDialog(
                activeTeamName = activeTeamName,
                activeJoinCode = activeJoinCode,
                myTeams = myTeams,
                onCreateTeam = onCreateSharedTeam,
                onJoinTeam = onJoinSharedTeam,
                onSelectWorkspace = onSwitchWorkspace,
                onDismiss = { showWorkspaceDialog = false }
            )
        }
    }

    pendingDeleteMember?.let { m ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMember = null },
            title = { Text("Remove Member?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove ${m.name} (${m.role}) from team?") },
            confirmButton = {
                Button(
                    onClick = { onDeleteMember(m.id); pendingDeleteMember = null },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed)
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteMember = null }) { Text("Cancel") } }
        )
    }

    pendingDeleteEntry?.let { e ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text("Delete Entry?", fontWeight = FontWeight.Bold) },
            text = { Text("Delete ${e.entryType} entry by ${e.memberName} (${formatRs(e.amount)})?") },
            confirmButton = {
                Button(
                    onClick = { onDeleteEntry(e.id); pendingDeleteEntry = null },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteEntry = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun RealTimeLedgerSyncCard(
    ledgerSyncState: LedgerSyncState,
    isSignedIn: Boolean,
    onSyncAllLedger: () -> Unit
) {
    val statusColor = when {
        !isSignedIn -> MaterialTheme.colorScheme.onSurfaceVariant
        ledgerSyncState.status == LedgerSyncStatus.LIVE -> TeaGreen
        ledgerSyncState.status == LedgerSyncStatus.SYNCING -> Color(0xFFD97706)
        ledgerSyncState.status == LedgerSyncStatus.ERROR -> TeaRed
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = when {
        !isSignedIn -> "Offline"
        ledgerSyncState.status == LedgerSyncStatus.LIVE -> "Live Sync"
        ledgerSyncState.status == LedgerSyncStatus.SYNCING -> "Syncing"
        ledgerSyncState.status == LedgerSyncStatus.ERROR -> "Retry"
        else -> "Local"
    }
    val statusIcon = when {
        !isSignedIn -> Icons.Default.CloudOff
        ledgerSyncState.status == LedgerSyncStatus.LIVE -> Icons.Default.CloudDone
        ledgerSyncState.status == LedgerSyncStatus.SYNCING -> Icons.Default.Sync
        else -> Icons.Default.CloudQueue
    }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("team_realtime_ledger_sync_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = statusColor.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = statusLabel,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Ledger Cloud Sync",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = statusColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = if (isSignedIn) {
                        "${ledgerSyncState.syncedPartiesCount} customers • ${ledgerSyncState.syncedTransactionsCount} bills • ${ledgerSyncState.scopeLabel}"
                    } else {
                        "Sign in to sync customers, bills & ledger live"
                    },
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSignedIn) {
                FilledTonalButton(
                    onClick = onSyncAllLedger,
                    enabled = ledgerSyncState.status != LedgerSyncStatus.SYNCING,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("team_sync_all_ledger_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Sync Customers and Bills",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Sync All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TeamKpiCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.8.dp, color.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(title, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TeamActionBtn(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.White.copy(alpha = 0.96f),
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        modifier = modifier.heightIn(min = 68.dp).testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Surface(color = color.copy(alpha = 0.14f), shape = CircleShape, modifier = Modifier.size(32.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = label.replace("\n", " "), tint = color, modifier = Modifier.size(18.dp))
                }
            }
            Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TeaGreenDark, textAlign = TextAlign.Center, lineHeight = 12.sp)
        }
    }
}

@Composable
private fun TeamEmptyCard(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp)
        )
    }
}

@Composable
private fun TeamMemberCard(member: TeamMember, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        onClick = onEdit,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = TeaGreenPrimary.copy(alpha = 0.14f), modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = member.name.take(1).uppercase(),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = TeaGreenPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(member.name, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Surface(color = TeaGreenPrimary.copy(alpha = 0.12f), shape = RoundedCornerShape(4.dp)) {
                        Text(member.role, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TeaGreenPrimary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                }
                val details = listOf(member.phone, member.area).filter { it.isNotBlank() }.joinToString(" • ")
                if (details.isNotBlank()) {
                    Text(details, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (member.dailyTarget > 0) {
                        Text("Target: ${formatRs(member.dailyTarget)}", fontSize = 11.sp, color = TeaGreen, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = if (member.pendingSync) "Pending Sync" else "Synced",
                        fontSize = 10.sp,
                        color = if (member.pendingSync) Color(0xFFD97706) else TeaGreen,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Member", tint = TeaRed, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun TeamEntryCard(entry: TeamEntry, onDelete: () -> Unit) {
    val badgeColor = when (entry.entryType) {
        "SALE" -> TeaGreen
        "RECOVERY" -> Color(0xFFD97706)
        "CLAIM" -> Color(0xFFC2410C)
        "EXPENSE" -> TeaRed
        else -> TeaGreenPrimary
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = badgeColor.copy(alpha = 0.14f), shape = RoundedCornerShape(4.dp)) {
                        Text(entry.entryType, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Text(entry.memberName.ifBlank { "Self" }, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val sub = listOf(entry.partyName, formatInvoiceDate(entry.dateMillis)).filter { it.isNotBlank() }.joinToString(" • ")
                Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                if (entry.notes.isNotBlank()) {
                    Text(entry.notes, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (entry.amount > 0) {
                    Text(formatRs(entry.amount), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = badgeColor)
                }
                Text(
                    text = if (entry.pendingSync) "Pending" else "Synced",
                    fontSize = 10.sp,
                    color = if (entry.pendingSync) Color(0xFFD97706) else TeaGreen
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Entry", tint = TeaRed, modifier = Modifier.size(20.dp))
            }
        }
    }
}
