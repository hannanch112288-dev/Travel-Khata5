package com.example.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DistributorCompanyManager
import com.example.data.DistributorCompanyProfile
import com.example.data.Party
import com.example.data.TeaItem
import com.example.data.TransactionItem
import com.example.data.TransactionRecord
import com.example.ui.theme.*
import com.example.util.ReportPdfGenerator
import com.example.util.WhatsAppShareHelper
import com.example.util.createRsNumberFormat
import com.example.util.formatInvoiceDate
import com.example.util.formatNumberClean
import com.example.util.formatRs
import com.example.util.resolvedQuantity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DistLedgerTab(val label: String) {
    LEDGER("Ledger"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    SALE("Sale"),
    RECOVERY("Recovery"),
    CLAIMS("Claims"),
    GIFT_SCHEME("Gift Scheme"),
    SPECIAL_SCHEME("Special / T.O")
}

enum class DistPeriodFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month")
}

data class DistPeriodSummary(
    val title: String,
    val subtitle: String,
    val billCount: Int,
    val totalCtns: Int,
    val totalKgs: Double,
    val totalSales: Double,
    val totalRecovery: Double,
    val totalClaims: Double,
    val netBalance: Double
)

data class DistLedgerRow(
    val tx: TransactionRecord,
    val debit: Double,
    val credit: Double,
    val runningBalance: Double
)

private val SaleAccentColor = TeaGreenDark
private val RecoveryAccentColor = Color(0xFF15803D)
private val ClaimAccentColor = Color(0xFFC2410C)
private val GiftAccentColor = Color(0xFF6D28D9)
private val SpecialSchemeAccentColor = Color(0xFF0D9488)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DistributorLedgerScreen(
    parties: List<Party>,
    items: List<TeaItem>,
    transactions: List<TransactionRecord>,
    onAddRecovery: (TransactionRecord, (Boolean) -> Unit) -> Unit,
    onAddTransaction: (TransactionRecord, (Boolean) -> Unit) -> Unit,
    onUpdateTransaction: (TransactionRecord, TransactionRecord, (Boolean) -> Unit) -> Unit,
    onDeleteTransaction: (TransactionRecord) -> Unit,
    onSaveParty: (Party, (Boolean) -> Unit) -> Unit,
    onDeleteParty: (String) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val companyManager = remember(context) { DistributorCompanyManager(context) }
    var companyProfile by remember { mutableStateOf(companyManager.getCompanyProfile()) }

    var selectedTab by remember { mutableStateOf(DistLedgerTab.LEDGER) }
    var periodFilter by remember { mutableStateOf(DistPeriodFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showAnalyticsChart by remember { mutableStateOf(false) }
    var selectedPartyFilter by remember { mutableStateOf<Party?>(null) }

    // Keep selectedPartyFilter synced with latest Room party data
    LaunchedEffect(parties) {
        val current = selectedPartyFilter ?: return@LaunchedEffect
        selectedPartyFilter = parties.firstOrNull {
            (current.id.isNotBlank() && it.id == current.id) ||
                it.name.equals(current.name, ignoreCase = true)
        }
    }

    // Dialog state controllers
    var showAddSaleDialog by remember { mutableStateOf(false) }
    var viewingSaleTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var editingSaleTx by remember { mutableStateOf<TransactionRecord?>(null) }

    var showAddContactDialog by remember { mutableStateOf(false) }
    var editingParty by remember { mutableStateOf<Party?>(null) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showAddClaimDialog by remember { mutableStateOf(false) }
    var showGiftSchemeDialog by remember { mutableStateOf(false) }
    var viewingGiftTx by remember { mutableStateOf<TransactionRecord?>(null) }

    var showSpecialSchemeDialog by remember { mutableStateOf(false) }
    var viewingSpecialSchemeTx by remember { mutableStateOf<TransactionRecord?>(null) }

    var viewingSimpleTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var showLedgerViewDialog by remember { mutableStateOf(false) }
    var pendingDeleteTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var pendingDeleteParty by remember { mutableStateOf<Party?>(null) }

    // Filter transactions
    val filteredTransactions = remember(transactions, periodFilter, searchQuery, selectedPartyFilter) {
        transactions.filter { tx ->
            val matchPeriod = matchesPeriod(tx.date, periodFilter)
            val matchSearch = matchesDistSearch(tx, searchQuery)
            val matchParty = selectedPartyFilter == null ||
                    (selectedPartyFilter!!.id.isNotBlank() && tx.partyId == selectedPartyFilter?.id) ||
                    tx.partyName.equals(selectedPartyFilter?.name, ignoreCase = true)
            matchPeriod && matchSearch && matchParty
        }
    }

    val saleList = remember(filteredTransactions) {
        filteredTransactions.filter { it.type == "SALE" }
    }
    val recoveryList = remember(filteredTransactions) {
        filteredTransactions.filter { it.type == "PAYMENT_IN" || it.type == "RECOVERY" }
    }
    val claimsList = remember(filteredTransactions) {
        filteredTransactions.filter { it.type == "CLAIM" }
    }
    val giftSchemeList = remember(filteredTransactions) {
        filteredTransactions.filter { it.type == "GIFT_SCHEME" }
    }
    val specialSchemeList = remember(filteredTransactions) {
        filteredTransactions.filter { it.type == "SPECIAL_SCHEME" }
    }

    // Totals (include opening balance when viewing full unfiltered period & partial paidAmount on sales)
    val openingBalanceTotal = remember(selectedPartyFilter, parties, periodFilter, searchQuery) {
        if (periodFilter == DistPeriodFilter.ALL && searchQuery.isBlank()) {
            selectedPartyFilter?.openingBalance ?: parties.sumOf { it.openingBalance }
        } else {
            0.0
        }
    }
    val totalNetSale = remember(saleList) { saleList.sumOf { it.totalAmount } }
    val totalSalePaid = remember(saleList) { saleList.sumOf { it.paidAmount } }
    val totalRecovery = remember(recoveryList, totalSalePaid) {
        recoveryList.sumOf { if (it.paidAmount > 0) it.paidAmount else it.totalAmount } + totalSalePaid
    }
    val totalClaims = remember(claimsList) { claimsList.sumOf { it.totalAmount } }
    val totalReturns = remember(filteredTransactions) {
        filteredTransactions.filter { it.type == "SALE_RETURN" }.sumOf { it.totalAmount - it.paidAmount }
    }
    val totalMarketDue = openingBalanceTotal + totalNetSale - totalRecovery - totalClaims - totalReturns

    val totalCtns = remember(saleList) {
        saleList.sumOf { tx -> tx.items.sumOf { it.ctns } }
    }
    val totalKgs = remember(saleList) {
        saleList.sumOf { tx -> tx.items.sumOf { if (it.kgs > 0.0) it.kgs else it.resolvedQuantity() } }
    }

    // Next sequential numbers
    val nextInvoiceNumber = remember(transactions) {
        val maxInv = transactions
            .filter { it.type == "SALE" }
            .mapNotNull { it.invoiceNo.filter { ch -> ch.isDigit() }.toIntOrNull() }
            .maxOrNull() ?: transactions.count { it.type == "SALE" }
        String.format(Locale.US, "INV-%04d", maxInv + 1)
    }

    val nextRecoveryNumber = remember(transactions) {
        val maxRec = transactions
            .filter { it.type == "PAYMENT_IN" || it.type == "RECOVERY" }
            .mapNotNull { it.invoiceNo.filter { ch -> ch.isDigit() }.toIntOrNull() }
            .maxOrNull() ?: transactions.count { it.type == "PAYMENT_IN" || it.type == "RECOVERY" }
        String.format(Locale.US, "REC-%04d", maxRec + 1)
    }

    val nextClaimNumber = remember(transactions) {
        val maxClm = transactions
            .filter { it.type == "CLAIM" }
            .mapNotNull { it.invoiceNo.filter { ch -> ch.isDigit() }.toIntOrNull() }
            .maxOrNull() ?: transactions.count { it.type == "CLAIM" }
        String.format(Locale.US, "CLM-%04d", maxClm + 1)
    }

    val nextGiftSchemeNumber = remember(transactions) {
        val maxGft = transactions
            .filter { it.type == "GIFT_SCHEME" }
            .mapNotNull { it.invoiceNo.filter { ch -> ch.isDigit() }.toIntOrNull() }
            .maxOrNull() ?: transactions.count { it.type == "GIFT_SCHEME" }
        String.format(Locale.US, "GFT-%04d", maxGft + 1)
    }

    val nextSpecialSchemeNumber = remember(transactions) {
        val maxSch = transactions
            .filter { it.type == "SPECIAL_SCHEME" }
            .mapNotNull { it.invoiceNo.filter { ch -> ch.isDigit() }.toIntOrNull() }
            .maxOrNull() ?: transactions.count { it.type == "SPECIAL_SCHEME" }
        String.format(Locale.US, "SCH-%04d", maxSch + 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Distributor Ledger",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = companyProfile.companyName.ifBlank { "Travel Khata" },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("dist_ledger_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    // Toggle Analytics Chart
                    IconButton(
                        onClick = { showAnalyticsChart = !showAnalyticsChart },
                        modifier = Modifier.size(48.dp).testTag("dist_toggle_analytics_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = "Sales Analytics Chart",
                            tint = if (showAnalyticsChart) TeaGreenPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Open In-App Statement View
                    IconButton(
                        onClick = { showLedgerViewDialog = true },
                        modifier = Modifier.size(48.dp).testTag("dist_top_view_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = "View Distributor Ledger",
                            tint = TeaGreenPrimary
                        )
                    }

                    // Share / Export Ledger PDF
                    IconButton(
                        onClick = {
                            val pdfFile = ReportPdfGenerator.generateDistributorLedgerPdf(
                                context = context,
                                companyProfile = companyProfile,
                                distributor = selectedPartyFilter,
                                transactions = filteredTransactions,
                                periodLabel = periodFilter.label,
                                openingBalanceOverride = openingBalanceTotal
                            )
                            val savedPath = ReportPdfGenerator.savePdfToDownloads(
                                context = context,
                                sourceFile = pdfFile,
                                displayFileName = "Distributor_Ledger_${(selectedPartyFilter?.name ?: "All").replace(Regex("[^a-zA-Z0-9_-]"), "_")}.pdf"
                            )
                            ReportPdfGenerator.openPdfPreview(context, pdfFile)
                            Toast.makeText(context, "PDF Saved: $savedPath", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(48.dp).testTag("dist_share_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Ledger PDF",
                            tint = TeaGold
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Pinned at the very top: Travel Khata + Logo + Company + View / Download PDF / WhatsApp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                DistBrandCompanyLedgerHeaderCard(
                    companyProfile = companyProfile,
                    selectedDistributor = selectedPartyFilter,
                    onEditDistributor = { party -> editingParty = party },
                    onDeleteDistributor = { party -> pendingDeleteParty = party },
                    onViewLedger = { showLedgerViewDialog = true },
                    onDownloadPdf = {
                        val pdfFile = ReportPdfGenerator.generateDistributorLedgerPdf(
                            context = context,
                            companyProfile = companyProfile,
                            distributor = selectedPartyFilter,
                            transactions = filteredTransactions,
                            periodLabel = periodFilter.label,
                            openingBalanceOverride = openingBalanceTotal
                        )
                        val savedPath = ReportPdfGenerator.savePdfToDownloads(
                            context = context,
                            sourceFile = pdfFile,
                            displayFileName = "Distributor_Ledger_${(selectedPartyFilter?.name ?: "All").replace(Regex("[^a-zA-Z0-9_-]"), "_")}.pdf"
                        )
                        ReportPdfGenerator.openPdfPreview(context, pdfFile)
                        Toast.makeText(context, "PDF Saved: $savedPath", Toast.LENGTH_LONG).show()
                    },
                    onWhatsAppShare = {
                        WhatsAppShareHelper.shareDistributorLedgerToWhatsApp(
                            context = context,
                            companyProfile = companyProfile,
                            distributor = selectedPartyFilter,
                            transactions = filteredTransactions,
                            periodLabel = periodFilter.label,
                            openingBalanceOverride = openingBalanceTotal
                        )
                    }
                )
            }

            // Scrollable Controls & Main Content Lists
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp)
            ) {
                item(key = "dist_search_bar") {
                    DistSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClear = { searchQuery = "" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }

                if (showAnalyticsChart) {
                    item(key = "dist_analytics_chart") {
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                            SalesAnalyticsChartCard(
                                transactions = filteredTransactions,
                                defaultMode = AnalyticsPeriodMode.DAILY,
                                onClose = { showAnalyticsChart = false }
                            )
                        }
                    }
                }

                item(key = "dist_section_tabs") {
                    DistSectionTabsRow(
                        selectedTab = selectedTab,
                        onTabSelect = { selectedTab = it },
                        saleCount = saleList.size,
                        recoveryCount = recoveryList.size,
                        claimCount = claimsList.size,
                        giftCount = giftSchemeList.size,
                        specialCount = specialSchemeList.size
                    )
                }

                item(key = "dist_period_filter") {
                    DistPeriodFilterRow(
                        currentFilter = periodFilter,
                        onFilterSelected = { periodFilter = it }
                    )
                }

                item(key = "dist_distributor_selector") {
                    DistDistributorSelectorRow(
                        parties = parties,
                        selectedParty = selectedPartyFilter,
                        onSelectParty = { selectedPartyFilter = it }
                    )
                }

                when (selectedTab) {
                    DistLedgerTab.LEDGER -> {
                        item(key = "ledger_summary") {
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                DistLedgerSummaryBanner(
                                    openingBalance = openingBalanceTotal,
                                    totalNetSale = totalNetSale,
                                    totalRecovery = totalRecovery,
                                    totalClaims = totalClaims,
                                    totalMarketDue = totalMarketDue
                                )
                            }
                        }

                        val ledgerRows = buildLedgerRows(filteredTransactions, openingBalanceTotal)
                        if (ledgerRows.isEmpty()) {
                            item(key = "empty_ledger") {
                                DistEmptyState(message = "No distributor transactions found for this period.")
                            }
                        } else {
                            items(ledgerRows, key = { it.tx.id.ifBlank { it.tx.invoiceNo + it.tx.date } }) { row ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistLedgerEntryCard(
                                        row = row,
                                        onClick = {
                                            when (row.tx.type) {
                                                "SALE" -> viewingSaleTx = row.tx
                                                "GIFT_SCHEME" -> viewingGiftTx = row.tx
                                                "SPECIAL_SCHEME" -> viewingSpecialSchemeTx = row.tx
                                                else -> viewingSimpleTx = row.tx
                                            }
                                        },
                                        onDelete = { pendingDeleteTx = row.tx }
                                    )
                                }
                            }
                        }
                    }

                    DistLedgerTab.DAILY -> {
                        val dailySummaries = buildPeriodSummaries(filteredTransactions, "DAILY")
                        if (dailySummaries.isEmpty()) {
                            item(key = "empty_daily") {
                                DistEmptyState(message = "No sales or recoveries recorded today.")
                            }
                        } else {
                            items(dailySummaries, key = { it.title }) { summary ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistPeriodSummaryCard(summary = summary)
                                }
                            }
                        }
                    }

                    DistLedgerTab.WEEKLY -> {
                        val weeklySummaries = buildPeriodSummaries(filteredTransactions, "WEEKLY")
                        if (weeklySummaries.isEmpty()) {
                            item(key = "empty_weekly") {
                                DistEmptyState(message = "No weekly records found.")
                            }
                        } else {
                            items(weeklySummaries, key = { it.title }) { summary ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistPeriodSummaryCard(summary = summary)
                                }
                            }
                        }
                    }

                    DistLedgerTab.MONTHLY -> {
                        val monthlySummaries = buildPeriodSummaries(filteredTransactions, "MONTHLY")
                        if (monthlySummaries.isEmpty()) {
                            item(key = "empty_monthly") {
                                DistEmptyState(message = "No monthly records found.")
                            }
                        } else {
                            items(monthlySummaries, key = { it.title }) { summary ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistPeriodSummaryCard(summary = summary)
                                }
                            }
                        }
                    }

                    DistLedgerTab.SALE -> {
                        item(key = "sale_totals") {
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                DistTotalsBanner(
                                    title = "Total Sales",
                                    primaryValue = formatRs(totalNetSale),
                                    subtitle = "${saleList.size} Invoices • $totalCtns CTN • ${formatNumberClean(totalKgs)} KGS",
                                    color = SaleAccentColor
                                )
                            }
                        }
                        if (saleList.isEmpty()) {
                            item(key = "empty_sales") {
                                DistEmptyState(message = "No sales entries recorded. Click '+ Add Sale' to create an invoice.")
                            }
                        } else {
                            items(saleList, key = { it.id.ifBlank { it.invoiceNo + it.date } }) { tx ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistSaleCard(
                                        tx = tx,
                                        onClick = { viewingSaleTx = tx },
                                        onDelete = { pendingDeleteTx = tx }
                                    )
                                }
                            }
                        }
                    }

                    DistLedgerTab.RECOVERY -> {
                        item(key = "recovery_totals") {
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                DistTotalsBanner(
                                    title = "Total Recovery",
                                    primaryValue = formatRs(totalRecovery),
                                    subtitle = "${recoveryList.size} Payment Vouchers recorded",
                                    color = RecoveryAccentColor
                                )
                            }
                        }
                        if (recoveryList.isEmpty()) {
                            item(key = "empty_recovery") {
                                DistEmptyState(message = "No recovery entries. Click '+ Recovery' to record received payments.")
                            }
                        } else {
                            items(recoveryList, key = { it.id.ifBlank { it.invoiceNo + it.date } }) { tx ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistRecoveryCard(
                                        tx = tx,
                                        onClick = { viewingSimpleTx = tx },
                                        onDelete = { pendingDeleteTx = tx }
                                    )
                                }
                            }
                        }
                    }

                    DistLedgerTab.CLAIMS -> {
                        item(key = "claims_totals") {
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                DistTotalsBanner(
                                    title = "Total Claims & Returns",
                                    primaryValue = formatRs(totalClaims),
                                    subtitle = "${claimsList.size} Claims Recorded",
                                    color = ClaimAccentColor
                                )
                            }
                        }
                        if (claimsList.isEmpty()) {
                            item(key = "empty_claims") {
                                DistEmptyState(message = "No claims recorded. Click '+ Add Claim' for damaged/expired tea.")
                            }
                        } else {
                            items(claimsList, key = { it.id.ifBlank { it.invoiceNo + it.date } }) { tx ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistClaimCard(
                                        tx = tx,
                                        onClick = { viewingSimpleTx = tx },
                                        onDelete = { pendingDeleteTx = tx }
                                    )
                                }
                            }
                        }
                    }

                    DistLedgerTab.GIFT_SCHEME -> {
                        item(key = "gift_scheme_totals") {
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                DistTotalsBanner(
                                    title = "Gift Schemes",
                                    primaryValue = "${giftSchemeList.size} Schemes",
                                    subtitle = "Promotional Gifts & Town Allocation",
                                    color = GiftAccentColor
                                )
                            }
                        }
                        if (giftSchemeList.isEmpty()) {
                            item(key = "empty_gift_scheme") {
                                DistEmptyState(message = "No gift scheme entries found. Click '+ Gift' to register gifts.")
                            }
                        } else {
                            items(giftSchemeList, key = { it.id.ifBlank { it.invoiceNo + it.date } }) { tx ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistGiftSchemeCard(
                                        tx = tx,
                                        onClick = { viewingGiftTx = tx },
                                        onDelete = { pendingDeleteTx = tx }
                                    )
                                }
                            }
                        }
                    }

                    DistLedgerTab.SPECIAL_SCHEME -> {
                        item(key = "special_scheme_totals") {
                            val totalSpecialAmt = specialSchemeList.sumOf { it.totalAmount }
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                DistTotalsBanner(
                                    title = "Special Schemes / T.O",
                                    primaryValue = if (totalSpecialAmt > 0.0) formatRs(totalSpecialAmt) else "${specialSchemeList.size} Schemes",
                                    subtitle = "${specialSchemeList.size} Turnover / Bonus Records",
                                    color = SpecialSchemeAccentColor
                                )
                            }
                        }
                        if (specialSchemeList.isEmpty()) {
                            item(key = "empty_special_scheme") {
                                DistEmptyState(message = "No special scheme / T.O entries found. Click 'Special / T.O' to add.")
                            }
                        } else {
                            items(specialSchemeList, key = { it.id.ifBlank { it.invoiceNo + it.date } }) { tx ->
                                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                    DistSpecialSchemeCard(
                                        tx = tx,
                                        onClick = { viewingSpecialSchemeTx = tx },
                                        onDelete = { pendingDeleteTx = tx }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Dialog Invocations ---

    // 1. Add / Edit Distributor Sale Dialog
    if (showAddSaleDialog || editingSaleTx != null) {
        val editing = editingSaleTx
        AddDistributorSaleDialog(
            parties = parties,
            nextInvoiceNumber = editing?.invoiceNo ?: nextInvoiceNumber,
            editingTx = editing,
            onRequestAddDistributor = { showAddContactDialog = true },
            onViewSale = null,
            onDeleteSale = if (editing != null) { { tx -> pendingDeleteTx = tx } } else null,
            onDismiss = {
                showAddSaleDialog = false
                editingSaleTx = null
            },
            onSaveSale = { txToSave, callback ->
                if (editing != null) {
                    onUpdateTransaction(editing, txToSave) { success ->
                        callback(success)
                        if (success) {
                            editingSaleTx = null
                            showAddSaleDialog = false
                        }
                    }
                } else {
                    onAddTransaction(txToSave) { success ->
                        callback(success)
                        if (success) {
                            showAddSaleDialog = false
                        }
                    }
                }
            }
        )
    }

    // 2. View Sale Dialog
    viewingSaleTx?.let { tx ->
        val party = parties.find { it.id == tx.partyId || it.name.equals(tx.partyName, ignoreCase = true) }
        DistributorSaleViewDialog(
            tx = tx,
            party = party,
            onEdit = {
                viewingSaleTx = null
                editingSaleTx = tx
            },
            onDelete = {
                viewingSaleTx = null
                pendingDeleteTx = tx
            },
            onDismiss = { viewingSaleTx = null }
        )
    }

    // 3. Add / Edit Contact / Distributor Dialog
    if (showAddContactDialog || editingParty != null) {
        AddDistributorContactDialog(
            editingParty = editingParty,
            onDismiss = {
                showAddContactDialog = false
                editingParty = null
            },
            onSaveDistributor = { party, callback ->
                onSaveParty(party) { success ->
                    callback(success)
                    if (success) {
                        if (!showAddSaleDialog) {
                            selectedPartyFilter = party
                        }
                        showAddContactDialog = false
                        editingParty = null
                    }
                }
            }
        )
    }

    // 4. Add Recovery Dialog
    if (showRecoveryDialog) {
        RecoveryDialog(
            parties = parties,
            nextVoucherNumber = nextRecoveryNumber,
            currencyFormat = createRsNumberFormat(),
            onDismiss = { showRecoveryDialog = false },
            onSaveRecovery = { txToSave, callback ->
                onAddRecovery(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showRecoveryDialog = false
                        Toast.makeText(context, "Recovery Recorded", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // 5. Add Claim Dialog
    if (showAddClaimDialog) {
        AddClaimDialog(
            parties = parties,
            nextClaimNumber = nextClaimNumber,
            onDismiss = { showAddClaimDialog = false },
            onSaveClaim = { txToSave, callback ->
                onAddTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showAddClaimDialog = false
                    }
                }
            }
        )
    }

    // 6. Add Gift Scheme Dialog
    if (showGiftSchemeDialog) {
        AddGiftSchemeDialog(
            parties = parties,
            nextSchemeNumber = nextGiftSchemeNumber,
            onDismiss = { showGiftSchemeDialog = false },
            onSaveGiftScheme = { txToSave, callback ->
                onAddTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showGiftSchemeDialog = false
                    }
                }
            }
        )
    }

    // 7. View Gift Scheme Dialog
    viewingGiftTx?.let { tx ->
        val party = parties.find { it.id == tx.partyId || it.name.equals(tx.partyName, ignoreCase = true) }
        DistributorGiftSchemeViewDialog(
            tx = tx,
            party = party,
            onDelete = {
                viewingGiftTx = null
                pendingDeleteTx = tx
            },
            onDismiss = { viewingGiftTx = null }
        )
    }

    // 8. Add Special Scheme Dialog
    if (showSpecialSchemeDialog) {
        AddSpecialSchemeDialog(
            parties = parties,
            nextSchemeNumber = nextSpecialSchemeNumber,
            onDismiss = { showSpecialSchemeDialog = false },
            onSaveSpecialScheme = { txToSave, callback ->
                onAddTransaction(txToSave) { success ->
                    callback(success)
                    if (success) {
                        showSpecialSchemeDialog = false
                    }
                }
            }
        )
    }

    // 9. View Special Scheme Dialog
    viewingSpecialSchemeTx?.let { tx ->
        val party = parties.find { it.id == tx.partyId || it.name.equals(tx.partyName, ignoreCase = true) }
        DistributorSpecialSchemeViewDialog(
            tx = tx,
            party = party,
            onDelete = {
                viewingSpecialSchemeTx = null
                pendingDeleteTx = tx
            },
            onDismiss = { viewingSpecialSchemeTx = null }
        )
    }

    // 10. Delete Transaction Confirmation Dialog
    pendingDeleteTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTx = null },
            title = { Text("Delete Entry?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Are you sure you want to delete ${tx.type} #${tx.invoiceNo} (${tx.partyName.ifBlank { "Distributor" }})?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTransaction(tx)
                        pendingDeleteTx = null
                        Toast.makeText(context, "Entry deleted", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed),
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingDeleteTx = null },
                    modifier = Modifier.testTag("cancel_delete_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // 12. Simple Entry Details Dialog (Recovery / Claim / Return) with PDF + WhatsApp
    viewingSimpleTx?.let { tx ->
        val amt = if (tx.type == "PAYMENT_IN" || tx.type == "RECOVERY") {
            if (tx.paidAmount > 0) tx.paidAmount else tx.totalAmount
        } else {
            tx.totalAmount
        }
        val entryParty = parties.firstOrNull {
            (it.id.isNotBlank() && it.id == tx.partyId) || it.name.equals(tx.partyName, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { viewingSimpleTx = null },
            title = {
                Text(
                    text = "${tx.type.replace("_", " ")} #${tx.invoiceNo}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Distributor: ${tx.partyName.ifBlank { "Distributor" }}", fontWeight = FontWeight.SemiBold)
                    Text("Date: ${formatInvoiceDate(tx.date)}", fontSize = 12.sp)
                    Text("Amount: ${formatRs(amt)}", fontWeight = FontWeight.Bold, color = TeaGreenDark, fontSize = 16.sp)
                    if (tx.notes.isNotBlank()) {
                        Text("Notes: ${tx.notes}", fontSize = 12.5.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val file = ReportPdfGenerator.generateDistributorLedgerPdf(
                                    context = context,
                                    companyProfile = companyProfile,
                                    distributor = entryParty,
                                    transactions = listOf(tx),
                                    periodLabel = formatInvoiceDate(tx.date),
                                    openingBalanceOverride = 0.0
                                )
                                val saved = ReportPdfGenerator.savePdfToDownloads(
                                    context,
                                    file,
                                    "Distributor_${tx.type}_${tx.invoiceNo}.pdf"
                                )
                                ReportPdfGenerator.openPdfPreview(context, file)
                                Toast.makeText(context, "PDF Saved: $saved", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                WhatsAppShareHelper.shareDistributorLedgerToWhatsApp(
                                    context = context,
                                    companyProfile = companyProfile,
                                    distributor = entryParty,
                                    transactions = listOf(tx),
                                    periodLabel = formatInvoiceDate(tx.date),
                                    openingBalanceOverride = 0.0
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                            modifier = Modifier.weight(1.1f).height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingSimpleTx = null }) {
                    Text("Close")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewingSimpleTx = null
                        pendingDeleteTx = tx
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = TeaRed)
                ) {
                    Text("Delete")
                }
            }
        )
    }

    // 13. Full In-App Statement View Dialog with PDF Download & WhatsApp
    if (showLedgerViewDialog) {
        DistributorLedgerViewDialog(
            companyProfile = companyProfile,
            distributor = selectedPartyFilter,
            transactions = filteredTransactions,
            openingBalance = openingBalanceTotal,
            periodLabel = periodFilter.label,
            onDismiss = { showLedgerViewDialog = false }
        )
    }

    // 13. Delete Distributor Confirmation Dialog
    pendingDeleteParty?.let { party ->
        AlertDialog(
            onDismissRequest = { pendingDeleteParty = null },
            title = { Text("Delete Distributor?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove ${party.name} from your distributor list? Existing bills/recoveries remain in history.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteParty(party.id)
                        if (selectedPartyFilter?.id == party.id) {
                            selectedPartyFilter = null
                        }
                        pendingDeleteParty = null
                        Toast.makeText(context, "Distributor deleted", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDeleteParty = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// --- Quick Actions Bar ---

@Composable
private fun DistQuickActionsSection(
    onAddSale: () -> Unit,
    onAddRecovery: () -> Unit,
    onAddClaim: () -> Unit,
    onAddGiftScheme: () -> Unit,
    onAddSpecialScheme: () -> Unit,
    onAddDistributor: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Row 1: Sale, Recovery, Claim
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DistActionChip(
                label = "+ Add Sale",
                icon = Icons.Default.Receipt,
                color = TeaGreenDark,
                modifier = Modifier.weight(1f),
                onClick = onAddSale,
                tag = "quick_action_add_sale"
            )
            DistActionChip(
                label = "+ Recovery",
                icon = Icons.Default.AccountBalanceWallet,
                color = RecoveryAccentColor,
                modifier = Modifier.weight(1f),
                onClick = onAddRecovery,
                tag = "quick_action_recovery"
            )
            DistActionChip(
                label = "+ Add Claim",
                icon = Icons.Default.AssignmentLate,
                color = ClaimAccentColor,
                modifier = Modifier.weight(1f),
                onClick = onAddClaim,
                tag = "quick_action_add_claim"
            )
        }

        // Row 2: Gift, Special / T.O, Add Distributor (Prominent Active Button)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DistActionChip(
                label = "+ Gift",
                icon = Icons.Default.CardGiftcard,
                color = GiftAccentColor,
                modifier = Modifier.weight(0.95f),
                onClick = onAddGiftScheme,
                tag = "quick_action_gift_scheme"
            )
            DistActionChip(
                label = "Special / T.O",
                icon = Icons.Default.LocalOffer,
                color = SpecialSchemeAccentColor,
                modifier = Modifier.weight(1.0f),
                onClick = onAddSpecialScheme,
                tag = "quick_action_special_scheme"
            )
            DistActionChip(
                label = "+ Distributor",
                icon = Icons.Default.PersonAdd,
                color = TeaGreenPrimary,
                filled = true,
                modifier = Modifier.weight(1.1f),
                onClick = onAddDistributor,
                tag = "quick_action_add_distributor"
            )
        }
    }
}

@Composable
private fun DistActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        color = if (filled) color else color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (filled) color else color.copy(alpha = 0.35f)),
        modifier = modifier
            .height(48.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (filled) Color.White else color,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (filled) Color.White else color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// --- Search Bar ---

@Composable
private fun DistSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = "Search by invoice no, date, party...",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        },
        trailingIcon = {
            if (query.isNotBlank()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(48.dp).testTag("dist_clear_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear Search",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
            focusedBorderColor = TeaGreenDark
        ),
        modifier = modifier.heightIn(min = 50.dp).testTag("dist_search_field")
    )
}

// --- Section Tabs Row ---

@Composable
private fun DistSectionTabsRow(
    selectedTab: DistLedgerTab,
    onTabSelect: (DistLedgerTab) -> Unit,
    saleCount: Int,
    recoveryCount: Int,
    claimCount: Int,
    giftCount: Int,
    specialCount: Int
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(DistLedgerTab.values()) { tab ->
            val isSelected = selectedTab == tab
            val tabColor = when (tab) {
                DistLedgerTab.SALE -> SaleAccentColor
                DistLedgerTab.RECOVERY -> RecoveryAccentColor
                DistLedgerTab.CLAIMS -> ClaimAccentColor
                DistLedgerTab.GIFT_SCHEME -> GiftAccentColor
                DistLedgerTab.SPECIAL_SCHEME -> SpecialSchemeAccentColor
                else -> TeaGreenDark
            }
            val badgeCount = when (tab) {
                DistLedgerTab.SALE -> saleCount
                DistLedgerTab.RECOVERY -> recoveryCount
                DistLedgerTab.CLAIMS -> claimCount
                DistLedgerTab.GIFT_SCHEME -> giftCount
                DistLedgerTab.SPECIAL_SCHEME -> specialCount
                else -> 0
            }

            Surface(
                onClick = { onTabSelect(tab) },
                color = if (isSelected) tabColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (isSelected) tabColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dist_tab_${tab.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 12.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    if (badgeCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) Color.White.copy(alpha = 0.25f) else tabColor.copy(alpha = 0.15f),
                            modifier = Modifier.padding(start = 2.dp)
                        ) {
                            Text(
                                text = badgeCount.toString(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else tabColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- Period Filter Row ---

@Composable
private fun DistPeriodFilterRow(
    currentFilter: DistPeriodFilter,
    onFilterSelected: (DistPeriodFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DistPeriodFilter.values().forEach { filter ->
            val isSelected = currentFilter == filter
            Surface(
                onClick = { onFilterSelected(filter) },
                color = if (isSelected) TeaGreenPrimary.copy(alpha = 0.18f) else Color.Transparent,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(
                    0.8.dp,
                    if (isSelected) TeaGreenPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("period_filter_${filter.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = filter.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) TeaGreenDark else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                }
            }
        }
    }
}

// --- Distributor Selector Chips ---

@Composable
private fun DistDistributorSelectorRow(
    parties: List<Party>,
    selectedParty: Party?,
    onSelectParty: (Party?) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "all_distributors") {
            val isAll = selectedParty == null
            FilterChip(
                selected = isAll,
                onClick = { onSelectParty(null) },
                label = {
                    Text(
                        text = "All Distributors (${parties.size})",
                        fontSize = 11.5.sp,
                        fontWeight = if (isAll) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dist_selector_all")
            )
        }
        items(parties, key = { it.id.ifBlank { it.name } }) { party ->
            val isSelected = selectedParty?.id == party.id && selectedParty.name == party.name
            FilterChip(
                selected = isSelected,
                onClick = { onSelectParty(if (isSelected) null else party) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Store,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = party.name,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dist_selector_${party.id.ifBlank { party.name }}")
            )
        }
    }
}

// --- Travel Khata + Logo + Company Header above every Distributor's Ledger ---

@Composable
private fun DistBrandCompanyLedgerHeaderCard(
    companyProfile: DistributorCompanyProfile,
    selectedDistributor: Party?,
    onEditDistributor: (Party) -> Unit = {},
    onDeleteDistributor: (Party) -> Unit = {},
    onViewLedger: () -> Unit = {},
    onDownloadPdf: () -> Unit = {},
    onWhatsAppShare: () -> Unit = {}
) {
    val companyLogoBitmap = remember(companyProfile.logoPath) {
        DistributorCompanyManager.loadLogoBitmap(companyProfile.logoPath)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dist_brand_company_header_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Brand Row: Travel Khata + Logo above Company Name + Company Logo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_bill_logo),
                    contentDescription = "Travel Khata Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.5.dp, TeaGold, RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Travel Khata",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TeaGold,
                        letterSpacing = 0.4.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (companyLogoBitmap != null) {
                            Image(
                                bitmap = companyLogoBitmap.asImageBitmap(),
                                contentDescription = "Company Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .border(1.dp, TeaGold.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                            )
                        }
                        Text(
                            text = companyProfile.companyName.ifBlank { "Distributor Ledger" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val location = listOf(companyProfile.address, companyProfile.city)
                        .filter { it.isNotBlank() }
                        .joinToString(", ")
                    if (location.isNotBlank()) {
                        Text(
                            text = location,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Distributor context strip directly below Company Name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TeaGold.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = if (selectedDistributor != null) {
                                "Distributor: ${selectedDistributor.name}"
                            } else {
                                "Distributor Ledger (All Distributors)"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedDistributor != null && selectedDistributor.phone.isNotBlank()) {
                            Text(
                                text = selectedDistributor.phone,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                if (selectedDistributor != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onEditDistributor(selectedDistributor) },
                            modifier = Modifier.size(48.dp).testTag("dist_edit_selected_distributor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Selected Distributor",
                                tint = TeaGreenPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteDistributor(selectedDistributor) },
                            modifier = Modifier.size(48.dp).testTag("dist_delete_selected_distributor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete Selected Distributor",
                                tint = TeaRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Direct View / Download PDF / WhatsApp Send Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onViewLedger,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dist_ledger_view_button")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("View", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = onDownloadPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = TeaGreenDark),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("dist_ledger_download_pdf_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = onWhatsAppShare,
                    colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("dist_ledger_whatsapp_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                }
            }
        }
    }
}

// --- Summary Banners ---

@Composable
private fun DistLedgerSummaryBanner(
    openingBalance: Double = 0.0,
    totalNetSale: Double,
    totalRecovery: Double,
    totalClaims: Double,
    totalMarketDue: Double
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (totalMarketDue < -0.01) "Advance / Credit Balance" else "Net Market Due (Balance)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    Text(
                        text = formatRs(kotlin.math.abs(totalMarketDue)),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (totalMarketDue > 0.01) TeaRed else TeaGreenDark
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TeaGold.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (openingBalance != 0.0) "Opening: ${formatRs(openingBalance)}" else "Isolated Ledger",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TeaGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DistBannerMiniStat(
                    label = "Total Sale",
                    value = formatRs(totalNetSale),
                    color = SaleAccentColor
                )
                DistBannerMiniStat(
                    label = "Recovery",
                    value = formatRs(totalRecovery),
                    color = RecoveryAccentColor
                )
                DistBannerMiniStat(
                    label = "Claims",
                    value = formatRs(totalClaims),
                    color = ClaimAccentColor
                )
            }
        }
    }
}

@Composable
private fun DistBannerMiniStat(label: String, value: String, color: Color) {
    Column {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
        Text(
            text = value,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun DistTotalsBanner(
    title: String,
    primaryValue: String,
    subtitle: String,
    color: Color
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.09f)),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Text(
                    text = primaryValue,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

// --- Cards ---

@Composable
private fun DistSaleCard(
    tx: TransactionRecord,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val totalCtn = tx.items.sumOf { it.ctns }
    val totalKg = tx.items.sumOf { if (it.kgs > 0.0) it.kgs else it.resolvedQuantity() }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        border = BorderStroke(0.8.dp, SaleAccentColor.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("dist_sale_card_${tx.invoiceNo}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = SaleAccentColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Receipt,
                        contentDescription = "Sale",
                        tint = SaleAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.partyName.ifBlank { "Distributor / Party" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "#${tx.invoiceNo} • ${formatInvoiceDate(tx.date)}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (totalCtn > 0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = SaleAccentColor.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = "$totalCtn CTN",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SaleAccentColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (totalKg > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = TeaGold.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "${formatNumberClean(totalKg)} KGS",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TeaGold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatRs(tx.totalAmount),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = SaleAccentColor
                )
                if (tx.previousBalance != 0.0) {
                    Text(
                        text = "Prev: ${formatRs(tx.previousBalance)}",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp).testTag("dist_sale_delete_${tx.invoiceNo}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Sale",
                    tint = TeaRed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DistRecoveryCard(
    tx: TransactionRecord,
    onClick: () -> Unit = {},
    onDelete: () -> Unit
) {
    val amount = if (tx.paidAmount > 0) tx.paidAmount else tx.totalAmount

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        border = BorderStroke(0.8.dp, RecoveryAccentColor.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("dist_recovery_card_${tx.invoiceNo}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = RecoveryAccentColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Recovery",
                        tint = RecoveryAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.partyName.ifBlank { "Distributor / Party" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "#${tx.invoiceNo} • ${formatInvoiceDate(tx.date)}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                if (tx.notes.isNotBlank()) {
                    Text(
                        text = tx.notes,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatRs(amount),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = RecoveryAccentColor
                )
                Text(
                    text = "Recovery",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = RecoveryAccentColor
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp).testTag("dist_recovery_delete_${tx.invoiceNo}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Recovery",
                    tint = TeaRed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DistClaimCard(
    tx: TransactionRecord,
    onClick: () -> Unit = {},
    onDelete: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        border = BorderStroke(0.8.dp, ClaimAccentColor.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("dist_claim_card_${tx.invoiceNo}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = ClaimAccentColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.AssignmentLate,
                        contentDescription = "Claim",
                        tint = ClaimAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.partyName.ifBlank { "Distributor Claim" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "#${tx.invoiceNo} • ${formatInvoiceDate(tx.date)}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                if (tx.notes.isNotBlank()) {
                    Text(
                        text = tx.notes,
                        fontSize = 11.sp,
                        color = ClaimAccentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "-${formatRs(tx.totalAmount)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = ClaimAccentColor
                )
                Text(
                    text = "Claim/Damage",
                    fontSize = 10.5.sp,
                    color = ClaimAccentColor
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp).testTag("dist_claim_delete_${tx.invoiceNo}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Claim",
                    tint = TeaRed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DistGiftSchemeCard(
    tx: TransactionRecord,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        border = BorderStroke(0.8.dp, GiftAccentColor.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("dist_gift_card_${tx.invoiceNo}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = GiftAccentColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CardGiftcard,
                        contentDescription = "Gift Scheme",
                        tint = GiftAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.partyName.ifBlank { "Distributor / Party" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "#${tx.invoiceNo} • ${formatInvoiceDate(tx.date)}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                if (tx.notes.isNotBlank()) {
                    Text(
                        text = tx.notes,
                        fontSize = 11.5.sp,
                        color = GiftAccentColor,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (tx.totalAmount > 0.0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatRs(tx.totalAmount),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = GiftAccentColor
                    )
                }
            }
            IconButton(
                onClick = onClick,
                modifier = Modifier.size(48.dp).testTag("dist_gift_view_${tx.invoiceNo}")
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = "View & Download PDF",
                    tint = GiftAccentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp).testTag("dist_gift_delete_${tx.invoiceNo}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Gift Scheme",
                    tint = TeaRed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DistSpecialSchemeCard(
    tx: TransactionRecord,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        border = BorderStroke(0.8.dp, SpecialSchemeAccentColor.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("dist_special_card_${tx.invoiceNo}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = SpecialSchemeAccentColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.LocalOffer,
                        contentDescription = "Special Scheme",
                        tint = SpecialSchemeAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.partyName.ifBlank { "Company T.O" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "#${tx.invoiceNo} • ${formatInvoiceDate(tx.date)}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                if (tx.notes.isNotBlank()) {
                    Text(
                        text = tx.notes,
                        fontSize = 11.5.sp,
                        color = SpecialSchemeAccentColor,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (tx.totalAmount > 0.0) {
                Text(
                    text = formatRs(tx.totalAmount),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = SpecialSchemeAccentColor
                )
            }
            IconButton(
                onClick = onClick,
                modifier = Modifier.size(48.dp).testTag("dist_special_view_${tx.invoiceNo}")
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = "View & Download PDF",
                    tint = SpecialSchemeAccentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp).testTag("dist_special_delete_${tx.invoiceNo}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Special Scheme",
                    tint = TeaRed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DistLedgerEntryCard(
    row: DistLedgerRow,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val tx = row.tx
    val isSale = tx.type == "SALE"
    val isRecovery = tx.type == "PAYMENT_IN" || tx.type == "RECOVERY"
    val isClaim = tx.type == "CLAIM"
    val isGift = tx.type == "GIFT_SCHEME"
    val isSpecial = tx.type == "SPECIAL_SCHEME"

    val badgeColor = when {
        isSale -> SaleAccentColor
        isRecovery -> RecoveryAccentColor
        isClaim -> ClaimAccentColor
        isGift -> GiftAccentColor
        isSpecial -> SpecialSchemeAccentColor
        else -> TeaGreenDark
    }

    val badgeLabel = when {
        isSale -> "SALE"
        isRecovery -> "RECOVERY"
        isClaim -> "CLAIM"
        isGift -> "GIFT"
        isSpecial -> "T.O / SCHEME"
        else -> tx.type
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        border = BorderStroke(0.6.dp, badgeColor.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("dist_ledger_entry_${tx.invoiceNo}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = badgeColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = badgeLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "#${tx.invoiceNo}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
                Text(
                    text = formatInvoiceDate(tx.date),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tx.partyName.ifBlank { "Distributor / Party" },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp).testTag("dist_entry_delete_${tx.invoiceNo}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete Entry",
                        tint = TeaRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (row.debit > 0) "Debit (Sale)" else "Credit (In)",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Text(
                        text = if (row.debit > 0) formatRs(row.debit) else formatRs(row.credit),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (row.debit > 0) SaleAccentColor else RecoveryAccentColor
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Balance",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Text(
                        text = formatRs(row.runningBalance),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (row.runningBalance > 0) TeaRed else TeaGreenDark
                    )
                }
            }
        }
    }
}

@Composable
private fun DistPeriodSummaryCard(summary: DistPeriodSummary) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        border = BorderStroke(0.8.dp, TeaGold.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("dist_period_summary_${summary.title}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = summary.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${summary.billCount} Invoices • ${summary.totalCtns} CTN • ${formatNumberClean(summary.totalKgs)} KGS",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TeaGreenDark.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = formatRs(summary.totalSales),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TeaGreenDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DistBannerMiniStat(
                    label = "Recovery",
                    value = formatRs(summary.totalRecovery),
                    color = RecoveryAccentColor
                )
                DistBannerMiniStat(
                    label = "Claims",
                    value = formatRs(summary.totalClaims),
                    color = ClaimAccentColor
                )
                DistBannerMiniStat(
                    label = "Net Due",
                    value = formatRs(summary.netBalance),
                    color = if (summary.netBalance > 0) TeaRed else TeaGreenDark
                )
            }
        }
    }
}

@Composable
private fun DistEmptyState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Receipt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = message,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

// --- Helper Functions ---

private fun matchesDistSearch(tx: TransactionRecord, query: String): Boolean {
    if (query.isBlank()) return true
    val clean = query.trim().lowercase(Locale.ROOT)
    val dateStr = formatInvoiceDate(tx.date).lowercase(Locale.ROOT)
    return tx.invoiceNo.lowercase(Locale.ROOT).contains(clean) ||
            tx.partyName.lowercase(Locale.ROOT).contains(clean) ||
            tx.notes.lowercase(Locale.ROOT).contains(clean) ||
            dateStr.contains(clean)
}

private fun matchesPeriod(dateMillis: Long, filter: DistPeriodFilter): Boolean {
    if (filter == DistPeriodFilter.ALL) return true
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = dateMillis }

    return when (filter) {
        DistPeriodFilter.TODAY -> {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                    now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        }
        DistPeriodFilter.THIS_WEEK -> {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                    now.get(Calendar.WEEK_OF_YEAR) == target.get(Calendar.WEEK_OF_YEAR)
        }
        DistPeriodFilter.THIS_MONTH -> {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                    now.get(Calendar.MONTH) == target.get(Calendar.MONTH)
        }
        DistPeriodFilter.ALL -> true
    }
}

private fun buildLedgerRows(
    transactions: List<TransactionRecord>,
    openingBalance: Double = 0.0
): List<DistLedgerRow> {
    val sortedAsc = transactions.sortedBy { it.date }
    var running = openingBalance
    val rows = mutableListOf<DistLedgerRow>()

    for (tx in sortedAsc) {
        val debit = when (tx.type) {
            "SALE" -> tx.totalAmount
            "PAYMENT_OUT" -> tx.paidAmount
            else -> 0.0
        }
        val credit = when (tx.type) {
            "SALE" -> tx.paidAmount
            "SALE_RETURN" -> (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
            "PAYMENT_IN", "RECOVERY" -> if (tx.paidAmount > 0) tx.paidAmount else tx.totalAmount
            "CLAIM" -> tx.totalAmount
            else -> 0.0
        }
        running += (debit - credit)
        rows.add(DistLedgerRow(tx, debit, credit, running))
    }
    return rows.reversed()
}

private fun buildPeriodSummaries(transactions: List<TransactionRecord>, groupBy: String): List<DistPeriodSummary> {
    val pattern = when (groupBy) {
        "DAILY" -> "dd MMM yyyy"
        "WEEKLY" -> "'Week' w - yyyy"
        "MONTHLY" -> "MMMM yyyy"
        else -> "dd MMM yyyy"
    }
    val sdf = SimpleDateFormat(pattern, Locale.US)

    val grouped = transactions.groupBy { sdf.format(Date(it.date)) }
    return grouped.map { (label, txList) ->
        val sales = txList.filter { it.type == "SALE" }
        val recoveries = txList.filter { it.type == "PAYMENT_IN" || it.type == "RECOVERY" }
        val claims = txList.filter { it.type == "CLAIM" }

        val totalSales = sales.sumOf { it.totalAmount }
        val totalRecovery = recoveries.sumOf { if (it.paidAmount > 0) it.paidAmount else it.totalAmount }
        val totalClaims = claims.sumOf { it.totalAmount }
        val netBalance = (totalSales - totalRecovery - totalClaims).coerceAtLeast(0.0)

        val totalCtns = sales.sumOf { it.items.sumOf { item -> item.ctns } }
        val totalKgs = sales.sumOf { it.items.sumOf { item -> if (item.kgs > 0.0) item.kgs else item.resolvedQuantity() } }

        DistPeriodSummary(
            title = label,
            subtitle = "${sales.size} Bills",
            billCount = sales.size,
            totalCtns = totalCtns,
            totalKgs = totalKgs,
            totalSales = totalSales,
            totalRecovery = totalRecovery,
            totalClaims = totalClaims,
            netBalance = netBalance
        )
    }
}
