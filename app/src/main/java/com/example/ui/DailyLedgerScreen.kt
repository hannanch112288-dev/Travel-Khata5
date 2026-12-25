package com.example.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.util.DailyLedgerPdfGenerator
import com.example.util.ReportPdfGenerator
import com.example.util.formatRs
import java.util.Calendar

private enum class DailyLedgerFilter(val label: String) {
    ALL("All"),
    CASH_IN("Cash In"),
    CASH_OUT("Cash Out"),
    CREDIT("Credit")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyLedgerScreen(
    parties: List<Party>,
    transactions: List<TransactionRecord>,
    ledgerSyncState: LedgerSyncState = LedgerSyncState(),
    onSyncNow: (() -> Unit)? = null,
    onEditTransaction: ((TransactionRecord) -> Unit)? = null,
    onDeleteTransaction: ((TransactionRecord) -> Unit)? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val profile = remember(context) { DistributionProfileManager(context).getProfile() }

    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Day Cash-Flow, 1 = All Days Summary
    var selectedFilter by remember { mutableStateOf(DailyLedgerFilter.ALL) }
    var selectedTxForPreview by remember { mutableStateOf<TransactionRecord?>(null) }

    val dataset = remember(transactions, locale) {
        DailyLedgerHelper.buildDataset(transactions, locale)
    }

    val selectedDayKey = remember(selectedDateMillis) {
        DailyLedgerHelper.dayKeyOf(selectedDateMillis)
    }
    val todayKey = remember {
        DailyLedgerHelper.dayKeyOf(System.currentTimeMillis())
    }
    val yesterdayMillis = remember {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
    }
    val yesterdayKey = remember {
        DailyLedgerHelper.dayKeyOf(yesterdayMillis)
    }

    val currentDay = remember(dataset, selectedDayKey, selectedDateMillis, locale) {
        dataset.allDays.firstOrNull { it.dayKey == selectedDayKey }
            ?: DailyLedgerHelper.buildEmptyDaySummary(selectedDateMillis, locale)
    }

    val filteredEntries = remember(currentDay, selectedFilter) {
        when (selectedFilter) {
            DailyLedgerFilter.ALL -> currentDay.entries
            DailyLedgerFilter.CASH_IN -> currentDay.entries.filter { it.cashIn > 0.0 }
            DailyLedgerFilter.CASH_OUT -> currentDay.entries.filter { it.cashOut > 0.0 }
            DailyLedgerFilter.CREDIT -> currentDay.entries.filter { it.creditAmount > 0.0 }
        }
    }

    // Aggregate summary object for "All Days" tab hero card
    val allTimeSummary = remember(dataset) {
        DailyLedgerHelper.buildEmptyDaySummary(System.currentTimeMillis(), locale).copy(
            totalEntries = dataset.allDays.sumOf { it.totalEntries },
            billCount = dataset.allDays.sumOf { it.billCount },
            recoveryCount = dataset.allDays.sumOf { it.recoveryCount },
            expenseCount = dataset.allDays.sumOf { it.expenseCount },
            grossSales = dataset.overallSales,
            totalCashIn = dataset.overallCashIn,
            totalCashOut = dataset.overallCashOut,
            netCashFlow = dataset.overallNetCashFlow,
            totalCreditDue = dataset.overallCreditDue,
            collectionPercent = if (dataset.overallSales > 0.0) {
                ((dataset.overallCashIn / dataset.overallSales) * 100.0).toInt().coerceIn(0, 999)
            } else if (dataset.overallCashIn > 0.0) 100 else 0,
            totalCtns = dataset.overallCtns,
            totalPkts = dataset.overallPkts,
            totalBdls = dataset.overallBdls,
            totalKgs = dataset.overallKgs,
            returnCtns = dataset.allDays.sumOf { it.returnCtns },
            returnPkts = dataset.allDays.sumOf { it.returnPkts },
            returnKgs = dataset.allDays.sumOf { it.returnKgs }
        )
    }

    fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                }
                selectedDateMillis = chosen.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun shiftDay(delta: Int) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis
            add(Calendar.DAY_OF_YEAR, delta)
        }
        selectedDateMillis = cal.timeInMillis
    }

    fun shareText() {
        val text = DailyLedgerHelper.formatShareText(
            orgName = profile.name,
            day = currentDay,
            formatCurrency = ::formatRs
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Daily Ledger - ${currentDay.dateLabel}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share Daily Ledger"))
    }

    fun exportPdf(mode: String) {
        val file = DailyLedgerPdfGenerator.generateDailyLedgerPdf(context, profile, currentDay)
        when (mode) {
            "preview" -> ReportPdfGenerator.openPdfPreview(context, file)
            "print" -> ReportPdfGenerator.printPdfFile(context, file, file.nameWithoutExtension)
            "download" -> {
                val saved = ReportPdfGenerator.savePdfToDownloads(context, file, file.name)
                Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
            }
            "share" -> ReportPdfGenerator.sharePdfFile(context, file, "Daily Ledger - ${currentDay.dateLabel}")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Daily Ledger",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (ledgerSyncState.status) {
                                LedgerSyncStatus.LIVE -> "Live • ${ledgerSyncState.scopeLabel}"
                                LedgerSyncStatus.SYNCING -> "Syncing ledger..."
                                LedgerSyncStatus.ERROR -> "Offline • Saved locally"
                                LedgerSyncStatus.OFFLINE -> "Cash Flow • CTN, PKT & KGS"
                            },
                            fontSize = 11.sp,
                            color = when (ledgerSyncState.status) {
                                LedgerSyncStatus.LIVE -> MaterialTheme.colorScheme.primary
                                LedgerSyncStatus.SYNCING -> Color(0xFFD97706)
                                LedgerSyncStatus.ERROR -> MaterialTheme.colorScheme.error
                                LedgerSyncStatus.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("daily_ledger_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (onSyncNow != null) {
                        IconButton(
                            onClick = onSyncNow,
                            enabled = ledgerSyncState.status != LedgerSyncStatus.SYNCING,
                            modifier = Modifier.testTag("daily_ledger_sync_button")
                        ) {
                            Icon(
                                imageVector = when (ledgerSyncState.status) {
                                    LedgerSyncStatus.LIVE -> Icons.Default.CloudDone
                                    LedgerSyncStatus.SYNCING -> Icons.Default.Sync
                                    else -> Icons.Default.CloudUpload
                                },
                                contentDescription = "Sync Ledger",
                                tint = when (ledgerSyncState.status) {
                                    LedgerSyncStatus.LIVE -> MaterialTheme.colorScheme.primary
                                    LedgerSyncStatus.SYNCING -> Color(0xFFD97706)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    IconButton(
                        onClick = ::openDatePicker,
                        modifier = Modifier.testTag("daily_ledger_calendar_button")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = "Pick Date", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = ::shareText,
                        modifier = Modifier.testTag("daily_ledger_share_text_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share Summary", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = { exportPdf("download") },
                        modifier = Modifier.testTag("daily_ledger_download_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Save PDF", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
        ) {
            // Date Switcher Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { shiftDay(-1) },
                        modifier = Modifier.testTag("daily_ledger_prev_day_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Previous Day",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(onClick = ::openDatePicker)
                            .testTag("daily_ledger_date_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = currentDay.dateLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    IconButton(
                        onClick = { shiftDay(1) },
                        modifier = Modifier.testTag("daily_ledger_next_day_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Next Day",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Quick Date Chips + View Tabs
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedDayKey == todayKey,
                        onClick = { selectedDateMillis = System.currentTimeMillis() },
                        label = { Text("Today", fontSize = 12.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("daily_ledger_today_chip")
                    )
                    FilterChip(
                        selected = selectedDayKey == yesterdayKey,
                        onClick = { selectedDateMillis = yesterdayMillis },
                        label = { Text("Yesterday", fontSize = 12.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("daily_ledger_yesterday_chip")
                    )
                    if (dataset.allDays.isNotEmpty() && selectedDayKey != dataset.allDays.first().dayKey) {
                        AssistChip(
                            onClick = { selectedDateMillis = dataset.allDays.first().dateMillis },
                            label = { Text("Latest", fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            // Hero Cash-Flow Card
            item {
                val heroDay = if (selectedTab == 0) currentDay else allTimeSummary
                DailyLedgerCashFlowCard(day = heroDay, isAllTimeMode = selectedTab == 1)
            }

            // Tea Distribution CTN / PKT / KGS Summary Statistics
            item {
                val statsDay = if (selectedTab == 0) currentDay else allTimeSummary
                DailyLedgerQuantityStatsRow(
                    totalCtns = statsDay.totalCtns,
                    totalPkts = statsDay.totalPkts,
                    totalKgs = statsDay.totalKgs,
                    totalBdls = statsDay.totalBdls,
                    returnCtns = statsDay.returnCtns,
                    returnPkts = statsDay.returnPkts,
                    returnKgs = statsDay.returnKgs
                )
            }

            // PDF Actions Row (for selected day)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { exportPdf("preview") },
                        colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("daily_ledger_view_pdf_button")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View PDF", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { exportPdf("share") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("daily_ledger_share_pdf_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share PDF", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedIconButton(
                        onClick = { exportPdf("print") },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("daily_ledger_print_pdf_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Print Ledger", modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Tabs: Selected Day vs All Days Summary
            item {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("daily_ledger_tab_day"),
                        text = {
                            Text(
                                text = "Day Ledger (${currentDay.totalEntries})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("daily_ledger_tab_days"),
                        text = {
                            Text(
                                text = "Day-by-Day (${dataset.allDays.size})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                }
            }

            if (selectedTab == 0) {
                // Cash-flow Filter Chips
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(DailyLedgerFilter.entries) { f ->
                            val count = when (f) {
                                DailyLedgerFilter.ALL -> currentDay.entries.size
                                DailyLedgerFilter.CASH_IN -> currentDay.entries.count { it.cashIn > 0.0 }
                                DailyLedgerFilter.CASH_OUT -> currentDay.entries.count { it.cashOut > 0.0 }
                                DailyLedgerFilter.CREDIT -> currentDay.entries.count { it.creditAmount > 0.0 }
                            }
                            FilterChip(
                                selected = selectedFilter == f,
                                onClick = { selectedFilter = f },
                                label = { Text("${f.label} ($count)", fontSize = 12.sp) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_ledger_filter_${f.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredEntries.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = if (currentDay.entries.isEmpty()) {
                                        "No transactions recorded on ${currentDay.dateLabel}"
                                    } else {
                                        "No ${selectedFilter.label.lowercase()} entries for this day"
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (currentDay.entries.isEmpty() && dataset.allDays.isNotEmpty()) {
                                    TextButton(
                                        onClick = { selectedDateMillis = dataset.allDays.first().dateMillis },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            "Jump to latest (${dataset.allDays.first().shortDateLabel})",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(filteredEntries, key = { "${it.transaction.id}_${it.transaction.date}" }) { entry ->
                        DailyLedgerEntryCard(
                            entry = entry,
                            onClick = { selectedTxForPreview = entry.transaction }
                        )
                    }
                }
            } else {
                if (dataset.allDays.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No daily ledger history yet.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(dataset.allDays, key = { it.dayKey }) { day ->
                        DailyLedgerDaySummaryCard(
                            day = day,
                            isSelected = day.dayKey == selectedDayKey,
                            onClick = {
                                selectedDateMillis = day.dateMillis
                                selectedTab = 0
                            }
                        )
                    }
                }
            }
        }
    }

    if (selectedTxForPreview != null) {
        val tx = selectedTxForPreview!!
        val matchedParty = parties.firstOrNull {
            (tx.partyId.isNotBlank() && it.id == tx.partyId) ||
                it.name.equals(tx.partyName, ignoreCase = true)
        }
        WholesaleInvoiceDialog(
            tx = tx,
            party = matchedParty,
            onEdit = if (onEditTransaction != null &&
                (tx.type == "SALE" || tx.type == "PURCHASE" || tx.type == "SALE_RETURN")
            ) {
                {
                    selectedTxForPreview = null
                    onEditTransaction(tx)
                }
            } else null,
            onDelete = {
                selectedTxForPreview = null
                onDeleteTransaction?.invoke(tx)
            },
            onDismiss = { selectedTxForPreview = null }
        )
    }
}
