package com.example.ui

import android.content.Intent
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

    var selectedParty by remember { mutableStateOf(parties.firstOrNull()) }
    var partyExpanded by remember { mutableStateOf(false) }

    val partyTransactions = remember(selectedParty, transactions) {
        val party = selectedParty ?: return@remember emptyList()
        transactions.filter { tx ->
            (party.id.isNotBlank() && tx.partyId == party.id) ||
                tx.partyName.equals(party.name, ignoreCase = true)
        }.sortedByDescending { it.date }
    }

    val totalSales = remember(partyTransactions) {
        partyTransactions.filter { it.type == "SALE" }.sumOf { it.totalAmount }
    }
    val totalPurchases = remember(partyTransactions) {
        partyTransactions.filter { it.type == "PURCHASE" }.sumOf { it.totalAmount }
    }
    val totalRecovered = remember(partyTransactions) {
        partyTransactions.filter { it.type == "PAYMENT_IN" }.sumOf { it.paidAmount } +
            partyTransactions.filter { it.type == "SALE" }.sumOf { it.paidAmount }
    }

    fun sharePartyStatement() {
        val party = selectedParty ?: return
        val sb = StringBuilder()
        sb.append("*${profile.name} - PARTY LEDGER STATEMENT*\n")
        if (profile.address.isNotBlank() || profile.city.isNotBlank()) {
            sb.append("${profile.address}, ${profile.city}\n")
        }
        val mobiles = listOf(profile.mobile1, profile.mobile2).filter { it.isNotBlank() }.joinToString(" / ")
        if (mobiles.isNotBlank()) sb.append("Tel: $mobiles\n")
        sb.append("\nParty: ${party.name}\n")
        if (party.phone.isNotBlank()) sb.append("Phone: ${party.phone}\n")
        if (party.address.isNotBlank()) sb.append("Address: ${party.address}\n")
        sb.append("Opening Balance: ${currencyFormat.format(party.openingBalance)}\n")
        sb.append("Total Sales Billed: ${currencyFormat.format(totalSales)}\n")
        sb.append("Total Cash Received: ${currencyFormat.format(totalRecovered)}\n")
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
            putExtra(Intent.EXTRA_SUBJECT, "Party Ledger - ${party.name}")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Party Ledger"))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Column {
                            Text("Party Ledger (Khata)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                "Party-wise bills, recovery & balance",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Party Ledger")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val party = selectedParty ?: return@IconButton
                                val profile = DistributionProfileManager(context).getProfile()
                                val file = ReportPdfGenerator.generatePartyLedgerPdf(
                                    context = context,
                                    profile = profile,
                                    party = party,
                                    allParties = parties,
                                    transactions = partyTransactions
                                )
                                ReportPdfGenerator.openPdfPreview(context, file)
                            },
                            enabled = selectedParty != null,
                            modifier = Modifier.testTag("party_ledger_view_pdf_button")
                        ) {
                            Icon(
                                Icons.Default.Visibility,
                                contentDescription = "View Ledger PDF",
                                tint = TeaGreenPrimary
                            )
                        }
                        IconButton(
                            onClick = {
                                val party = selectedParty ?: return@IconButton
                                val profile = DistributionProfileManager(context).getProfile()
                                val file = ReportPdfGenerator.generatePartyLedgerPdf(
                                    context = context,
                                    profile = profile,
                                    party = party,
                                    allParties = parties,
                                    transactions = partyTransactions
                                )
                                val saved = ReportPdfGenerator.savePdfToDownloads(
                                    context,
                                    file,
                                    "Party_Ledger_${party.name.replace(" ", "_")}.pdf"
                                )
                                Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
                            },
                            enabled = selectedParty != null,
                            modifier = Modifier.testTag("party_ledger_download_pdf_button")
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
                                    transactions = partyTransactions
                                )
                            },
                            enabled = selectedParty != null,
                            modifier = Modifier.testTag("party_ledger_whatsapp_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Ledger on WhatsApp",
                                tint = TeaWhatsApp
                            )
                        }
                        IconButton(
                            onClick = { sharePartyStatement() },
                            enabled = selectedParty != null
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
                            ExposedDropdownMenuBox(
                                expanded = partyExpanded,
                                onExpandedChange = { partyExpanded = it },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = selectedParty?.let { "${it.name} (${it.partyType})" } ?: "",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Select Party") },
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
                                    parties.forEach { party ->
                                        DropdownMenuItem(
                                            text = {
                                                Text("${party.name} — ${currencyFormat.format(party.currentBalance)}")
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

                        if (selectedParty != null) {
                            val party = selectedParty!!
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
                                            LedgerMetric("Opening", currencyFormat.format(party.openingBalance))
                                            LedgerMetric("Sales", currencyFormat.format(totalSales))
                                            LedgerMetric("Received", currencyFormat.format(totalRecovered))
                                            if (totalPurchases > 0) {
                                                LedgerMetric("Purchase", currencyFormat.format(totalPurchases))
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Text(
                                    "Transactions History (${partyTransactions.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (partyTransactions.isEmpty()) {
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "No bills or recovery entries recorded for ${party.name} yet.",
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
                                    transactions = partyTransactions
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
