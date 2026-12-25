package com.example.ui

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    parties: List<Party>,
    items: List<TeaItem>,
    transactions: List<TransactionRecord>,
    initialTab: Int = 0, // 0 = Ledger, 1 = Stock, 2 = Delivery, 3 = Profit & Loss, 4 = Purchase, 5 = Summary
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val profile = remember(context) { DistributionProfileManager(context).getProfile() }
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val isStandaloneProfitLoss = initialTab == 3

    // Ledger state
    var ledgerSearchQuery by remember { mutableStateOf("") }
    val filteredLedgerParties = remember(parties, ledgerSearchQuery) {
        val q = ledgerSearchQuery.trim()
        if (q.isBlank()) parties
        else {
            val qDigits = q.filter { it.isDigit() }
            parties.filter { p ->
                p.name.contains(q, ignoreCase = true) ||
                    p.phone.contains(q, ignoreCase = true) ||
                    (qDigits.isNotEmpty() && p.phone.filter { it.isDigit() }.contains(qDigits))
            }
        }
    }
    var selectedPartyForLedger by remember { mutableStateOf<Party?>(null) } // null = All Parties
    var ledgerPartyExpanded by remember { mutableStateOf(false) }
    var ledgerDatePreset by remember { mutableStateOf("ALL") } // ALL, TODAY, WEEK, MONTH, CUSTOM
    var ledgerStartMillis by remember { mutableStateOf<Long?>(null) }
    var ledgerEndMillis by remember { mutableStateOf<Long?>(null) }
    val ledgerDateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    fun openLedgerDatePicker(isStart: Boolean) {
        val seed = (if (isStart) ledgerStartMillis else ledgerEndMillis) ?: System.currentTimeMillis()
        val c = Calendar.getInstance().apply { timeInMillis = seed }
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                }
                ledgerDatePreset = "CUSTOM"
                if (isStart) {
                    picked.set(Calendar.HOUR_OF_DAY, 0)
                    picked.set(Calendar.MINUTE, 0)
                    picked.set(Calendar.SECOND, 0)
                    picked.set(Calendar.MILLISECOND, 0)
                    ledgerStartMillis = picked.timeInMillis
                    if (ledgerEndMillis != null && picked.timeInMillis > ledgerEndMillis!!) {
                        val endCal = Calendar.getInstance().apply {
                            timeInMillis = picked.timeInMillis
                            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
                        }
                        ledgerEndMillis = endCal.timeInMillis
                    }
                } else {
                    picked.set(Calendar.HOUR_OF_DAY, 23)
                    picked.set(Calendar.MINUTE, 59)
                    picked.set(Calendar.SECOND, 59)
                    picked.set(Calendar.MILLISECOND, 999)
                    ledgerEndMillis = picked.timeInMillis
                    if (ledgerStartMillis != null && picked.timeInMillis < ledgerStartMillis!!) {
                        val startCal = Calendar.getInstance().apply {
                            timeInMillis = picked.timeInMillis
                            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                        }
                        ledgerStartMillis = startCal.timeInMillis
                    }
                }
            },
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH),
            c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun matchesLedgerPeriod(dateMillis: Long): Boolean {
        if (ledgerDatePreset == "ALL") return true
        val now = Calendar.getInstance()
        return when (ledgerDatePreset) {
            "TODAY" -> {
                val start = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                dateMillis in start..now.timeInMillis.coerceAtLeast(start + 86_399_999L)
            }
            "WEEK" -> {
                val start = Calendar.getInstance().apply {
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                dateMillis >= start
            }
            "MONTH" -> {
                val start = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                dateMillis >= start
            }
            "CUSTOM" -> {
                val afterStart = ledgerStartMillis == null || dateMillis >= ledgerStartMillis!!
                val beforeEnd = ledgerEndMillis == null || dateMillis <= ledgerEndMillis!!
                afterStart && beforeEnd
            }
            else -> true
        }
    }

    // Delivery state
    var deliveryDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val deliveryCal = remember(deliveryDateMillis) {
        Calendar.getInstance().apply { timeInMillis = deliveryDateMillis }
    }

    // Profit & Loss state
    var pnlPeriod by remember { mutableStateOf("ALL") } // ALL, TODAY, WEEK, MONTH

    // Purchase & Summary filters
    var purchasePeriod by remember { mutableStateOf("ALL") } // ALL, DAILY, WEEKLY, MONTHLY
    var summaryPeriod by remember { mutableStateOf("DAILY") } // DAILY, WEEKLY, MONTHLY
    var showSummaryChart by remember { mutableStateOf(true) }

    val tabTitles = listOf("Ledger", "Stock", "Delivery", "Profit & Loss", "Purchase", "Summary")

    fun openDeliveryDatePicker() {
        val yr = deliveryCal.get(Calendar.YEAR)
        val mo = deliveryCal.get(Calendar.MONTH)
        val da = deliveryCal.get(Calendar.DAY_OF_MONTH)
        DatePickerDialog(context, { _, y, m, d ->
            val c = Calendar.getInstance().apply {
                set(Calendar.YEAR, y)
                set(Calendar.MONTH, m)
                set(Calendar.DAY_OF_MONTH, d)
            }
            deliveryDateMillis = c.timeInMillis
        }, yr, mo, da).show()
    }

    fun buildCurrentPdf(): Pair<File, String> {
        return when (selectedTab) {
            0 -> {
                val periodLabelText = when (ledgerDatePreset) {
                    "TODAY" -> "Today"
                    "WEEK" -> "This Week"
                    "MONTH" -> "This Month"
                    "CUSTOM" -> {
                        val f = ledgerStartMillis?.let { ledgerDateFmt.format(Date(it)) } ?: "Start"
                        val t = ledgerEndMillis?.let { ledgerDateFmt.format(Date(it)) } ?: "Today"
                        "$f - $t"
                    }
                    else -> "All Time"
                }
                val txForParty = (if (selectedPartyForLedger != null) {
                    val p = selectedPartyForLedger!!
                    transactions.filter {
                        (it.partyId.isNotBlank() && it.partyId == p.id) ||
                            it.partyName.equals(p.name, ignoreCase = true)
                    }
                } else transactions).filter { matchesLedgerPeriod(it.date) }
                val file = ReportPdfGenerator.generatePartyLedgerPdf(
                    context = context,
                    profile = profile,
                    party = selectedPartyForLedger,
                    allParties = parties,
                    transactions = txForParty,
                    periodLabel = periodLabelText
                )
                val name = if (selectedPartyForLedger != null) {
                    "Shops_Ledger_${selectedPartyForLedger!!.name.replace(" ", "_")}.pdf"
                } else {
                    "All_Shops_Ledger.pdf"
                }
                file to name
            }
            1 -> {
                val file = ReportPdfGenerator.generateStockReportPdf(context, profile, items)
                file to "Stock_Report_${formatInvoiceDate(System.currentTimeMillis())}.pdf"
            }
            2 -> {
                val distData = BusinessReportsHelper.calculateDailyDistribution(transactions, deliveryDateMillis)
                val file = ReportPdfGenerator.generateDailyDistributionPdf(context, profile, distData)
                val safeDate = distData.dateLabel.replace(" ", "_")
                file to "Daily_Distribution_${safeDate}.pdf"
            }
            3 -> {
                val pnl = BusinessReportsHelper.calculateProfitAndLoss(transactions, items, pnlPeriod)
                val file = ReportPdfGenerator.generateProfitAndLossPdf(context, profile, pnl)
                val safePeriod = pnl.periodLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                file to "Profit_Loss_${safePeriod}.pdf"
            }
            4 -> {
                val filteredPurchases = filterPurchasesByPeriod(transactions, purchasePeriod)
                val file = ReportPdfGenerator.generatePurchaseReportPdf(context, profile, filteredPurchases, purchasePeriod)
                file to "Purchase_Report_${purchasePeriod}_${formatInvoiceDate(System.currentTimeMillis())}.pdf"
            }
            else -> {
                val rows = groupTransactionsByPeriod(transactions, summaryPeriod)
                val file = ReportPdfGenerator.generatePeriodSummaryPdf(context, profile, rows, summaryPeriod)
                file to "${summaryPeriod}_Summary_Report_${formatInvoiceDate(System.currentTimeMillis())}.pdf"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isStandaloneProfitLoss) "Profit & Loss Report" else "Reports & PDF",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isStandaloneProfitLoss) "Net Nafa / Nuqsan • PDF & WhatsApp" else "View, Download PDF, Print & Share",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val (file, _) = buildCurrentPdf()
                            ReportPdfGenerator.printPdfFile(context, file, file.nameWithoutExtension)
                        },
                        modifier = Modifier.testTag("reports_print_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Print Report", tint = TeaGreenPrimary)
                    }
                    IconButton(
                        onClick = {
                            val (file, name) = buildCurrentPdf()
                            val saved = ReportPdfGenerator.savePdfToDownloads(context, file, name)
                            Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier.testTag("reports_top_download_pdf_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Download PDF", tint = TeaGreenPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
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
            // 6 Main Report Tabs (Hidden in standalone Profit & Loss Report)
            if (!isStandaloneProfitLoss) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabTitles.forEachIndexed { idx, title ->
                        FilterChip(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            label = {
                                Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            },
                            modifier = Modifier.testTag("report_tab_${title.lowercase().replace(" ", "_").replace("&", "and")}")
                        )
                    }
                }
            }

            // Action Bar: View | Save PDF | WhatsApp | Share
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = MaterialTheme.shapes.medium,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            val (file, _) = buildCurrentPdf()
                            ReportPdfGenerator.openPdfPreview(context, file)
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("report_view_pdf_button")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("View", fontSize = 11.5.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val (file, name) = buildCurrentPdf()
                            val saved = ReportPdfGenerator.savePdfToDownloads(context, file, name)
                            Toast.makeText(context, "Downloaded to $saved", Toast.LENGTH_LONG).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("report_download_pdf_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("PDF", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            when (selectedTab) {
                                0 -> {
                                    val periodLabelText = when (ledgerDatePreset) {
                                        "TODAY" -> "Today"
                                        "WEEK" -> "This Week"
                                        "MONTH" -> "This Month"
                                        "CUSTOM" -> {
                                            val f = ledgerStartMillis?.let { ledgerDateFmt.format(Date(it)) } ?: "Start"
                                            val t = ledgerEndMillis?.let { ledgerDateFmt.format(Date(it)) } ?: "Today"
                                            "$f - $t"
                                        }
                                        else -> "All Time"
                                    }
                                    val txForParty = (if (selectedPartyForLedger != null) {
                                        val p = selectedPartyForLedger!!
                                        transactions.filter {
                                            (it.partyId.isNotBlank() && it.partyId == p.id) ||
                                                it.partyName.equals(p.name, ignoreCase = true)
                                        }
                                    } else transactions).filter { matchesLedgerPeriod(it.date) }
                                    WhatsAppShareHelper.sharePartyLedgerToWhatsApp(
                                        context = context,
                                        profile = profile,
                                        party = selectedPartyForLedger,
                                        allParties = parties,
                                        transactions = txForParty,
                                        periodLabel = periodLabelText
                                    )
                                }
                                2 -> {
                                    val distData = BusinessReportsHelper.calculateDailyDistribution(transactions, deliveryDateMillis)
                                    WhatsAppShareHelper.shareDailyDistributionToWhatsApp(
                                        context = context,
                                        profile = profile,
                                        distData = distData
                                    )
                                }
                                3 -> {
                                    val pnl = BusinessReportsHelper.calculateProfitAndLoss(transactions, items, pnlPeriod)
                                    WhatsAppShareHelper.shareProfitAndLossToWhatsApp(
                                        context = context,
                                        profile = profile,
                                        pnl = pnl
                                    )
                                }
                                else -> {
                                    val (file, name) = buildCurrentPdf()
                                    WhatsAppShareHelper.sharePdfToWhatsApp(
                                        context = context,
                                        pdfFile = file,
                                        caption = "*${profile.name.ifBlank { "Travel Khata" }}* - ${tabTitles[selectedTab]} Report",
                                        subject = name
                                    )
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .testTag("report_whatsapp_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send on WhatsApp", tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("WhatsApp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    }
                    IconButton(
                        onClick = {
                            val (file, name) = buildCurrentPdf()
                            ReportPdfGenerator.sharePdfFile(context, file, name)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("report_share_pdf_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share PDF", tint = TeaGreenPrimary)
                    }
                }
            }

            // Tab Content
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> {
                        // Party / Shops Ledger View
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = ledgerSearchQuery,
                                onValueChange = { ledgerSearchQuery = it },
                                placeholder = { Text("Search shop by name or mobile...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Shop") },
                                trailingIcon = {
                                    if (ledgerSearchQuery.isNotBlank()) {
                                        IconButton(onClick = { ledgerSearchQuery = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                                        }
                                    }
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reports_ledger_search_field")
                            )

                            ExposedDropdownMenuBox(
                                expanded = ledgerPartyExpanded,
                                onExpandedChange = { ledgerPartyExpanded = it },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = selectedPartyForLedger?.let { "${it.name} (${formatRs(it.currentBalance)})" }
                                        ?: "All Shops Ledger Summary (${filteredLedgerParties.size})",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Select Shop") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = ledgerPartyExpanded) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                                    ),
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = ledgerPartyExpanded,
                                    onDismissRequest = { ledgerPartyExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Shops Summary (${filteredLedgerParties.size})") },
                                        onClick = {
                                            selectedPartyForLedger = null
                                            ledgerPartyExpanded = false
                                        }
                                    )
                                    filteredLedgerParties.forEach { party ->
                                        DropdownMenuItem(
                                            text = {
                                                val phoneTxt = if (party.phone.isNotBlank()) " (${party.phone})" else ""
                                                Text("${party.name}$phoneTxt — ${formatRs(party.currentBalance)}")
                                            },
                                            onClick = {
                                                selectedPartyForLedger = party
                                                ledgerPartyExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (selectedPartyForLedger != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "ALL" to "All Time",
                                        "TODAY" to "Today",
                                        "WEEK" to "This Week",
                                        "MONTH" to "This Month",
                                        "CUSTOM" to "Custom"
                                    ).forEach { (key, label) ->
                                        FilterChip(
                                            selected = ledgerDatePreset == key,
                                            onClick = {
                                                ledgerDatePreset = key
                                                if (key == "CUSTOM" && ledgerStartMillis == null && ledgerEndMillis == null) {
                                                    val now = System.currentTimeMillis()
                                                    val weekAgo = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -7) }.timeInMillis
                                                    ledgerStartMillis = weekAgo
                                                    ledgerEndMillis = now
                                                }
                                            },
                                            label = { Text(label, fontSize = 11.5.sp, maxLines = 1) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                                if (ledgerDatePreset == "CUSTOM") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { openLedgerDatePicker(isStart = true) },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = "From: ${ledgerStartMillis?.let { ledgerDateFmt.format(Date(it)) } ?: "Start"}",
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { openLedgerDatePicker(isStart = false) },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = "To: ${ledgerEndMillis?.let { ledgerDateFmt.format(Date(it)) } ?: "Today"}",
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                ledgerDatePreset = "ALL"
                                                ledgerStartMillis = null
                                                ledgerEndMillis = null
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear Date Filter", tint = TeaRed)
                                        }
                                    }
                                }
                            }

                            if (selectedPartyForLedger == null) {
                                val headers = listOf("#" to 32.dp, "Shop Name" to 150.dp, "Phone" to 96.dp, "Opening" to 96.dp, "Current Bal" to 104.dp, "Status" to 86.dp)
                                val rows = filteredLedgerParties.mapIndexed { idx, p ->
                                    val status = when {
                                        p.currentBalance > 0.01 -> "Due"
                                        p.currentBalance < -0.01 -> "Payable"
                                        else -> "Settled"
                                    }
                                    listOf("${idx + 1}", p.name, p.phone.ifBlank { "-" }, formatRs(p.openingBalance), formatRs(p.currentBalance), status)
                                }
                                ReportBorderedTable(headers = headers, rows = rows, emptyMessage = "No shops match your search.")
                            } else {
                                val party = selectedPartyForLedger!!
                                val pTx = transactions.filter {
                                    ((it.partyId.isNotBlank() && it.partyId == party.id) ||
                                        it.partyName.equals(party.name, ignoreCase = true)) &&
                                        matchesLedgerPeriod(it.date)
                                }.sortedBy { it.date }
                                var running = party.openingBalance
                                val headers = listOf("Date" to 86.dp, "Bill #" to 64.dp, "Type" to 78.dp, "Bill Amt" to 94.dp, "Paid/Rec." to 94.dp, "Balance" to 100.dp)
                                val rows = pTx.map { tx ->
                                    when (tx.type) {
                                        "SALE" -> running += (tx.totalAmount - tx.paidAmount)
                                        "PURCHASE" -> running -= (tx.totalAmount - tx.paidAmount)
                                        "PAYMENT_IN" -> running -= tx.paidAmount
                                        "PAYMENT_OUT" -> running += tx.paidAmount
                                    }
                                    listOf(
                                        formatInvoiceDate(tx.date),
                                        tx.invoiceNo.ifBlank { "-" },
                                        tx.type,
                                        formatRs(tx.totalAmount),
                                        formatRs(tx.paidAmount),
                                        formatRs(running)
                                    )
                                }
                                ReportBorderedTable(headers = headers, rows = rows, emptyMessage = "No transactions for ${party.name} in this period.")
                            }
                        }
                    }
                    1 -> {
                        // Stock Report View
                        val totalCtns = items.sumOf { it.stockCtns }
                        val totalPkts = items.sumOf { it.stockPkts }
                        val totalBdls = items.sumOf { it.stockBdls }
                        val totalKgs = items.sumOf { it.stockKgs }
                        val totalValue = items.sumOf { (it.stockKgs * it.pricePerKg).coerceAtLeast(0.0) }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReportKpiStrip(
                                items = listOf(
                                    "CTN" to "$totalCtns",
                                    "PKT" to "$totalPkts",
                                    "BDL" to "$totalBdls",
                                    "KGS" to formatNumberClean(totalKgs)
                                )
                            )
                            val headers = listOf(
                                "S. No" to 46.dp,
                                "Item Name" to 150.dp,
                                "Unit" to 52.dp,
                                "CTN (kg)" to 88.dp,
                                "PKT (kg)" to 88.dp,
                                "BDL (kg)" to 86.dp,
                                "Total KG" to 78.dp,
                                "Value (Rs)" to 102.dp
                            )
                            val sortedStockItems = items.sortedWith(
                                compareBy<TeaItem> { if (it.serialNo > 0) 0 else 1 }
                                    .thenBy { it.serialNo }
                                    .thenBy { it.name.lowercase() }
                            )
                            val rows = sortedStockItems.mapIndexed { idx, item ->
                                val ctnKg = if (item.ctnStockKgs > 0 || item.stockCtns == 0) item.ctnStockKgs else item.stockCtns * item.ctnWeightKg
                                val pktKg = if (item.pktStockKgs > 0 || item.stockPkts == 0) item.pktStockKgs else item.stockPkts * item.pktWeightKg
                                val bdlKg = if (item.bdlStockKgs > 0 || item.stockBdls == 0) item.bdlStockKgs else item.stockBdls * item.bdlWeightKg
                                val value = (item.stockKgs * item.pricePerKg).coerceAtLeast(0.0)
                                val sNo = if (item.serialNo > 0) item.serialNo else idx + 1
                                listOf(
                                    "$sNo",
                                    item.name,
                                    item.category,
                                    "${item.stockCtns} (${formatNumberClean(ctnKg)})",
                                    "${item.stockPkts} (${formatNumberClean(pktKg)})",
                                    "${item.stockBdls} (${formatNumberClean(bdlKg)})",
                                    formatNumberClean(item.stockKgs),
                                    formatRs(value)
                                )
                            }
                            ReportBorderedTable(
                                headers = headers,
                                rows = rows,
                                footerNote = "Total Estimated Stock Value: ${formatRs(totalValue)}",
                                emptyMessage = "No warehouse items found."
                            )
                        }
                    }
                    2 -> {
                        // Delivery / Daily Sales & Distribution Summary View
                        val distData = remember(transactions, deliveryDateMillis) {
                            BusinessReportsHelper.calculateDailyDistribution(transactions, deliveryDateMillis)
                        }
                        var viewMode by remember { mutableIntStateOf(0) } // 0 = Product breakdown, 1 = Shop drops

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Date switcher
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val today = remember { Calendar.getInstance() }
                                val isToday = deliveryCal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                                    deliveryCal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)

                                FilterChip(
                                    selected = isToday,
                                    onClick = { deliveryDateMillis = System.currentTimeMillis() },
                                    label = { Text("Today") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val yest = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                                        deliveryDateMillis = yest.timeInMillis
                                    },
                                    label = { Text("Yesterday") }
                                )
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = TeaGreenPrimary.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { openDeliveryDatePicker() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.Event, contentDescription = null, tint = TeaGreenPrimary, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(distData.dateLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TeaGreenPrimary)
                                    }
                                }
                            }

                            // Hero KPI Strips
                            ReportKpiStrip(
                                items = listOf(
                                    "CTN" to "${distData.totalCtns}",
                                    "PKT" to "${distData.totalPkts}",
                                    "BDL" to "${distData.totalBdls}",
                                    "KGS" to formatNumberClean(distData.totalKgs)
                                )
                            )
                            ReportKpiStrip(
                                items = listOf(
                                    "Drops" to "${distData.dropCount}",
                                    "Revenue" to formatRs(distData.totalRevenue),
                                    "Recovered" to formatRs(distData.totalReceived),
                                    "Due" to formatRs(distData.totalBalance)
                                )
                            )

                            Button(
                                onClick = {
                                    WhatsAppShareHelper.shareDailyDistributionToWhatsApp(
                                        context = context,
                                        profile = profile,
                                        distData = distData
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("delivery_one_tap_whatsapp_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send Daily Distribution on WhatsApp", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.5.sp)
                            }

                            // View Mode Switcher
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = viewMode == 0,
                                    onClick = { viewMode = 0 },
                                    label = { Text("Item Breakdown (${distData.itemBreakdowns.size})", fontSize = 11.5.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = viewMode == 1,
                                    onClick = { viewMode = 1 },
                                    label = { Text("Shop Manifest (${distData.shopDeliveries.size})", fontSize = 11.5.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (viewMode == 0) {
                                val headers = listOf(
                                    "#" to 34.dp,
                                    "Item Name" to 150.dp,
                                    "CTN" to 58.dp,
                                    "PKT" to 58.dp,
                                    "BDL" to 54.dp,
                                    "Delivered KG" to 96.dp,
                                    "Amount" to 96.dp
                                )
                                val rows = distData.itemBreakdowns.mapIndexed { idx, item ->
                                    listOf(
                                        "${idx + 1}",
                                        item.itemName,
                                        "${item.ctns}",
                                        "${item.pkts}",
                                        "${item.bdls}",
                                        formatNumberClean(item.kgs),
                                        formatRs(item.totalAmount)
                                    )
                                }
                                ReportBorderedTable(
                                    headers = headers,
                                    rows = rows,
                                    footerNote = "Total Delivered: ${distData.totalCtns} CTN | ${distData.totalPkts} PKT | ${formatNumberClean(distData.totalKgs)} KG",
                                    emptyMessage = "No sales deliveries recorded on ${distData.dateLabel}."
                                )
                            } else {
                                val headers = listOf(
                                    "#" to 34.dp,
                                    "Shop / Customer" to 140.dp,
                                    "Inv #" to 64.dp,
                                    "Time" to 68.dp,
                                    "C/P/B/KG" to 110.dp,
                                    "Bill Amt" to 90.dp,
                                    "Due Amt" to 90.dp
                                )
                                val rows = distData.shopDeliveries.mapIndexed { idx, del ->
                                    listOf(
                                        "${idx + 1}",
                                        del.shopName,
                                        del.invoiceNo.ifBlank { "-" },
                                        del.timeFormatted,
                                        "${del.ctns}C/${del.pkts}P/${del.bdls}B/${formatNumberClean(del.kgs)}k",
                                        formatRs(del.totalAmount),
                                        formatRs(del.balanceDue)
                                    )
                                }
                                ReportBorderedTable(
                                    headers = headers,
                                    rows = rows,
                                    footerNote = "${distData.dropCount} Shop Drops • Total Sale: ${formatRs(distData.totalRevenue)}",
                                    emptyMessage = "No shop deliveries on ${distData.dateLabel}."
                                )
                            }
                        }
                    }
                    3 -> {
                        // Profit & Loss Report View (Sirf Profit & Loss)
                        val pnl = remember(transactions, items, pnlPeriod) {
                            BusinessReportsHelper.calculateProfitAndLoss(transactions, items, pnlPeriod)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Period filter chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("ALL" to "All Time", "TODAY" to "Today", "WEEK" to "This Week", "MONTH" to "This Month").forEach { (key, label) ->
                                    FilterChip(
                                        selected = pnlPeriod == key,
                                        onClick = { pnlPeriod = key },
                                        label = {
                                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                Text(label, fontSize = 11.sp, maxLines = 1)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Profit & Loss Summary Cards (Sirf Profit aur Loss)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                    shape = MaterialTheme.shapes.small,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Total Profit", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                                        Text(formatRs(pnl.totalProfit), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TeaGreenPrimary, maxLines = 1)
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                    shape = MaterialTheme.shapes.small,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Total Loss", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                                        Text(formatRs(pnl.totalLoss), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TeaRed, maxLines = 1)
                                    }
                                }
                            }

                            // Net Profit / Loss Banner
                            val isProfitable = pnl.netProfit >= 0.0
                            Surface(
                                color = if (isProfitable) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                                border = BorderStroke(1.dp, if (isProfitable) TeaGreenPrimary else TeaRed),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (isProfitable) "NET PROFIT (NAFA)" else "NET LOSS (NUQSAN)",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isProfitable) TeaGreenDark else TeaRed
                                        )
                                        Text(
                                            text = pnl.periodLabel,
                                            fontSize = 10.5.sp,
                                            color = Color.DarkGray
                                        )
                                    }
                                    Text(
                                        text = formatRs(kotlin.math.abs(pnl.netProfit)),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (isProfitable) TeaGreenDark else TeaRed
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    WhatsAppShareHelper.shareProfitAndLossToWhatsApp(
                                        context = context,
                                        profile = profile,
                                        pnl = pnl
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("pnl_one_tap_whatsapp_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send Profit & Loss on WhatsApp", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.5.sp)
                            }

                            // Profit & Loss Only Table
                            val headers = listOf(
                                "#" to 36.dp,
                                "Item / Particulars" to 160.dp,
                                "Profit (Rs)" to 96.dp,
                                "Loss (Rs)" to 96.dp
                            )
                            val rows = buildList {
                                pnl.productBreakdowns.forEach { p ->
                                    val idx = size + 1
                                    add(
                                        listOf(
                                            "$idx",
                                            p.itemName,
                                            if (p.grossProfit >= 0.0) formatRs(p.grossProfit) else "-",
                                            if (p.grossProfit < 0.0) formatRs(-p.grossProfit) else "-"
                                        )
                                    )
                                }
                                if (pnl.invoiceDiscounts > 0.0) {
                                    add(listOf("${size + 1}", "Bill Discounts", "-", formatRs(pnl.invoiceDiscounts)))
                                }
                                if (pnl.operatingExpenses > 0.0) {
                                    add(listOf("${size + 1}", "Expenses", "-", formatRs(pnl.operatingExpenses)))
                                }
                            }
                            ReportBorderedTable(
                                headers = headers,
                                rows = rows,
                                footerNote = "Profit: ${formatRs(pnl.totalProfit)}  |  Loss: ${formatRs(pnl.totalLoss)}  |  ${if (isProfitable) "Net Profit" else "Net Loss"}: ${formatRs(kotlin.math.abs(pnl.netProfit))}",
                                emptyMessage = "No profit or loss recorded for this period."
                            )
                        }
                    }
                    4 -> {
                        // Purchase Report View (Daily / Weekly / Monthly / All)
                        val purchases = remember(transactions, purchasePeriod) {
                            filterPurchasesByPeriod(transactions, purchasePeriod)
                        }
                        val totalPurchaseAmt = purchases.sumOf { it.totalAmount }
                        val totalPurchasePaid = purchases.sumOf { it.paidAmount }
                        val totalPurchaseDue = purchases.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0.0) }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("ALL" to "All", "DAILY" to "Daily", "WEEKLY" to "Weekly", "MONTHLY" to "Monthly").forEach { (key, label) ->
                                    FilterChip(
                                        selected = purchasePeriod == key,
                                        onClick = { purchasePeriod = key },
                                        label = {
                                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                Text(label, fontSize = 11.sp, maxLines = 1)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            ReportKpiStrip(
                                items = listOf(
                                    "Bills" to "${purchases.size}",
                                    "Total" to formatRs(totalPurchaseAmt),
                                    "Paid" to formatRs(totalPurchasePaid),
                                    "Due" to formatRs(totalPurchaseDue)
                                )
                            )
                            val headers = listOf(
                                "Date" to 86.dp,
                                "Bill #" to 60.dp,
                                "Party" to 130.dp,
                                "C/P/B/KG" to 120.dp,
                                "Disc" to 82.dp,
                                "Tax" to 78.dp,
                                "Total" to 96.dp,
                                "Due" to 90.dp
                            )
                            val rows = purchases.sortedByDescending { it.date }.map { tx ->
                                val c = tx.items.sumOf { it.ctns }
                                val p = tx.items.sumOf { it.pkts }
                                val b = tx.items.sumOf { it.bdls }
                                val kg = tx.items.sumOf { it.kgs }
                                val disc = tx.items.sumOf { it.itemDiscountRs } + tx.discountAmount
                                val due = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                                listOf(
                                    formatInvoiceDate(tx.date),
                                    tx.invoiceNo.ifBlank { "-" },
                                    tx.partyName,
                                    "${c}C/${p}P/${b}B/${formatNumberClean(kg)}kg",
                                    formatRs(disc),
                                    formatRs(tx.taxAmount),
                                    formatRs(tx.totalAmount),
                                    formatRs(due)
                                )
                            }
                            ReportBorderedTable(headers = headers, rows = rows, emptyMessage = "No purchase bills for selected period.")
                        }
                    }
                    else -> {
                        // Daily + Weekly + Monthly Summary Report View + Interactive Trend Graph
                        val periodRows = remember(transactions, summaryPeriod) {
                            groupTransactionsByPeriod(transactions, summaryPeriod)
                        }
                        val grandSales = periodRows.sumOf { it.salesAmount }
                        val grandPurch = periodRows.sumOf { it.purchaseAmount }
                        val grandCtns = periodRows.sumOf { it.totalCtns }
                        val grandKgs = periodRows.sumOf { it.totalKgs }
                        val chartPeriodMode = when (summaryPeriod) {
                            "WEEKLY" -> AnalyticsPeriodMode.WEEKLY
                            "MONTHLY" -> AnalyticsPeriodMode.MONTHLY
                            else -> AnalyticsPeriodMode.DAILY
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("DAILY" to "Daily", "WEEKLY" to "Weekly", "MONTHLY" to "Monthly").forEach { (key, label) ->
                                    FilterChip(
                                        selected = summaryPeriod == key,
                                        onClick = { summaryPeriod = key },
                                        label = {
                                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("summary_period_${key.lowercase()}")
                                    )
                                }
                                FilterChip(
                                    selected = showSummaryChart,
                                    onClick = { showSummaryChart = !showSummaryChart },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.ShowChart,
                                            contentDescription = "Toggle Trend Graph",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text("Graph", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("summary_toggle_chart_button")
                                )
                            }

                            if (showSummaryChart) {
                                SalesAnalyticsChartCard(
                                    transactions = transactions,
                                    externalPeriodMode = chartPeriodMode,
                                    onPeriodModeChange = { mode ->
                                        summaryPeriod = when (mode) {
                                            AnalyticsPeriodMode.DAILY -> "DAILY"
                                            AnalyticsPeriodMode.WEEKLY -> "WEEKLY"
                                            AnalyticsPeriodMode.MONTHLY -> "MONTHLY"
                                        }
                                    },
                                    defaultMetricMode = AnalyticsMetricMode.SALES_RECOVERY,
                                    defaultChartStyle = AnalyticsChartStyle.TREND
                                )
                            }

                            ReportKpiStrip(
                                items = listOf(
                                    "Sales" to formatRs(grandSales),
                                    "Purchase" to formatRs(grandPurch),
                                    "CTN" to "$grandCtns",
                                    "KGS" to formatNumberClean(grandKgs)
                                )
                            )
                            val headers = listOf(
                                "Period" to 112.dp,
                                "Bills" to 46.dp,
                                "CTN" to 48.dp,
                                "PKT" to 48.dp,
                                "BDL" to 48.dp,
                                "KG" to 66.dp,
                                "Sales (Rs)" to 98.dp,
                                "Purchase (Rs)" to 98.dp,
                                "Received" to 92.dp,
                                "Due (Rs)" to 90.dp
                            )
                            val rows = periodRows.map { r ->
                                listOf(
                                    r.periodLabel,
                                    "${r.billCount}",
                                    "${r.totalCtns}",
                                    "${r.totalPkts}",
                                    "${r.totalBdls}",
                                    formatNumberClean(r.totalKgs),
                                    formatRs(r.salesAmount),
                                    formatRs(r.purchaseAmount),
                                    formatRs(r.cashReceived),
                                    formatRs(r.dueAmount)
                                )
                            }
                            ReportBorderedTable(
                                headers = headers,
                                rows = rows,
                                emptyMessage = "No transactions recorded yet.",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportKpiStrip(items: List<Pair<String, String>>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.forEach { (label, value) ->
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = MaterialTheme.shapes.small,
                tonalElevation = 1.dp,
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                    Text(
                        text = value,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TeaGreenPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportBorderedTable(
    headers: List<Pair<String, Dp>>,
    rows: List<List<String>>,
    footerNote: String = "",
    emptyMessage: String,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    Surface(
        color = Color.White,
        shape = MaterialTheme.shapes.small,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxHeight(),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .background(Color(0xFFEEF2EE))
                                .border(1.dp, Color.Black)
                        ) {
                            headers.forEach { (label, w) ->
                                Box(
                                    modifier = Modifier
                                        .width(w)
                                        .border(0.4.dp, Color.Black)
                                        .padding(horizontal = 6.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black, maxLines = 1)
                                }
                            }
                        }
                    }

                    if (rows.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emptyMessage, fontSize = 13.sp, color = Color.DarkGray)
                            }
                        }
                    } else {
                        items(rows) { row ->
                            Row(
                                modifier = Modifier.border(0.5.dp, Color.Black)
                            ) {
                                row.forEachIndexed { colIdx, cell ->
                                    val w = headers.getOrNull(colIdx)?.second ?: 80.dp
                                    Box(
                                        modifier = Modifier
                                            .width(w)
                                            .border(0.3.dp, Color.Black)
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        contentAlignment = if (colIdx >= 3) Alignment.CenterEnd else Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = cell,
                                            fontSize = 10.5.sp,
                                            color = Color.Black,
                                            textAlign = if (colIdx >= 3) TextAlign.End else TextAlign.Start,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (footerNote.isNotBlank()) {
                HorizontalDivider(color = Color.Black.copy(alpha = 0.25f))
                Text(
                    text = footerNote,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TeaGreenPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun filterPurchasesByPeriod(transactions: List<TransactionRecord>, period: String): List<TransactionRecord> {
    val purchases = transactions.filter { it.type == "PURCHASE" }
    if (period == "ALL") return purchases
    val nowCal = Calendar.getInstance()
    val txCal = Calendar.getInstance()
    return purchases.filter { tx ->
        txCal.timeInMillis = tx.date
        when (period) {
            "DAILY" -> nowCal.get(Calendar.YEAR) == txCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) == txCal.get(Calendar.DAY_OF_YEAR)
            "WEEKLY" -> nowCal.get(Calendar.YEAR) == txCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.WEEK_OF_YEAR) == txCal.get(Calendar.WEEK_OF_YEAR)
            "MONTHLY" -> nowCal.get(Calendar.YEAR) == txCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.MONTH) == txCal.get(Calendar.MONTH)
            else -> true
        }
    }
}

private fun groupTransactionsByPeriod(transactions: List<TransactionRecord>, period: String): List<PeriodReportRow> {
    val dayFmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
    val monthFmt = SimpleDateFormat("MMM yyyy", Locale.US)
    val cal = Calendar.getInstance()

    val grouped = transactions.groupBy { tx ->
        cal.timeInMillis = tx.date
        when (period) {
            "DAILY" -> dayFmt.format(Date(tx.date))
            "WEEKLY" -> "Wk ${cal.get(Calendar.WEEK_OF_YEAR)}, ${cal.get(Calendar.YEAR)}"
            else -> monthFmt.format(Date(tx.date))
        }
    }

    return grouped.map { (label, txList) ->
        val sortKey = txList.maxOfOrNull { it.date } ?: 0L
        var ctns = 0
        var pkts = 0
        var bdls = 0
        var kgs = 0.0
        var sales = 0.0
        var purchases = 0.0
        var received = 0.0
        var disc = 0.0
        var tax = 0.0
        var due = 0.0

        txList.forEach { tx ->
            if (tx.type == "SALE") {
                sales += tx.totalAmount
                received += tx.paidAmount
                due += (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
            } else if (tx.type == "PURCHASE") {
                purchases += tx.totalAmount
            } else if (tx.type == "PAYMENT_IN") {
                received += tx.paidAmount
            }
            disc += tx.items.sumOf { it.itemDiscountRs } + tx.discountAmount
            tax += tx.taxAmount
            tx.items.forEach { item ->
                ctns += item.ctns
                pkts += item.pkts
                bdls += item.bdls
                kgs += item.kgs
            }
        }

        PeriodReportRow(
            periodLabel = label,
            sortKey = sortKey,
            billCount = txList.size,
            totalCtns = ctns,
            totalPkts = pkts,
            totalBdls = bdls,
            totalKgs = kgs,
            salesAmount = sales,
            purchaseAmount = purchases,
            cashReceived = received,
            discountAmount = disc,
            taxAmount = tax,
            dueAmount = due
        )
    }.sortedByDescending { it.sortKey }
}
