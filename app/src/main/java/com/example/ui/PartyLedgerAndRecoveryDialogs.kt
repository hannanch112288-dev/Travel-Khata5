package com.example.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DistributionProfileManager
import com.example.data.Party
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.ReportPdfGenerator
import com.example.util.WhatsAppShareHelper
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ShopsLedgerDatePreset(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    CUSTOM("Custom Range")
}

private fun normalizeDayStart(millis: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

private fun normalizeDayEnd(millis: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    c.set(Calendar.HOUR_OF_DAY, 23)
    c.set(Calendar.MINUTE, 59)
    c.set(Calendar.SECOND, 59)
    c.set(Calendar.MILLISECOND, 999)
    return c.timeInMillis
}

private fun matchesShopsLedgerDateRange(
    dateMillis: Long,
    preset: ShopsLedgerDatePreset,
    customStart: Long?,
    customEnd: Long?
): Boolean {
    if (preset == ShopsLedgerDatePreset.ALL) return true
    val now = Calendar.getInstance()
    return when (preset) {
        ShopsLedgerDatePreset.ALL -> true
        ShopsLedgerDatePreset.TODAY -> {
            dateMillis in normalizeDayStart(now.timeInMillis)..normalizeDayEnd(now.timeInMillis)
        }
        ShopsLedgerDatePreset.THIS_WEEK -> {
            val c = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
            }
            val weekStart = normalizeDayStart(c.timeInMillis)
            val weekEnd = normalizeDayEnd(now.timeInMillis)
            dateMillis in weekStart..weekEnd
        }
        ShopsLedgerDatePreset.THIS_MONTH -> {
            val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
            val monthStart = normalizeDayStart(c.timeInMillis)
            val monthEnd = normalizeDayEnd(now.timeInMillis)
            dateMillis in monthStart..monthEnd
        }
        ShopsLedgerDatePreset.CUSTOM -> {
            val afterStart = customStart == null || dateMillis >= normalizeDayStart(customStart)
            val beforeEnd = customEnd == null || dateMillis <= normalizeDayEnd(customEnd)
            afterStart && beforeEnd
        }
    }
}

private fun shopsLedgerPeriodStartCutoff(
    preset: ShopsLedgerDatePreset,
    customStart: Long?
): Long? {
    val now = Calendar.getInstance()
    return when (preset) {
        ShopsLedgerDatePreset.ALL -> null
        ShopsLedgerDatePreset.TODAY -> normalizeDayStart(now.timeInMillis)
        ShopsLedgerDatePreset.THIS_WEEK -> {
            val c = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
            }
            normalizeDayStart(c.timeInMillis)
        }
        ShopsLedgerDatePreset.THIS_MONTH -> {
            val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
            normalizeDayStart(c.timeInMillis)
        }
        ShopsLedgerDatePreset.CUSTOM -> customStart?.let { normalizeDayStart(it) }
    }
}

private fun shopTxBalanceDelta(tx: TransactionRecord): Double = when (tx.type) {
    "SALE" -> tx.totalAmount - tx.paidAmount
    "SALE_RETURN" -> -(tx.totalAmount - tx.paidAmount)
    "PURCHASE" -> -(tx.totalAmount - tx.paidAmount)
    "PAYMENT_IN", "RECOVERY" -> -(if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount)
    "PAYMENT_OUT" -> tx.paidAmount
    else -> 0.0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryDialog(
    parties: List<Party>,
    nextVoucherNumber: String,
    currencyFormat: NumberFormat,
    onDismiss: () -> Unit,
    onSaveRecovery: (TransactionRecord, (Boolean) -> Unit) -> Unit
) {
    val initialParty = remember(parties) {
        parties.firstOrNull { it.currentBalance > 0 } ?: parties.firstOrNull()
    }

    var selectedParty by remember { mutableStateOf(initialParty) }
    var partyExpanded by remember { mutableStateOf(false) }
    var voucherNo by remember { mutableStateOf(nextVoucherNumber) }
    var amountStr by remember {
        mutableStateOf(
            if (initialParty != null && initialParty.currentBalance > 0) {
                "%.2f".format(initialParty.currentBalance)
            } else ""
        )
    }
    var paymentMode by remember { mutableStateOf("Cash") }
    var notes by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val enteredAmount = amountStr.toDoubleOrNull() ?: 0.0
    val currentDue = selectedParty?.currentBalance ?: 0.0
    val remainingAfter = currentDue - enteredAmount

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    title = {
                        Column {
                            Text("Recovery", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                "Receive Payment from Party",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (!isSaving) onDismiss() }) {
                            Icon(Icons.Default.Close, contentDescription = "Close Recovery Dialog")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (parties.isEmpty()) {
                        Surface(
                            color = TeaRed.copy(alpha = 0.1f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No parties added yet. Please add a party first to record recovery.",
                                color = TeaRed,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = partyExpanded,
                            onExpandedChange = { partyExpanded = it },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedParty?.name ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Select Party *") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                                singleLine = true,
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("recovery_party_field")
                            )
                            ExposedDropdownMenu(
                                expanded = partyExpanded,
                                onDismissRequest = { partyExpanded = false }
                            ) {
                                parties.forEach { party ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(party.name, fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    text = if (party.currentBalance >= 0) {
                                                        "Due: ${currencyFormat.format(party.currentBalance)}"
                                                    } else {
                                                        "Payable: ${currencyFormat.format(-party.currentBalance)}"
                                                    },
                                                    fontSize = 11.sp,
                                                    color = if (party.currentBalance > 0) TeaRed else TeaGreen
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedParty = party
                                            partyExpanded = false
                                            errorText = null
                                            if (party.currentBalance > 0) {
                                                amountStr = "%.2f".format(party.currentBalance)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        if (selectedParty != null) {
                            Surface(
                                color = TeaGreenPrimary.copy(alpha = 0.08f),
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
                                            "Current Balance",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                        )
                                        Text(
                                            text = if (currentDue >= 0) {
                                                "Due: ${currencyFormat.format(currentDue)}"
                                            } else {
                                                "Payable: ${currencyFormat.format(-currentDue)}"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = if (currentDue > 0) TeaRed else TeaGreen
                                        )
                                    }
                                    if (currentDue > 0) {
                                        FilledTonalButton(
                                            onClick = { amountStr = "%.2f".format(currentDue) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Full Due")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = voucherNo,
                            onValueChange = { voucherNo = it },
                            label = { Text("Voucher #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = amountStr,
                            onValueChange = {
                                amountStr = it
                                errorText = null
                            },
                            label = { Text("Amount Received *") },
                            leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("recovery_amount_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Cash", "Bank", "EasyPaisa", "JazzCash").forEach { mode ->
                            FilterChip(
                                selected = paymentMode == mode,
                                onClick = { paymentMode = mode },
                                label = { Text(mode, fontSize = 11.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Note / Reference (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedParty != null && enteredAmount > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Balance After Recovery:",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                            Text(
                                text = if (remainingAfter >= 0) {
                                    currencyFormat.format(remainingAfter)
                                } else {
                                    "Advance: ${currencyFormat.format(-remainingAfter)}"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (remainingAfter > 0.01) TeaRed else TeaGreen
                            )
                        }
                    }

                    if (errorText != null) {
                        Text(errorText!!, color = TeaRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (!isSaving) onDismiss() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val party = selectedParty
                                if (party == null) {
                                    errorText = "Please select a party."
                                    return@Button
                                }
                                if (enteredAmount <= 0.0) {
                                    errorText = "Enter a valid recovery amount greater than 0."
                                    return@Button
                                }
                                isSaving = true
                                val finalNote = buildString {
                                    append("Recovery ($paymentMode)")
                                    if (notes.isNotBlank()) append(" - ${notes.trim()}")
                                }
                                val tx = TransactionRecord(
                                    partyId = party.id,
                                    partyName = party.name,
                                    type = "PAYMENT_IN",
                                    invoiceNo = voucherNo.trim().ifBlank { nextVoucherNumber },
                                    totalAmount = enteredAmount,
                                    paidAmount = enteredAmount,
                                    notes = finalNote
                                )
                                onSaveRecovery(tx) { success ->
                                    isSaving = false
                                    if (success) {
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = !isSaving && parties.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("save_recovery_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Recovery", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyLedgerDialog(
    parties: List<Party>,
    transactions: List<TransactionRecord>,
    currencyFormat: NumberFormat,
    onDismiss: () -> Unit,
    onRecordRecovery: () -> Unit = {}
) {
    val context = LocalContext.current
    val profile = remember { DistributionProfileManager(context).getProfile() }

    var shopSearchQuery by remember { mutableStateOf("") }
    val filteredParties = remember(parties, shopSearchQuery) {
        val q = shopSearchQuery.trim()
        if (q.isBlank()) {
            parties
        } else {
            val qDigits = q.filter { it.isDigit() }
            parties.filter { party ->
                party.name.contains(q, ignoreCase = true) ||
                    party.phone.contains(q, ignoreCase = true) ||
                    (qDigits.isNotEmpty() && party.phone.filter { it.isDigit() }.contains(qDigits))
            }
        }
    }

    var selectedParty by remember { mutableStateOf(parties.firstOrNull()) }
    var partyExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(filteredParties) {
        val current = selectedParty
        if (filteredParties.isNotEmpty()) {
            if (current == null || filteredParties.none { it.id == current.id && it.name == current.name }) {
                selectedParty = filteredParties.first()
            }
        } else {
            selectedParty = null
        }
    }

    var datePreset by remember { mutableStateOf(ShopsLedgerDatePreset.ALL) }
    var customStartMillis by remember { mutableStateOf<Long?>(null) }
    var customEndMillis by remember { mutableStateOf<Long?>(null) }
    val shortDateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    fun openRangeDatePicker(isStart: Boolean) {
        val seed = (if (isStart) customStartMillis else customEndMillis) ?: System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = seed }
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                }.timeInMillis
                datePreset = ShopsLedgerDatePreset.CUSTOM
                if (isStart) {
                    val startNorm = normalizeDayStart(picked)
                    customStartMillis = startNorm
                    if (customEndMillis != null && startNorm > normalizeDayEnd(customEndMillis!!)) {
                        customEndMillis = normalizeDayEnd(picked)
                    }
                } else {
                    val endNorm = normalizeDayEnd(picked)
                    customEndMillis = endNorm
                    if (customStartMillis != null && endNorm < normalizeDayStart(customStartMillis!!)) {
                        customStartMillis = normalizeDayStart(picked)
                    }
                }
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val activePeriodLabel = remember(datePreset, customStartMillis, customEndMillis) {
        when (datePreset) {
            ShopsLedgerDatePreset.ALL -> "All Time"
            ShopsLedgerDatePreset.TODAY -> "Today (${shortDateFmt.format(Date())})"
            ShopsLedgerDatePreset.THIS_WEEK -> "This Week"
            ShopsLedgerDatePreset.THIS_MONTH -> "This Month"
            ShopsLedgerDatePreset.CUSTOM -> {
                val from = customStartMillis?.let { shortDateFmt.format(Date(it)) } ?: "Start"
                val to = customEndMillis?.let { shortDateFmt.format(Date(it)) } ?: "Today"
                "$from - $to"
            }
        }
    }

    val periodOpeningBalance = remember(selectedParty, transactions, datePreset, customStartMillis) {
        val party = selectedParty ?: return@remember 0.0
        val cutoff = shopsLedgerPeriodStartCutoff(datePreset, customStartMillis) ?: return@remember party.openingBalance
        val priorDelta = transactions
            .filter { tx ->
                ((party.id.isNotBlank() && tx.partyId == party.id) ||
                    tx.partyName.equals(party.name, ignoreCase = true)) &&
                    tx.date < cutoff
            }
            .sumOf { shopTxBalanceDelta(it) }
        party.openingBalance + priorDelta
    }

    val partyTransactions = remember(selectedParty, transactions, datePreset, customStartMillis, customEndMillis) {
        val party = selectedParty ?: return@remember emptyList()
        transactions.filter { tx ->
            val matchesParty = (party.id.isNotBlank() && tx.partyId == party.id) ||
                tx.partyName.equals(party.name, ignoreCase = true)
            val matchesDate = matchesShopsLedgerDateRange(tx.date, datePreset, customStartMillis, customEndMillis)
            matchesParty && matchesDate
        }.sortedByDescending { it.date }
    }

    val totalSales = remember(partyTransactions) {
        partyTransactions.filter { it.type == "SALE" }.sumOf { it.totalAmount }
    }
    val totalPurchases = remember(partyTransactions) {
        partyTransactions.filter { it.type == "PURCHASE" }.sumOf { it.totalAmount }
    }
    val totalRecovered = remember(partyTransactions) {
        partyTransactions.filter { it.type == "PAYMENT_IN" || it.type == "RECOVERY" }
            .sumOf { if (it.paidAmount > 0.0) it.paidAmount else it.totalAmount } +
            partyTransactions.filter { it.type == "SALE" }.sumOf { it.paidAmount }
    }

    fun exportShopsLedgerPdf(openPreview: Boolean = false, shareInstead: Boolean = false) {
        val party = selectedParty
        val currentProfile = DistributionProfileManager(context).getProfile()
        val file = ReportPdfGenerator.generatePartyLedgerPdf(
            context = context,
            profile = currentProfile,
            party = party,
            allParties = filteredParties.ifEmpty { parties },
            transactions = partyTransactions,
            periodLabel = activePeriodLabel,
            openingBalanceOverride = if (party != null) periodOpeningBalance else null
        )
        val fileName = if (party != null) {
            "Shops_Ledger_${party.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.pdf"
        } else {
            "All_Shops_Ledger.pdf"
        }
        when {
            shareInstead -> ReportPdfGenerator.sharePdfFile(context, file, fileName.removeSuffix(".pdf"))
            openPreview -> ReportPdfGenerator.openPdfPreview(context, file)
            else -> {
                val saved = ReportPdfGenerator.savePdfToDownloads(context, file, fileName)
                Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun sharePartyStatement() {
        val party = selectedParty ?: return
        val sb = StringBuilder()
        sb.append("*${profile.name} - SHOPS LEDGER STATEMENT*\n")
        if (profile.address.isNotBlank() || profile.city.isNotBlank()) {
            sb.append("${profile.address}, ${profile.city}\n")
        }
        val mobiles = listOf(profile.mobile1, profile.mobile2).filter { it.isNotBlank() }.joinToString(" / ")
        if (mobiles.isNotBlank()) sb.append("Tel: $mobiles\n")
        sb.append("\nShop: ${party.name}\n")
        sb.append("Period: $activePeriodLabel\n")
        if (party.phone.isNotBlank()) sb.append("Phone: ${party.phone}\n")
        if (party.address.isNotBlank()) sb.append("Address: ${party.address}\n")
        sb.append("Opening Balance: ${currencyFormat.format(periodOpeningBalance)}\n")
        sb.append("Period Sales Billed: ${currencyFormat.format(totalSales)}\n")
        sb.append("Period Cash Received: ${currencyFormat.format(totalRecovered)}\n")
        sb.append("Current Balance: ${currencyFormat.format(party.currentBalance)}\n\n")
        sb.append("--- LEDGER ENTRIES (${partyTransactions.size}) ---\n")
        if (partyTransactions.isEmpty()) {
            sb.append("No transactions recorded yet.\n")
        } else {
            partyTransactions.forEach { tx ->
                val dateStr = DateFormat.format("dd MMM yyyy", tx.date).toString()
                sb.append("• $dateStr | #${tx.invoiceNo} [${tx.type}] | Total: ${currencyFormat.format(tx.totalAmount)} | Paid: ${currencyFormat.format(tx.paidAmount)}\n")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Shops Ledger - ${party.name}")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Shops Ledger"))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Column {
                            Text("Shops Ledger (Khata)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                "Shop-wise bills, recovery & PDF report",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close Shops Ledger")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { exportShopsLedgerPdf(openPreview = true) },
                            enabled = selectedParty != null || parties.isNotEmpty(),
                            modifier = Modifier.size(48.dp).testTag("party_ledger_view_pdf_button")
                        ) {
                            Icon(
                                Icons.Default.Visibility,
                                contentDescription = "View Ledger PDF",
                                tint = TeaGreenPrimary
                            )
                        }
                        IconButton(
                            onClick = { exportShopsLedgerPdf(openPreview = false) },
                            enabled = selectedParty != null || parties.isNotEmpty(),
                            modifier = Modifier.size(48.dp).testTag("party_ledger_download_pdf_button")
                        ) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = "Download Ledger PDF",
                                tint = TeaGreenPrimary
                            )
                        }
                        IconButton(
                            onClick = {
                                val party = selectedParty ?: return@IconButton
                                val currentProfile = DistributionProfileManager(context).getProfile()
                                WhatsAppShareHelper.sharePartyLedgerToWhatsApp(
                                    context = context,
                                    profile = currentProfile,
                                    party = party,
                                    allParties = parties,
                                    transactions = partyTransactions,
                                    periodLabel = activePeriodLabel,
                                    openingBalanceOverride = periodOpeningBalance
                                )
                            },
                            enabled = selectedParty != null,
                            modifier = Modifier.size(48.dp).testTag("party_ledger_whatsapp_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Ledger on WhatsApp",
                                tint = TeaWhatsApp
                            )
                        }
                        IconButton(
                            onClick = { sharePartyStatement() },
                            enabled = selectedParty != null,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "Share Party Statement",
                                tint = TeaGreenPrimary
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    if (parties.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "No parties available yet. Add a party first to view its ledger.",
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                                )
                            }
                        }
                    } else {
                        item {
                            OutlinedTextField(
                                value = shopSearchQuery,
                                onValueChange = { shopSearchQuery = it },
                                placeholder = { Text("Search shop by name or mobile number...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Shop") },
                                trailingIcon = {
                                    if (shopSearchQuery.isNotBlank()) {
                                        IconButton(
                                            onClick = { shopSearchQuery = "" },
                                            modifier = Modifier.testTag("shops_ledger_clear_search_button")
                                        ) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear Search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("shops_ledger_search_field")
                            )
                        }

                        if (shopSearchQuery.isNotBlank()) {
                            if (filteredParties.isEmpty()) {
                                item {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.8.dp, TeaRed.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "No shops match \"$shopSearchQuery\"",
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = { shopSearchQuery = "" },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Reset")
                                            }
                                        }
                                    }
                                }
                            } else {
                                item {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(filteredParties, key = { it.id.ifBlank { it.name } }) { party ->
                                            val isSelected = selectedParty?.id == party.id && selectedParty?.name == party.name
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { selectedParty = party },
                                                label = {
                                                    Text(
                                                        text = if (party.phone.isNotBlank()) "${party.name} (${party.phone})" else party.name,
                                                        fontSize = 12.sp,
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

                        if (filteredParties.isNotEmpty()) {
                            item {
                                ExposedDropdownMenuBox(
                                    expanded = partyExpanded,
                                    onExpandedChange = { partyExpanded = it },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = selectedParty?.let {
                                            val phoneLabel = if (it.phone.isNotBlank()) " • ${it.phone}" else ""
                                            "${it.name}$phoneLabel"
                                        } ?: "",
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Select Shop (${filteredParties.size})") },
                                        leadingIcon = { Icon(Icons.Default.MenuBook, contentDescription = null) },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                            .testTag("party_ledger_selector")
                                    )
                                    ExposedDropdownMenu(
                                        expanded = partyExpanded,
                                        onDismissRequest = { partyExpanded = false }
                                    ) {
                                        filteredParties.forEach { party ->
                                            DropdownMenuItem(
                                                text = {
                                                    Column {
                                                        Text(
                                                            "${party.name} — ${currencyFormat.format(party.currentBalance)}",
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        if (party.phone.isNotBlank()) {
                                                            Text(
                                                                party.phone,
                                                                fontSize = 11.sp,
                                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                            )
                                                        }
                                                    }
                                                },
                                                onClick = {
                                                    selectedParty = party
                                                    partyExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (selectedParty != null) {
                            val party = selectedParty!!
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(ShopsLedgerDatePreset.values()) { preset ->
                                            val isSelected = datePreset == preset
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    datePreset = preset
                                                    if (preset == ShopsLedgerDatePreset.CUSTOM && customStartMillis == null && customEndMillis == null) {
                                                        val now = System.currentTimeMillis()
                                                        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -7) }
                                                        customStartMillis = normalizeDayStart(cal.timeInMillis)
                                                        customEndMillis = normalizeDayEnd(now)
                                                    }
                                                },
                                                leadingIcon = if (preset == ShopsLedgerDatePreset.CUSTOM) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Default.DateRange,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                } else null,
                                                label = {
                                                    Text(
                                                        text = preset.label,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1
                                                    )
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("shops_ledger_date_${preset.name.lowercase()}")
                                            )
                                        }
                                    }

                                    if (datePreset == ShopsLedgerDatePreset.CUSTOM) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = { openRangeDatePicker(isStart = true) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("shops_ledger_from_date_button")
                                            ) {
                                                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "From: ${customStartMillis?.let { shortDateFmt.format(Date(it)) } ?: "Start"}",
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { openRangeDatePicker(isStart = false) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("shops_ledger_to_date_button")
                                            ) {
                                                Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "To: ${customEndMillis?.let { shortDateFmt.format(Date(it)) } ?: "Today"}",
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    datePreset = ShopsLedgerDatePreset.ALL
                                                    customStartMillis = null
                                                    customEndMillis = null
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("shops_ledger_clear_date_button")
                                            ) {
                                                Icon(Icons.Default.Clear, contentDescription = "Reset Date Filter", tint = TeaRed)
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = TeaGreenPrimary),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    party.name,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${party.phone.ifBlank { "No phone" }} • ${party.address.ifBlank { "No address" }}",
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    if (party.currentBalance >= 0) "Balance Due" else "Payable",
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                                    fontSize = 11.sp
                                                )
                                                Text(
                                                    currencyFormat.format(kotlin.math.abs(party.currentBalance)),
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 18.sp
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            LedgerMetric(
                                                if (datePreset == ShopsLedgerDatePreset.ALL) "Opening" else "Opening / B/F",
                                                currencyFormat.format(periodOpeningBalance)
                                            )
                                            LedgerMetric(
                                                if (datePreset == ShopsLedgerDatePreset.ALL) "Sales" else "Period Sales",
                                                currencyFormat.format(totalSales)
                                            )
                                            LedgerMetric(
                                                if (datePreset == ShopsLedgerDatePreset.ALL) "Received" else "Period Rec.",
                                                currencyFormat.format(totalRecovered)
                                            )
                                            if (totalPurchases > 0) {
                                                LedgerMetric("Purchase", currencyFormat.format(totalPurchases))
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = { exportShopsLedgerPdf(openPreview = false) },
                                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier
                                                .weight(1.25f)
                                                .height(48.dp)
                                                .testTag("shops_ledger_export_pdf_button")
                                        ) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Export PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { exportShopsLedgerPdf(openPreview = true) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("shops_ledger_view_pdf_card_button")
                                        ) {
                                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("View", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { exportShopsLedgerPdf(shareInstead = true) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("shops_ledger_share_pdf_card_button")
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Share PDF", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Transactions History (${partyTransactions.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (datePreset != ShopsLedgerDatePreset.ALL) {
                                        Text(
                                            text = activePeriodLabel,
                                            fontSize = 11.sp,
                                            color = TeaGreenPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            if (partyTransactions.isEmpty()) {
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (datePreset == ShopsLedgerDatePreset.ALL) {
                                                "No bills or recovery entries recorded for ${party.name} yet."
                                            } else {
                                                "No transactions for ${party.name} in $activePeriodLabel."
                                            },
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            } else {
                                items(partyTransactions, key = { it.id.ifBlank { "${it.invoiceNo}_${it.date}" } }) { tx ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        shape = MaterialTheme.shapes.medium,
                                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    val badgeColor = when (tx.type) {
                                                        "SALE" -> TeaGreen
                                                        "PURCHASE" -> TeaRed
                                                        else -> TeaGold
                                                    }
                                                    Surface(
                                                        color = badgeColor.copy(alpha = 0.15f),
                                                        shape = MaterialTheme.shapes.extraSmall
                                                    ) {
                                                        Text(
                                                            text = when (tx.type) {
                                                                "SALE" -> "SALE BILL"
                                                                "PURCHASE" -> "PURCHASE"
                                                                "PAYMENT_IN" -> "RECOVERY"
                                                                "PAYMENT_OUT" -> "CASH OUT"
                                                                else -> tx.type
                                                            },
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = badgeColor,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        "#${tx.invoiceNo.ifBlank { "N/A" }}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    DateFormat.format("dd MMM yyyy, hh:mm a", tx.date).toString(),
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                )
                                                val details = tx.items.joinToString(", ") {
                                                    "${it.itemName} (${it.ctns}C/${it.pkts}P/${it.kgs}KG)"
                                                }.ifBlank { tx.notes }
                                                if (details.isNotBlank()) {
                                                    Text(
                                                        details,
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    currencyFormat.format(tx.totalAmount),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp
                                                )
                                                if (tx.type == "SALE" || tx.type == "PURCHASE") {
                                                    val due = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                                                    Text(
                                                        text = if (due <= 0.01) "Paid" else "Due: ${currencyFormat.format(due)}",
                                                        fontSize = 11.sp,
                                                        color = if (due <= 0.01) TeaGreen else TeaRed
                                                    )
                                                } else {
                                                    Text(
                                                        text = "Settled",
                                                        fontSize = 11.sp,
                                                        color = TeaGreen
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val party = selectedParty ?: return@Button
                                val currentProfile = DistributionProfileManager(context).getProfile()
                                WhatsAppShareHelper.sharePartyLedgerToWhatsApp(
                                    context = context,
                                    profile = currentProfile,
                                    party = party,
                                    allParties = parties,
                                    transactions = partyTransactions,
                                    periodLabel = activePeriodLabel,
                                    openingBalanceOverride = periodOpeningBalance
                                )
                            },
                            enabled = selectedParty != null,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(48.dp)
                                .testTag("party_ledger_whatsapp_bottom_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onRecordRecovery()
                            },
                            enabled = selectedParty != null,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Recovery", fontSize = 12.sp, maxLines = 1)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(0.8f)
                                .height(48.dp)
                        ) {
                            Text("Close", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f),
            fontSize = 10.sp
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}
