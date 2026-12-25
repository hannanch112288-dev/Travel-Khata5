package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DistributionProfile
import com.example.data.DistributionProfileManager
import com.example.data.DistributorCompanyManager
import com.example.data.DistributorCompanyProfile
import com.example.data.Party
import com.example.data.TeaItem
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.InvoicePdfGenerator
import com.example.util.ReportPdfGenerator
import com.example.util.StyledSaleRecoveryPdfGenerator
import com.example.util.WhatsAppShareHelper
import com.example.util.createRsNumberFormat
import com.example.viewmodel.DriveBackupUiState
import java.text.NumberFormat

enum class DashboardSection {
    HOME,
    DISTRIBUTION,
    COMPANY
}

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
    onOpenDistribution: () -> Unit = { onNavigateTab(10) },
    onOpenDailyLedger: () -> Unit = { onNavigateTab(11) },
    onOpenTeaGradeAnalytics: () -> Unit = { onNavigateTab(12) },
    onOpenProfitLoss: () -> Unit = onOpenReports,
    currentSection: DashboardSection = DashboardSection.HOME,
    onSectionChange: (DashboardSection) -> Unit = {},
    userEmail: String = "",
    driveState: DriveBackupUiState = DriveBackupUiState(),
    onBackupToDrive: () -> Unit = {},
    onRestoreFromDrive: () -> Unit = {},
    isDarkTheme: Boolean = false,
    onToggleDarkTheme: () -> Unit = {},
    distParties: List<Party> = emptyList(),
    distTransactions: List<TransactionRecord> = emptyList(),
    onSaveDistParty: (Party, (Boolean) -> Unit) -> Unit = { _, cb -> cb(true) },
    onAddDistTransaction: (TransactionRecord, (Boolean) -> Unit) -> Unit = { _, cb -> cb(true) }
) {
    val context = LocalContext.current
    val currencyFormat = remember { createRsNumberFormat() }
    var showDailySummary by remember { mutableStateOf(false) }
    var showAddShopDialog by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showShopsLedgerDialog by remember { mutableStateOf(false) }
    var showNewBillEditor by remember { mutableStateOf(false) }
    var editorInitialType by remember { mutableStateOf("SALE") }
    var editingTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var selectedTxForPreview by remember { mutableStateOf<TransactionRecord?>(null) }
    var showDistributionInfoDialog by remember { mutableStateOf(false) }
    var showCompanyInfoDialog by remember { mutableStateOf(false) }
    var showDistAddDistributorDialog by remember { mutableStateOf(false) }
    var showDistAddSaleDialog by remember { mutableStateOf(false) }
    var showDistRecoveryDialog by remember { mutableStateOf(false) }
    var showDistAddClaimDialog by remember { mutableStateOf(false) }
    var showDistGiftSchemeDialog by remember { mutableStateOf(false) }
    var showDistSpecialSchemeDialog by remember { mutableStateOf(false) }
    var showCompanySaleReportDialog by remember { mutableStateOf(false) }
    var profileRefreshKey by remember { mutableIntStateOf(0) }
    var companyRefreshKey by remember { mutableIntStateOf(0) }

    val profile = remember(context, driveState.restoreVersion, profileRefreshKey) {
        DistributionProfileManager(context).getProfile()
    }
    val companyProfile = remember(context, driveState.restoreVersion, companyRefreshKey) {
        DistributorCompanyManager(context).getCompanyProfile()
    }
    val customLogo = remember(profile.logoPath) { DistributionProfileManager.loadLogoBitmap(profile.logoPath) }

    val (totalCtns, totalPkts) = remember(items) {
        var ctns = 0
        var pkts = 0
        for (item in items) {
            ctns += item.stockCtns
            pkts += item.stockPkts
        }
        ctns to pkts
    }

    val (saleBillCount, saleReturnCount, expenseCount, paymentInCount) = remember(transactions) {
        var bills = 0
        var returns = 0
        var expenses = 0
        var payIn = 0
        for (tx in transactions) {
            when (tx.type) {
                "SALE", "PURCHASE" -> bills++
                "SALE_RETURN" -> returns++
                "EXPENSE" -> expenses++
                "PAYMENT_IN" -> payIn++
            }
        }
        listOf(bills, returns, expenses, payIn)
    }

    val distStats = remember(distTransactions) {
        var saleCount = 0; var saleMax = -1
        var recCount = 0; var recMax = -1
        var clmCount = 0; var clmMax = -1
        var gftCount = 0; var gftMax = -1
        var schCount = 0; var schMax = -1
        fun extractNum(s: String): Int {
            var n = 0
            var hasDigit = false
            for (ch in s) {
                if (ch in '0'..'9') {
                    n = n * 10 + (ch - '0')
                    hasDigit = true
                }
            }
            return if (hasDigit) n else -1
        }
        for (tx in distTransactions) {
            when (tx.type) {
                "SALE" -> {
                    saleCount++
                    val num = extractNum(tx.invoiceNo)
                    if (num > saleMax) saleMax = num
                }
                "PAYMENT_IN", "RECOVERY" -> {
                    recCount++
                    val num = extractNum(tx.invoiceNo)
                    if (num > recMax) recMax = num
                }
                "CLAIM" -> {
                    clmCount++
                    val num = extractNum(tx.invoiceNo)
                    if (num > clmMax) clmMax = num
                }
                "GIFT_SCHEME" -> {
                    gftCount++
                    val num = extractNum(tx.invoiceNo)
                    if (num > gftMax) gftMax = num
                }
                "SPECIAL_SCHEME" -> {
                    schCount++
                    val num = extractNum(tx.invoiceNo)
                    if (num > schMax) schMax = num
                }
            }
        }
        object {
            val sCount = saleCount; val nextInv = String.format(java.util.Locale.US, "INV-%04d", (if (saleMax >= 0) saleMax else saleCount) + 1)
            val rCount = recCount; val nextRec = String.format(java.util.Locale.US, "REC-%04d", (if (recMax >= 0) recMax else recCount) + 1)
            val cCount = clmCount; val nextClm = String.format(java.util.Locale.US, "CLM-%04d", (if (clmMax >= 0) clmMax else clmCount) + 1)
            val gCount = gftCount; val nextGft = String.format(java.util.Locale.US, "GFT-%04d", (if (gftMax >= 0) gftMax else gftCount) + 1)
            val tCount = schCount; val nextSch = String.format(java.util.Locale.US, "SCH-%04d", (if (schMax >= 0) schMax else schCount) + 1)
        }
    }
    val distSaleCount = distStats.sCount
    val distRecoveryCount = distStats.rCount
    val distClaimCount = distStats.cCount
    val distGiftCount = distStats.gCount
    val distSpecialCount = distStats.tCount
    val nextDistInvoiceNo = distStats.nextInv
    val nextDistRecoveryNo = distStats.nextRec
    val nextDistClaimNo = distStats.nextClm
    val nextDistGiftNo = distStats.nextGft
    val nextDistSpecialNo = distStats.nextSch

    if (currentSection != DashboardSection.HOME) {
        BackHandler {
            onSectionChange(DashboardSection.HOME)
        }
    }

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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onToggleDarkTheme,
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.White.copy(alpha = 0.14f), CircleShape)
                                    .testTag("home_theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                                    tint = TeaGold,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            if (customLogo != null) {
                                Surface(
                                    onClick = { onNavigateTab(5) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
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
        }

        if (currentSection == DashboardSection.HOME) {
            // Gmail & Google Drive Quick Backup / New-Phone Restore Strip
            if (userEmail.isNotBlank()) {
                item {
                    val highlightRestore = driveState.showNewPhoneRestoreBanner || transactions.isEmpty()
                    val bannerSurface = when {
                        highlightRestore && isDarkTheme -> Color(0xFF2D220B)
                        highlightRestore -> Color(0xFFFFFBEB)
                        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = bannerSurface,
                        border = BorderStroke(
                            1.dp,
                            if (highlightRestore) Color(0xFFD97706).copy(alpha = 0.55f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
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
                                color = if (highlightRestore) Color(0xFFD97706).copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AddToDrive,
                                        contentDescription = "Google Drive Backup",
                                        tint = if (highlightRestore) Color(0xFFD97706) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = userEmail,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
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
                                    color = if (highlightRestore) {
                                        if (isDarkTheme) Color(0xFFFCD34D) else Color(0xFF92400E)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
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

            // Flagship Executive Distribution Hub Button
            item {
                DashboardHubButton(
                    title = "Distribution",
                    subtitle = "New Bill • Recovery • Shops • Warehouse • Reports • P&L",
                    badgeText = "DISTRIBUTION HUB",
                    icon = Icons.Default.LocalShipping,
                    accentColor = TeaGreenPrimary,
                    gradientColors = listOf(Color(0xFF0A3A2B), Color(0xFF145943), Color(0xFF1D7458)),
                    metrics = listOf(
                        "BILLS" to "$saleBillCount",
                        "SHOPS" to "${parties.size}",
                        "STOCK" to "$totalCtns CTN"
                    ),
                    isExecutiveHero = true,
                    onClick = { onSectionChange(DashboardSection.DISTRIBUTION) },
                    testTag = "home_distribution_hub_button"
                )
            }

            // Flagship Executive Company Hub Button
            item {
                val activeCompShort = companyProfile.companyName.ifBlank { "Set Info" }.let {
                    if (it.length > 10) it.take(10) + "…" else it
                }
                DashboardHubButton(
                    title = "Company",
                    subtitle = "Distributor Ledger • Sale Report • Claims & Schemes",
                    badgeText = "COMPANY HUB",
                    icon = Icons.Default.Business,
                    accentColor = Color(0xFF1D4ED8),
                    gradientColors = listOf(Color(0xFF0E2552), Color(0xFF1A3F85), Color(0xFF2152B0)),
                    metrics = listOf(
                        "PARTIES" to "${distParties.size}",
                        "SALES" to "$distSaleCount",
                        "COMPANY" to activeCompShort
                    ),
                    isExecutiveHero = true,
                    onClick = { onSectionChange(DashboardSection.COMPANY) },
                    testTag = "home_company_hub_button"
                )
            }

            // Interactive Daily / Weekly / Monthly Sales + Recovery & Distribution (CTN, PKT, KGS) Trend Graph
            item(key = "home_sales_distribution_trend_chart") {
                SalesAnalyticsChartCard(
                    transactions = transactions,
                    defaultMode = AnalyticsPeriodMode.DAILY,
                    defaultMetricMode = AnalyticsMetricMode.SALES_RECOVERY,
                    defaultChartStyle = AnalyticsChartStyle.TREND
                )
            }
        } else if (currentSection == DashboardSection.DISTRIBUTION) {
            item {
                DistributionHeaderWithInfoCard(
                    profile = profile,
                    onBack = { onSectionChange(DashboardSection.HOME) },
                    onEditInfo = { showDistributionInfoDialog = true }
                )
            }

            // Professional 2-Column Action Grid inside Distribution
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
                            subtitle = "$saleBillCount bills",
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
                            title = "Add Shop",
                            subtitle = "${parties.size} saved",
                            icon = Icons.Default.PersonAdd,
                            accentColor = TeaGreenPrimary,
                            onClick = { showAddShopDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "home_add_shop_button"
                        )
                        DashboardActionTile(
                            title = "Shops Ledger",
                            subtitle = "Khata statement",
                            icon = Icons.Default.MenuBook,
                            accentColor = Color(0xFF0F766E),
                            onClick = { showShopsLedgerDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "home_shops_ledger_button"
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
                            subtitle = "$saleReturnCount returns",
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
                            subtitle = "$expenseCount entries",
                            icon = Icons.Default.Receipt,
                            accentColor = TeaRed,
                            onClick = { onOpenExpenses() },
                            modifier = Modifier.weight(1f),
                            testTag = "home_expenses_button"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardActionTile(
                            title = "Daily Delivery",
                            subtitle = "CTN • PKT • KGS summary",
                            icon = Icons.Default.LocalShipping,
                            accentColor = Color(0xFF0284C7),
                            onClick = { onOpenDistribution() },
                            modifier = Modifier.weight(1f),
                            testTag = "home_daily_distribution_button"
                        )
                        DashboardActionTile(
                            title = "Profit & Loss",
                            subtitle = "Nafa / Nuqsan report",
                            icon = Icons.Default.TrendingUp,
                            accentColor = Color(0xFF16A34A),
                            onClick = { onOpenProfitLoss() },
                            modifier = Modifier.weight(1f),
                            testTag = "home_profit_loss_button"
                        )
                    }
                    DashboardHubButton(
                        title = "Daily Ledger",
                        subtitle = "Cash flow • CTN, PKT & KGS summary • PDF",
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = TeaGreenPrimary,
                        onClick = onOpenDailyLedger,
                        testTag = "distribution_daily_ledger_button"
                    )
                    DashboardHubButton(
                        title = "Tea Grade Analytics",
                        subtitle = "Weekly & monthly grade trends • line, bar & share",
                        icon = Icons.Default.BarChart,
                        accentColor = Color(0xFF0284C7),
                        onClick = onOpenTeaGradeAnalytics,
                        testTag = "distribution_grade_analytics_button"
                    )
                }
            }
        } else {
            // Company Information card
            item {
                CompanyHeaderWithInfoCard(
                    companyProfile = companyProfile,
                    onBack = { onSectionChange(DashboardSection.HOME) },
                    onEditInfo = { showCompanyInfoDialog = true },
                    onSelectCompany = { compName ->
                        DistributorCompanyManager(context).selectActiveCompany(compName)
                        companyRefreshKey++
                    }
                )
            }

            // 6 Quick Actions right below Company Information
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
                            title = "Add Distributor",
                            subtitle = "${distParties.size} saved",
                            icon = Icons.Default.PersonAdd,
                            accentColor = TeaGreenPrimary,
                            onClick = { showDistAddDistributorDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "company_add_distributor_button"
                        )
                        DashboardActionTile(
                            title = "Add Sale",
                            subtitle = "$distSaleCount bills",
                            icon = Icons.Default.Receipt,
                            accentColor = TeaGreenDark,
                            onClick = { showDistAddSaleDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "company_add_sale_button"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardActionTile(
                            title = "Recovery",
                            subtitle = "$distRecoveryCount entries",
                            icon = Icons.Default.Payments,
                            accentColor = Color(0xFF15803D),
                            onClick = { showDistRecoveryDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "company_recovery_button"
                        )
                        DashboardActionTile(
                            title = "Add Claim",
                            subtitle = "$distClaimCount claims",
                            icon = Icons.Default.AssignmentLate,
                            accentColor = Color(0xFFC2410C),
                            onClick = { showDistAddClaimDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "company_add_claim_button"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardActionTile(
                            title = "Gift",
                            subtitle = "$distGiftCount schemes",
                            icon = Icons.Default.CardGiftcard,
                            accentColor = Color(0xFF6D28D9),
                            onClick = { showDistGiftSchemeDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "company_gift_button"
                        )
                        DashboardActionTile(
                            title = "Special T.O",
                            subtitle = "$distSpecialCount offers",
                            icon = Icons.Default.LocalOffer,
                            accentColor = Color(0xFF0D9488),
                            onClick = { showDistSpecialSchemeDialog = true },
                            modifier = Modifier.weight(1f),
                            testTag = "company_special_to_button"
                        )
                    }
                }
            }

            // Distributor Ledger Button inside Company
            item {
                DashboardHubButton(
                    title = "Distributor Ledger",
                    subtitle = "${distParties.size} distributors • Accounts, Statements & PDF",
                    icon = Icons.Default.MenuBook,
                    accentColor = Color(0xFF1D4ED8),
                    onClick = onOpenDistributorLedger,
                    testTag = "home_distributor_ledger_button"
                )
            }

            // Daily / Weekly / Monthly Sale Report Button inside Company
            item {
                DashboardHubButton(
                    title = "Sale Report",
                    subtitle = "Daily • Weekly • Monthly • CTN/PKT/KGS & PDF",
                    icon = Icons.Default.BarChart,
                    accentColor = Color(0xFF0F766E),
                    onClick = { showCompanySaleReportDialog = true },
                    testTag = "company_sale_report_button"
                )
            }

            // Daily / Weekly / Monthly Sale & Recovery % Card inside Company
            item {
                SaleRecoveryPercentCard(
                    companyProfile = companyProfile,
                    transactions = distTransactions,
                    currencyFormat = currencyFormat,
                    onOpenReport = { showCompanySaleReportDialog = true }
                )
            }
        }
    }

    if (showCompanySaleReportDialog) {
        CompanySaleReportDialog(
            companyProfile = companyProfile,
            transactions = distTransactions,
            onDismiss = { showCompanySaleReportDialog = false }
        )
    }

    if (showDailySummary) {
        DailyLedgerSummaryDialog(
            transactions = transactions,
            currencyFormat = currencyFormat,
            onDismiss = { showDailySummary = false }
        )
    }

    if (showAddShopDialog) {
        AddEditPartyDialog(
            party = null,
            onDismiss = { showAddShopDialog = false },
            onSave = { party ->
                onSaveParty(party) { success ->
                    if (success) showAddShopDialog = false
                }
            }
        )
    }

    if (showRecoveryDialog) {
        RecoveryDialog(
            parties = parties,
            nextVoucherNumber = "REC-${1001 + paymentInCount}",
            currencyFormat = currencyFormat,
            onDismiss = { showRecoveryDialog = false },
            onSaveRecovery = onAddTransaction
        )
    }

    if (showShopsLedgerDialog) {
        PartyLedgerDialog(
            parties = parties,
            transactions = transactions,
            currencyFormat = currencyFormat,
            onDismiss = { showShopsLedgerDialog = false },
            onRecordRecovery = { showRecoveryDialog = true }
        )
    }

    if (showNewBillEditor) {
        val currentEdit = editingTx
        val nextNo = if (editorInitialType == "SALE_RETURN") {
            "SR-${saleReturnCount + 1}"
        } else {
            "${saleBillCount + 1}"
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

    if (showDistributionInfoDialog) {
        DistributionInformationDialog(
            initialProfile = profile,
            onDismiss = { showDistributionInfoDialog = false },
            onLogoChanged = { profileRefreshKey++ },
            onSave = { updated ->
                DistributionProfileManager(context).saveProfile(updated)
                profileRefreshKey++
                showDistributionInfoDialog = false
                Toast.makeText(context, "Distribution information saved", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showCompanyInfoDialog) {
        DistributorProfileDialog(
            onProfileUpdated = { _ ->
                companyRefreshKey++
            },
            onDismiss = { showCompanyInfoDialog = false }
        )
    }

    if (showDistAddDistributorDialog) {
        AddDistributorContactDialog(
            editingParty = null,
            onDismiss = { showDistAddDistributorDialog = false },
            onSaveDistributor = { party, callback ->
                onSaveDistParty(party) { success ->
                    callback(success)
                    if (success) {
                        showDistAddDistributorDialog = false
                        Toast.makeText(context, "Distributor saved", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showDistAddSaleDialog) {
        AddDistributorSaleDialog(
            parties = distParties,
            nextInvoiceNumber = nextDistInvoiceNo,
            editingTx = null,
            onRequestAddDistributor = { showDistAddDistributorDialog = true },
            onViewSale = null,
            onDeleteSale = null,
            onDismiss = { showDistAddSaleDialog = false },
            onSaveSale = { txToSave, callback ->
                onAddDistTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showDistAddSaleDialog = false
                        Toast.makeText(context, "Distributor sale saved", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showDistRecoveryDialog) {
        RecoveryDialog(
            parties = distParties,
            nextVoucherNumber = nextDistRecoveryNo,
            currencyFormat = currencyFormat,
            onDismiss = { showDistRecoveryDialog = false },
            onSaveRecovery = { txToSave, callback ->
                onAddDistTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showDistRecoveryDialog = false
                        Toast.makeText(context, "Recovery recorded", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showDistAddClaimDialog) {
        AddClaimDialog(
            parties = distParties,
            nextClaimNumber = nextDistClaimNo,
            onDismiss = { showDistAddClaimDialog = false },
            onSaveClaim = { txToSave, callback ->
                onAddDistTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showDistAddClaimDialog = false
                        Toast.makeText(context, "Claim saved", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showDistGiftSchemeDialog) {
        AddGiftSchemeDialog(
            parties = distParties,
            nextSchemeNumber = nextDistGiftNo,
            onDismiss = { showDistGiftSchemeDialog = false },
            onSaveGiftScheme = { txToSave, callback ->
                onAddDistTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showDistGiftSchemeDialog = false
                        Toast.makeText(context, "Gift scheme saved", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showDistSpecialSchemeDialog) {
        AddSpecialSchemeDialog(
            parties = distParties,
            nextSchemeNumber = nextDistSpecialNo,
            onDismiss = { showDistSpecialSchemeDialog = false },
            onSaveSpecialScheme = { txToSave, callback ->
                onAddDistTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showDistSpecialSchemeDialog = false
                        Toast.makeText(context, "Special T.O saved", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
  }
}

@Composable
private fun SaleRecoveryPercentCard(
    companyProfile: DistributorCompanyProfile,
    transactions: List<TransactionRecord>,
    currencyFormat: NumberFormat,
    onOpenReport: () -> Unit = {}
) {
    val context = LocalContext.current
    val metrics = remember(transactions) {
        val now = java.util.Calendar.getInstance()
        val year = now.get(java.util.Calendar.YEAR)
        val dayOfYear = now.get(java.util.Calendar.DAY_OF_YEAR)
        val weekOfYear = now.get(java.util.Calendar.WEEK_OF_YEAR)
        val month = now.get(java.util.Calendar.MONTH)
        val scratch = java.util.Calendar.getInstance()

        var dSale = 0.0; var dRec = 0.0
        var wSale = 0.0; var wRec = 0.0
        var mSale = 0.0; var mRec = 0.0

        for (tx in transactions) {
            val isSale = tx.type == "SALE"
            val isRec = tx.type == "PAYMENT_IN" || tx.type == "RECOVERY"
            if (!isSale && !isRec) continue

            scratch.timeInMillis = tx.date
            if (scratch.get(java.util.Calendar.YEAR) != year) continue

            val saleAmt = if (isSale) tx.totalAmount else 0.0
            val recAmt = if (isSale) {
                tx.paidAmount.coerceAtLeast(0.0)
            } else {
                if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
            }

            if (scratch.get(java.util.Calendar.DAY_OF_YEAR) == dayOfYear) {
                dSale += saleAmt
                dRec += recAmt
            }
            if (scratch.get(java.util.Calendar.WEEK_OF_YEAR) == weekOfYear) {
                wSale += saleAmt
                wRec += recAmt
            }
            if (scratch.get(java.util.Calendar.MONTH) == month) {
                mSale += saleAmt
                mRec += recAmt
            }
        }

        fun pct(sale: Double, rec: Double): Int =
            if (sale > 0.0) ((rec / sale) * 100.0).toInt().coerceIn(0, 999) else 0

        listOf(
            "Daily" to Triple(dSale, dRec, pct(dSale, dRec)),
            "Weekly" to Triple(wSale, wRec, pct(wSale, wRec)),
            "Monthly" to Triple(mSale, mRec, pct(mSale, mRec))
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.55f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("company_sale_recovery_percent_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenReport),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.TrendingUp,
                            contentDescription = "Sale and Recovery Percentage",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sale & Recovery %",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Daily • Weekly • Monthly performance",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = "Open Report",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                metrics.forEach { (label, values) ->
                    val (sale, recovery, pct) = values
                    val progress = (pct / 100f).coerceIn(0f, 1f)
                    val accent = when {
                        sale <= 0.0 -> MaterialTheme.colorScheme.onSurfaceVariant
                        pct >= 80 -> Color(0xFF16A34A)
                        pct >= 50 -> Color(0xFFD97706)
                        else -> TeaRed
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("company_recovery_pct_${label.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = label.uppercase(),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$pct%",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent
                            )
                            LinearProgressIndicator(
                                progress = { progress },
                                color = accent,
                                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Text(
                                text = "S: ${currencyFormat.format(sale).removePrefix("Rs").trim()}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "R: ${currencyFormat.format(recovery).removePrefix("Rs").trim()}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Styled PDF Export Row: D/W/M Sale & Recovery PDF | Distributor Ledger PDF | WhatsApp
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        val file = StyledSaleRecoveryPdfGenerator.generateCombinedCompanySaleRecoveryPdf(
                            context = context,
                            companyProfile = companyProfile,
                            transactions = transactions
                        )
                        val saved = ReportPdfGenerator.savePdfToDownloads(
                            context,
                            file,
                            "Sale_Recovery_DWM_${companyProfile.companyName.ifBlank { "Company" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.pdf"
                        )
                        Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
                        ReportPdfGenerator.openPdfPreview(context, file)
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .heightIn(min = 48.dp)
                        .testTag("company_recovery_export_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = "Export Sale and Recovery PDF",
                        tint = Color(0xFF1D4ED8),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Report PDF",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1D4ED8),
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = {
                        val file = ReportPdfGenerator.generateDistributorLedgerPdf(
                            context = context,
                            companyProfile = companyProfile,
                            distributor = null,
                            transactions = transactions,
                            periodLabel = "All Time"
                        )
                        val saved = ReportPdfGenerator.savePdfToDownloads(
                            context,
                            file,
                            "Distributor_Ledger_All.pdf"
                        )
                        Toast.makeText(context, "Saved Ledger PDF: $saved", Toast.LENGTH_LONG).show()
                        ReportPdfGenerator.openPdfPreview(context, file)
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .heightIn(min = 48.dp)
                        .testTag("company_ledger_export_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = "Export Distributor Ledger PDF",
                        tint = TeaGreenPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Ledger PDF",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TeaGreenPrimary,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = {
                        val file = StyledSaleRecoveryPdfGenerator.generateCombinedCompanySaleRecoveryPdf(
                            context = context,
                            companyProfile = companyProfile,
                            transactions = transactions
                        )
                        WhatsAppShareHelper.sharePdfToWhatsApp(
                            context = context,
                            pdfFile = file,
                            caption = "*${companyProfile.companyName.ifBlank { "Company" }}* - Daily / Weekly / Monthly Sale & Recovery Report",
                            subject = "Sale_Recovery_DWM.pdf"
                        )
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(com.example.ui.theme.TeaWhatsApp.copy(alpha = 0.14f), CircleShape)
                        .testTag("company_recovery_whatsapp_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share Sale & Recovery PDF on WhatsApp",
                        tint = com.example.ui.theme.TeaWhatsApp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DistributionHeaderWithInfoCard(
    profile: DistributionProfile,
    onBack: () -> Unit,
    onEditInfo: () -> Unit
) {
    val logoBitmap = remember(profile.logoPath) { DistributionProfileManager.loadLogoBitmap(profile.logoPath) }
    val isConfigured = profile.name.isNotBlank() && (profile.mobile1.isNotBlank() || profile.address.isNotBlank() || profile.city.isNotBlank())

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.6f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("distribution_information_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Emerald Gradient Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("distribution_hub_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Dashboard",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DISTRIBUTION",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TeaGold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = "Distribution Information",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = onEditInfo,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = TeaGold,
                        contentColor = TeaGreenDark
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("distribution_edit_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Distribution Information",
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "Edit", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(Brush.horizontalGradient(listOf(TeaGold, TeaGold.copy(alpha = 0.35f), TeaGold)))
            )

            // Compact Profile Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditInfo)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.5.dp, TeaGold, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoBitmap != null) {
                            Image(
                                bitmap = logoBitmap.asImageBitmap(),
                                contentDescription = "Distribution Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = "Distribution Logo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = profile.name.ifBlank { "Set Distribution Name" },
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = if (isConfigured) Icons.Default.Verified else Icons.Default.AddCircleOutline,
                                contentDescription = null,
                                tint = if (isConfigured) MaterialTheme.colorScheme.primary else Color(0xFFD97706),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        val phones = listOfNotNull(
                            profile.mobile1.takeIf { it.isNotBlank() }?.let { "M1: $it" },
                            profile.mobile2.takeIf { it.isNotBlank() }?.let { "M2: $it" }
                        ).joinToString("  •  ")
                        Text(
                            text = phones.ifBlank { "M1 & M2 not set" },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val loc = listOf(profile.address, profile.city).filter { it.isNotBlank() }.joinToString(", ")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Address and City",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = loc.ifBlank { "Tap Edit to add Address, City & Logo" },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompanyHeaderWithInfoCard(
    companyProfile: DistributorCompanyProfile,
    onBack: () -> Unit,
    onEditInfo: () -> Unit,
    onSelectCompany: (String) -> Unit
) {
    val companyLogoBitmap = remember(companyProfile.logoPath) {
        DistributorCompanyManager.loadLogoBitmap(companyProfile.logoPath)
    }
    val hasCompany = companyProfile.companyName.isNotBlank()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.6f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("company_information_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Corporate Gradient Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF0B2E2B), Color(0xFF154B75))))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("company_hub_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Dashboard",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "COMPANY",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TeaGold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = "Company Information",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = onEditInfo,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = TeaGold,
                        contentColor = Color(0xFF0B2E2B)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("company_edit_info_button")
                ) {
                    Icon(
                        imageVector = if (hasCompany) Icons.Default.Edit else Icons.Default.AddBusiness,
                        contentDescription = "Edit Company Information",
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (hasCompany) "Edit" else "+ Add",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(Brush.horizontalGradient(listOf(TeaGold, TeaGold.copy(alpha = 0.35f), TeaGold)))
            )

            // Compact Corporate Profile Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditInfo)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.5.dp, TeaGold, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (companyLogoBitmap != null) {
                            Image(
                                bitmap = companyLogoBitmap.asImageBitmap(),
                                contentDescription = "Company Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Business,
                                contentDescription = "Company Logo",
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = companyProfile.companyName.ifBlank { "Add Your Company" },
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = if (hasCompany) Icons.Default.Verified else Icons.Default.AddBusiness,
                                contentDescription = null,
                                tint = if (hasCompany) Color(0xFF1D4ED8) else Color(0xFFD97706),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        val location = listOf(companyProfile.address, companyProfile.city)
                            .filter { it.isNotBlank() }
                            .joinToString(", ")
                        Text(
                            text = location.ifBlank { "Tap Edit to add Address, City & Logo" },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (companyProfile.savedCompanies.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(companyProfile.savedCompanies) { comp ->
                            val isSelected = comp.equals(companyProfile.companyName, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectCompany(comp) },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                label = {
                                    Text(
                                        text = comp,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileInfoTile(
    label: String,
    value: String,
    icon: ImageVector,
    isPlaceholder: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.7.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = value,
                    fontSize = 12.sp,
                    fontWeight = if (isPlaceholder) FontWeight.Normal else FontWeight.Bold,
                    color = if (isPlaceholder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProfileLocationRow(
    label: String,
    value: String,
    icon: ImageVector,
    isPlaceholder: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.14f),
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.7.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontSize = 12.5.sp,
                fontWeight = if (isPlaceholder) FontWeight.Normal else FontWeight.SemiBold,
                color = if (isPlaceholder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DistributionInformationDialog(
    initialProfile: DistributionProfile,
    onDismiss: () -> Unit,
    onLogoChanged: () -> Unit = {},
    onSave: (DistributionProfile) -> Unit
) {
    val context = LocalContext.current
    val manager = remember(context) { DistributionProfileManager(context) }

    var name by remember(initialProfile) { mutableStateOf(initialProfile.name) }
    var mobile1 by remember(initialProfile) { mutableStateOf(initialProfile.mobile1) }
    var mobile2 by remember(initialProfile) { mutableStateOf(initialProfile.mobile2) }
    var address by remember(initialProfile) { mutableStateOf(initialProfile.address) }
    var city by remember(initialProfile) { mutableStateOf(initialProfile.city) }
    var logoPath by remember(initialProfile) { mutableStateOf(initialProfile.logoPath) }
    val logoBitmap = remember(logoPath) { DistributionProfileManager.loadLogoBitmap(logoPath) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedPath = manager.saveLogoFromUri(uri)
            if (savedPath != null) {
                logoPath = savedPath
                onLogoChanged()
                Toast.makeText(context, "Distribution logo saved", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not load selected logo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Storefront,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("Distribution Information", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Distribution Logo Upload / Preview / Remove Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.2.dp, TeaGold.copy(alpha = 0.65f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (logoBitmap != null) {
                                Image(
                                    bitmap = logoBitmap.asImageBitmap(),
                                    contentDescription = "Distribution Logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = "No Distribution Logo",
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Distribution Logo",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (logoBitmap != null) "Shown on Bills & Home" else "Tap Logo to upload",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    logoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dist_info_pick_logo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = "Upload Distribution Logo",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (logoBitmap != null) "Change" else "Logo",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (logoBitmap != null) {
                                TextButton(
                                    onClick = {
                                        manager.removeLogo()
                                        logoPath = ""
                                        onLogoChanged()
                                        Toast.makeText(context, "Distribution logo removed", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("dist_info_remove_logo_button")
                                ) {
                                    Text(
                                        text = "Remove",
                                        fontSize = 11.5.sp,
                                        color = TeaRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Distribution Name") },
                    leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("dist_info_name_input")
                )
                OutlinedTextField(
                    value = mobile1,
                    onValueChange = { mobile1 = it },
                    label = { Text("Mobile 1") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("dist_info_mobile1_input")
                )
                OutlinedTextField(
                    value = mobile2,
                    onValueChange = { mobile2 = it },
                    label = { Text("Mobile 2") },
                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("dist_info_mobile2_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("dist_info_address_input")
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("City") },
                    leadingIcon = { Icon(Icons.Default.LocationCity, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("dist_info_city_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        DistributionProfile(
                            name = name.trim(),
                            address = address.trim(),
                            city = city.trim(),
                            mobile1 = mobile1.trim(),
                            mobile2 = mobile2.trim(),
                            logoPath = logoPath
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                modifier = Modifier.heightIn(min = 48.dp).testTag("dist_info_save_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun DashboardSubSectionHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    backButtonTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.25f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(backButtonTag)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Dashboard",
                    tint = TeaGreenDark
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TeaGreenDark
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = Color(0xFF4B5563),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DashboardHubButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    badgeText: String? = null,
    gradientColors: List<Color>? = null,
    metrics: List<Pair<String, String>> = emptyList(),
    isExecutiveHero: Boolean = false
) {
    if (isExecutiveHero) {
        val colors = gradientColors ?: listOf(TeaGreenDark, accentColor)
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 8.dp,
            color = Color.Transparent,
            border = BorderStroke(1.3.dp, TeaGold.copy(alpha = 0.72f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(colors))
            ) {
                // Subtle decorative overlapping orbs for depth
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 26.dp, y = (-26).dp)
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(TeaGold.copy(alpha = 0.11f))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = (-30).dp, y = 30.dp)
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Gold-rimmed icon medallion
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.75f)),
                            shadowElevation = 2.dp,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = title,
                                    tint = TeaGold,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (!badgeText.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = TeaGold.copy(alpha = 0.2f),
                                    border = BorderStroke(0.6.dp, TeaGold.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.9.sp,
                                        color = TeaGold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = title,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = TeaGold,
                            shadowElevation = 2.dp,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = "Open $title",
                                    tint = Color(0xFF1A1400),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Mini Live KPI Bar
                    if (metrics.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            metrics.forEach { (label, value) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.11f),
                                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.16f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                            color = TeaGold.copy(alpha = 0.92f),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = value,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 4.dp,
            color = Color.Transparent,
            border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                                accentColor.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = accentColor,
                        shadowElevation = 3.dp,
                        border = BorderStroke(0.8.dp, TeaGold.copy(alpha = 0.5f)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = TeaGold,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.14f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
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
