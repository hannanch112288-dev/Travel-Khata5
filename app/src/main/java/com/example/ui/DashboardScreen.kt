package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DistributionProfileManager
import com.example.data.Party
import com.example.data.TeaItem
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.InvoicePdfGenerator
import com.example.util.createRsNumberFormat
import com.example.viewmodel.DriveBackupUiState
import java.text.NumberFormat

@Composable
fun DashboardScreen(
    parties: List<Party>,
    items: List<TeaItem>,
    transactions: List<TransactionRecord>,
    onNavigateTab: (Int) -> Unit,
    onSaveParty: (Party, (Boolean) -> Unit) -> Unit = { _, cb -> cb(true) },
    onAddTransaction: (TransactionRecord, (Boolean) -> Unit) -> Unit = { _, cb -> cb(true) },
    onUpdateTransaction: (TransactionRecord, TransactionRecord, (Boolean) -> Unit) -> Unit = { _, newTx, cb -> onAddTransaction(newTx, cb) },
    onDeleteTransaction: (TransactionRecord) -> Unit = {},
    onOpenWarehouse: () -> Unit = { onNavigateTab(3) },
    onOpenReports: () -> Unit = { onNavigateTab(6) },
    onOpenExpenses: () -> Unit = { onNavigateTab(7) },
    onOpenDistributorLedger: () -> Unit = { onNavigateTab(8) },
    onOpenTeam: () -> Unit = { onNavigateTab(9) },
    userEmail: String = "",
    driveState: DriveBackupUiState = DriveBackupUiState(),
    onBackupToDrive: () -> Unit = {},
    onRestoreFromDrive: () -> Unit = {}
) {
    val context = LocalContext.current
    val currencyFormat = remember { createRsNumberFormat() }
    var showDailySummary by remember { mutableStateOf(false) }
    var showAddPartyDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showPartyLedgerDialog by remember { mutableStateOf(false) }
    var showNewBillEditor by remember { mutableStateOf(false) }
    var editorInitialType by remember { mutableStateOf("SALE") }
    var editingTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var selectedTxForPreview by remember { mutableStateOf<TransactionRecord?>(null) }

    val profile = remember(context, driveState.restoreVersion) { DistributionProfileManager(context).getProfile() }
    val customLogo = remember(profile.logoPath) { DistributionProfileManager.loadLogoBitmap(profile.logoPath) }
    val totalCtns = items.sumOf { it.stockCtns }
    val totalPkts = items.sumOf { it.stockPkts }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
        // Executive Travel Khata Brand Hero (NO subtitle underneath)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 6.dp,
                border = BorderStroke(1.5.dp, TeaGold.copy(alpha = 0.7f)),
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(TeaGreenDark, TeaGreenPrimary)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.bg_bill_logo),
                                contentDescription = "Travel Khata Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(2.dp, TeaGold, RoundedCornerShape(14.dp))
                            )
                            Text(
                                text = "Travel Khata",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                letterSpacing = 0.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (customLogo != null) {
                            Surface(
                                onClick = { onNavigateTab(5) },
                                shape = CircleShape,
                                color = Color.White,
                                border = BorderStroke(1.5.dp, TeaGold),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Image(
                                    bitmap = customLogo.asImageBitmap(),
                                    contentDescription = "Distribution Profile",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { onNavigateTab(5) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = "Distribution Profile",
                                    tint = TeaGold,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Gmail & Google Drive Quick Backup / New-Phone Restore Strip
        if (userEmail.isNotBlank()) {
            item {
                val highlightRestore = driveState.showNewPhoneRestoreBanner || transactions.isEmpty()
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (highlightRestore) Color(0xFFFFFBEB) else Color.White.copy(alpha = 0.94f),
                    border = BorderStroke(
                        1.dp,
                        if (highlightRestore) Color(0xFFD97706).copy(alpha = 0.55f) else TeaGreenPrimary.copy(alpha = 0.25f)
                    ),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (highlightRestore) Color(0xFFD97706).copy(alpha = 0.14f) else TeaGreenPrimary.copy(alpha = 0.12f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AddToDrive,
                                    contentDescription = "Google Drive Backup",
                                    tint = if (highlightRestore) Color(0xFFB45309) else TeaGreenPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userEmail,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TeaGreenDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    driveState.isBusy -> "Google Drive backup chal raha hai..."
                                    driveState.showNewPhoneRestoreBanner -> "Drive par purana backup mojood hai!"
                                    driveState.lastBackupTimeMillis > 0L -> "Drive backup active • Naye mobile par easy restore"
                                    else -> "Is Gmail ki Google Drive mein backup banayein"
                                },
                                fontSize = 11.sp,
                                color = if (highlightRestore) Color(0xFF92400E) else Color(0xFF4B5563),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = onRestoreFromDrive,
                            enabled = !driveState.isBusy && !driveState.isCheckingBackups,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_drive_restore_button")
                        ) {
                            Text(
                                text = "Restore",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFFB45309)
                            )
                        }
                        Button(
                            onClick = onBackupToDrive,
                            enabled = !driveState.isBusy && !driveState.isCheckingBackups,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_drive_backup_button")
                        ) {
                            if (driveState.isBusy) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text("Backup", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Flagship Distributor Ledger Hero Button
        item {
            Surface(
                onClick = { onOpenDistributorLedger() },
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 5.dp,
                color = Color.Transparent,
                border = BorderStroke(1.2.dp, TeaGreenPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_distributor_ledger_button")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.96f),
                                    TeaGreenPrimary.copy(alpha = 0.12f)
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = TeaGreenPrimary,
                            shadowElevation = 3.dp,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = "Distributor Ledger",
                                    tint = TeaGold,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Distributor Ledger",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TeaGreenDark
                            )
                            Text(
                                text = "Separate Data • Sale • Recovery • Claim • Daily/Monthly",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF45544B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = TeaGreenPrimary.copy(alpha = 0.12f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = null,
                                    tint = TeaGreenPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Flagship Team (Offline & Online Sync) Hero Button
        item {
            Surface(
                onClick = { onOpenTeam() },
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 4.dp,
                color = Color.Transparent,
                border = BorderStroke(1.2.dp, Color(0xFF0F766E).copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_team_button")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.96f),
                                    Color(0xFF0F766E).copy(alpha = 0.12f)
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0F766E),
                            shadowElevation = 3.dp,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Groups,
                                    contentDescription = "Team",
                                    tint = TeaGold,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Team",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TeaGreenDark
                            )
                            Text(
                                text = "Offline & Online Sync • Members • Visits • Targets",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF45544B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF0F766E).copy(alpha = 0.12f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = null,
                                    tint = Color(0xFF0F766E),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Professional 2-Column Action Grid
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardActionTile(
                        title = "New Bill",
                        subtitle = "${transactions.count { it.type == "SALE" || it.type == "PURCHASE" }} bills",
                        icon = Icons.Default.ReceiptLong,
                        accentColor = TeaGreen,
                        onClick = {
                            editingTx = null
                            editorInitialType = "SALE"
                            showNewBillEditor = true
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "home_new_bill_button"
                    )
                    DashboardActionTile(
                        title = "Recovery",
                        subtitle = "Cash receive",
                        icon = Icons.Default.Payments,
                        accentColor = Color(0xFFD97706),
                        onClick = { showRecoveryDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "home_recovery_button"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardActionTile(
                        title = "Add Party",
                        subtitle = "${parties.size} saved",
                        icon = Icons.Default.PersonAdd,
                        accentColor = TeaGreenPrimary,
                        onClick = { showAddPartyDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "home_add_party_button"
                    )
                    DashboardActionTile(
                        title = "Party Ledger",
                        subtitle = "Khata statement",
                        icon = Icons.Default.MenuBook,
                        accentColor = Color(0xFF0F766E),
                        onClick = { showPartyLedgerDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "home_party_ledger_button"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardActionTile(
                        title = "Warehouse",
                        subtitle = "$totalCtns CTN • $totalPkts PKT",
                        icon = Icons.Default.Warehouse,
                        accentColor = TeaGreenPrimary,
                        onClick = { onOpenWarehouse() },
                        modifier = Modifier.weight(1f),
                        testTag = "home_warehouse_button"
                    )
                    DashboardActionTile(
                        title = "Reports",
                        subtitle = "PDF • Stock • Ledger",
                        icon = Icons.Default.Assessment,
                        accentColor = Color(0xFF1D4ED8),
                        onClick = { onOpenReports() },
                        modifier = Modifier.weight(1f),
                        testTag = "home_reports_button"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DashboardActionTile(
                        title = "Sale Return",
                        subtitle = "${transactions.count { it.type == "SALE_RETURN" }} returns",
                        icon = Icons.Default.AssignmentReturn,
                        accentColor = Color(0xFFB45309),
                        onClick = {
                            editingTx = null
                            editorInitialType = "SALE_RETURN"
                            showNewBillEditor = true
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "home_sale_return_button"
                    )
                    DashboardActionTile(
                        title = "Expenses",
                        subtitle = "${transactions.count { it.type == "EXPENSE" }} entries",
                        icon = Icons.Default.Receipt,
                        accentColor = TeaRed,
                        onClick = { onOpenExpenses() },
                        modifier = Modifier.weight(1f),
                        testTag = "home_expenses_button"
                    )
                }
            }
        }
    }

    if (showDailySummary) {
        DailyLedgerSummaryDialog(
            transactions = transactions,
            currencyFormat = currencyFormat,
            onDismiss = { showDailySummary = false }
        )
    }

    if (showAddPartyDialog) {
        AddEditPartyDialog(
            party = null,
            onDismiss = { showAddPartyDialog = false },
            onSave = { party ->
                onSaveParty(party) { success ->
                    if (success) showAddPartyDialog = false
                }
            }
        )
    }

    if (showRecoveryDialog) {
        RecoveryDialog(
            parties = parties,
            nextVoucherNumber = "REC-${(1001 + transactions.count { it.type == "PAYMENT_IN" })}",
            currencyFormat = currencyFormat,
            onDismiss = { showRecoveryDialog = false },
            onSaveRecovery = onAddTransaction
        )
    }

    if (showPartyLedgerDialog) {
        PartyLedgerDialog(
            parties = parties,
            transactions = transactions,
            currencyFormat = currencyFormat,
            onDismiss = { showPartyLedgerDialog = false },
            onRecordRecovery = { showRecoveryDialog = true }
        )
    }

    if (showNewBillEditor) {
        val currentEdit = editingTx
        val nextNo = if (editorInitialType == "SALE_RETURN") {
            "SR-${transactions.count { it.type == "SALE_RETURN" } + 1}"
        } else {
            "${transactions.count { it.type == "SALE" || it.type == "PURCHASE" } + 1}"
        }
        PictureStyleInvoiceEditor(
            parties = parties,
            teaItems = items,
            nextInvoiceNumber = nextNo,
            initialType = editorInitialType,
            editingTx = currentEdit,
            onDismiss = {
                showNewBillEditor = false
                editingTx = null
            },
            onSave = { tx, openPdf, onDone ->
                val handler: ((Boolean) -> Unit) -> Unit = { callback ->
                    if (currentEdit != null) {
                        onUpdateTransaction(currentEdit, tx, callback)
                    } else {
                        onAddTransaction(tx, callback)
                    }
                }
                handler { success ->
                    onDone(success)
                    if (success) {
                        showNewBillEditor = false
                        editingTx = null
                        selectedTxForPreview = tx
                        if (openPdf) {
                            val profile = DistributionProfileManager(context).getProfile()
                            val matchedParty = parties.firstOrNull {
                                (tx.partyId.isNotBlank() && it.id == tx.partyId) ||
                                    it.name.equals(tx.partyName, ignoreCase = true)
                            }
                            InvoicePdfGenerator.shareInvoicePdf(
                                context,
                                tx,
                                profile,
                                matchedParty?.phone ?: "",
                                matchedParty?.address ?: ""
                            )
                        }
                    }
                }
            }
        )
    }

    if (selectedTxForPreview != null) {
        val currentTx = selectedTxForPreview!!
        val matchedParty = parties.firstOrNull {
            (currentTx.partyId.isNotBlank() && it.id == currentTx.partyId) ||
                it.name.equals(currentTx.partyName, ignoreCase = true)
        }
        WholesaleInvoiceDialog(
            tx = currentTx,
            party = matchedParty,
            onEdit = if (currentTx.type == "SALE" || currentTx.type == "PURCHASE" || currentTx.type == "SALE_RETURN") {
                {
                    selectedTxForPreview = null
                    editorInitialType = currentTx.type
                    editingTx = currentTx
                    showNewBillEditor = true
                }
            } else null,
            onDelete = {
                selectedTxForPreview = null
                onDeleteTransaction(currentTx)
            },
            onDismiss = { selectedTxForPreview = null }
        )
    }
  }
}

@Composable
fun DashboardActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.48f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .heightIn(min = 78.dp)
            .let { if (testTag.isNotBlank()) it.testTag(testTag) else it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(TeaGreen, TeaGreenPrimary)
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.8.dp, TeaGold.copy(alpha = 0.45f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = Color.White,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SummaryCard(title: String, amount: String, color: androidx.compose.ui.graphics.Color, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = color.copy(alpha = 0.15f),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = amount, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
fun StockBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TeaGreenPrimary)
        Text(text = label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
    }
}

@Composable
fun TransactionCard(
    tx: TransactionRecord,
    currencyFormat: NumberFormat,
    onClick: () -> Unit = {}
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = when (tx.type) {
                            "SALE" -> TeaGreen.copy(alpha = 0.15f)
                            "SALE_RETURN" -> Color(0xFFB45309).copy(alpha = 0.15f)
                            "PURCHASE", "EXPENSE" -> TeaRed.copy(alpha = 0.15f)
                            else -> TeaGold.copy(alpha = 0.15f)
                        },
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = when (tx.type) {
                                "SALE_RETURN" -> "RETURN"
                                else -> tx.type
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (tx.type) {
                                "SALE" -> TeaGreen
                                "SALE_RETURN" -> Color(0xFFB45309)
                                "PURCHASE", "EXPENSE" -> TeaRed
                                else -> TeaGold
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = tx.partyName.ifBlank { "Cash Sale/Party" }, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                val itemsSummary = tx.items.joinToString(", ") { "${it.itemName} (${it.ctns}C ${it.pkts}P)" }
                Text(text = itemsSummary.ifBlank { tx.notes }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(text = currencyFormat.format(tx.totalAmount), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    text = if (tx.type == "EXPENSE") "Expense" else if (tx.paidAmount >= tx.totalAmount) "Paid" else "Due: ${currencyFormat.format(tx.totalAmount - tx.paidAmount)}",
                    fontSize = 11.sp,
                    color = if (tx.type == "EXPENSE") TeaRed else if (tx.paidAmount >= tx.totalAmount) TeaGreen else TeaRed
                )
                if (tx.type == "SALE" || tx.type == "PURCHASE" || tx.type == "SALE_RETURN") {
                    Surface(
                        color = TeaGreenPrimary.copy(alpha = 0.12f),
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = "View Bill", tint = TeaGreenPrimary, modifier = Modifier.size(12.dp))
                            Text("View", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TeaGreenPrimary)
                        }
                    }
                }
            }
        }
    }
}
