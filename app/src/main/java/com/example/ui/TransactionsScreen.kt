package com.example.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DistributionProfileManager
import com.example.data.Party
import com.example.data.TeaItem
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.InvoicePdfGenerator
import com.example.util.WhatsAppShareHelper
import com.example.util.createRsNumberFormat
import com.example.util.formatRs
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    transactions: List<TransactionRecord>,
    parties: List<Party>,
    teaItems: List<TeaItem>,
    openAddDialogInitially: Boolean = false,
    onConsumeOpenAddDialog: () -> Unit = {},
    onAddTransaction: (TransactionRecord, (Boolean) -> Unit) -> Unit,
    onUpdateTransaction: (TransactionRecord, TransactionRecord, (Boolean) -> Unit) -> Unit = { _, newTx, cb -> onAddTransaction(newTx, cb) },
    onDeleteTransaction: (TransactionRecord) -> Unit = {}
) {
    val context = LocalContext.current
    val currencyFormat = remember { createRsNumberFormat() }
    var showInvoiceEditor by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var selectedTxForDetails by remember { mutableStateOf<TransactionRecord?>(null) }
    var filterType by remember { mutableStateOf("ALL") } // ALL, SALE, PURCHASE, PAYMENT
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(openAddDialogInitially) {
        if (openAddDialogInitially) {
            showInvoiceEditor = true
            onConsumeOpenAddDialog()
        }
    }

    val filteredTransactions = remember(transactions, filterType, searchQuery) {
        transactions.filter { tx ->
            val matchesType = when (filterType) {
                "ALL" -> true
                "SALE" -> tx.type == "SALE"
                else -> tx.type.contains(filterType, ignoreCase = true)
            }
            val matchesQuery = searchQuery.isBlank() ||
                tx.partyName.contains(searchQuery, ignoreCase = true) ||
                tx.invoiceNo.contains(searchQuery, ignoreCase = true) ||
                tx.items.any { it.itemName.contains(searchQuery, ignoreCase = true) }
            matchesType && matchesQuery
        }
    }

    val totalSales = remember(transactions) {
        transactions.filter { it.type == "SALE" }.sumOf { it.totalAmount }
    }
    val totalPendingDue = remember(transactions) {
        transactions.filter { it.type == "SALE" }.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0.0) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bill & Invoice", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showSummaryDialog = true }) {
                        Icon(
                            Icons.Default.Assessment,
                            contentDescription = "Daily Ledger Summary",
                            tint = TeaGreenPrimary
                        )
                    }
                    FilledTonalButton(
                        onClick = { showInvoiceEditor = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TeaGreenPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("top_add_bill_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Invoice",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Invoice", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showInvoiceEditor = true },
                icon = { Icon(Icons.Default.ReceiptLong, contentDescription = "New Invoice") },
                text = { Text("New Invoice", fontWeight = FontWeight.SemiBold) },
                containerColor = TeaGreenPrimary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_bill")
            )
        },
        containerColor = Color.Transparent
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick Overview Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 1.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Total Bills",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Text("${transactions.size}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 1.dp,
                    modifier = Modifier.weight(1.3f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Total Sales",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Text(
                            formatRs(totalSales),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TeaGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 1.dp,
                    modifier = Modifier.weight(1.3f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Pending Due",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Text(
                            formatRs(totalPendingDue),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TeaRed,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by invoice #, party, or tea item...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                ),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                singleLine = true
            )

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = filterType == "ALL", onClick = { filterType = "ALL" }, label = { Text("All") })
                FilterChip(selected = filterType == "SALE", onClick = { filterType = "SALE" }, label = { Text("Sales") })
                FilterChip(selected = filterType == "SALE_RETURN", onClick = { filterType = "SALE_RETURN" }, label = { Text("Return") })
                FilterChip(selected = filterType == "PURCHASE", onClick = { filterType = "PURCHASE" }, label = { Text("Purchase") })
                FilterChip(selected = filterType == "PAYMENT", onClick = { filterType = "PAYMENT" }, label = { Text("Payment") })
            }

            if (filteredTransactions.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = TeaGreenPrimary.copy(alpha = 0.4f),
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (transactions.isEmpty()) {
                                "No bills or invoices yet.\nCreate your first wholesale invoice now!"
                            } else {
                                "No matching bills found."
                            },
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                            fontSize = 14.sp
                        )
                        Button(
                            onClick = { showInvoiceEditor = true },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            modifier = Modifier.testTag("empty_add_bill_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("New Invoice")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredTransactions, key = { it.id.ifBlank { "${it.invoiceNo}_${it.date}" } }) { tx ->
                        val matchedParty = parties.firstOrNull {
                            (tx.partyId.isNotBlank() && it.id == tx.partyId) ||
                                it.name.equals(tx.partyName, ignoreCase = true)
                        }
                        TransactionItemCard(
                            tx = tx,
                            onWhatsAppClick = {
                                val profile = DistributionProfileManager(context).getProfile()
                                WhatsAppShareHelper.shareInvoiceToWhatsApp(
                                    context = context,
                                    tx = tx,
                                    profile = profile,
                                    partyPhone = matchedParty?.phone ?: "",
                                    partyAddress = matchedParty?.address ?: ""
                                )
                            },
                            onClick = { selectedTxForDetails = tx }
                        )
                    }
                }
            }
        }
    }

    if (showInvoiceEditor) {
        val currentEdit = editingTx
        PictureStyleInvoiceEditor(
            parties = parties,
            teaItems = teaItems,
            nextInvoiceNumber = "${transactions.size + 1}",
            editingTx = currentEdit,
            onDismiss = {
                showInvoiceEditor = false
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
                        showInvoiceEditor = false
                        editingTx = null
                        selectedTxForDetails = tx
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

    if (selectedTxForDetails != null) {
        val currentTx = selectedTxForDetails!!
        val matchedParty = parties.firstOrNull {
            (currentTx.partyId.isNotBlank() && it.id == currentTx.partyId) ||
                it.name.equals(currentTx.partyName, ignoreCase = true)
        }
        WholesaleInvoiceDialog(
            tx = currentTx,
            party = matchedParty,
            onEdit = if (currentTx.type == "SALE" || currentTx.type == "PURCHASE" || currentTx.type == "SALE_RETURN") {
                {
                    selectedTxForDetails = null
                    editingTx = currentTx
                    showInvoiceEditor = true
                }
            } else null,
            onDelete = {
                selectedTxForDetails = null
                onDeleteTransaction(currentTx)
            },
            onDismiss = { selectedTxForDetails = null }
        )
    }

    if (showSummaryDialog) {
        DailyLedgerSummaryDialog(
            transactions = transactions,
            currencyFormat = currencyFormat,
            onDismiss = { showSummaryDialog = false }
        )
    }
}

@Composable
fun TransactionItemCard(
    tx: TransactionRecord,
    onWhatsAppClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = when (tx.type) {
                            "SALE" -> TeaGreen.copy(alpha = 0.15f)
                            "SALE_RETURN" -> Color(0xFFB45309).copy(alpha = 0.15f)
                            "PURCHASE" -> TeaRed.copy(alpha = 0.15f)
                            else -> TeaGold.copy(alpha = 0.15f)
                        },
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = when (tx.type) {
                                "SALE" -> "SALE BILL"
                                "SALE_RETURN" -> "SALE RETURN"
                                "PURCHASE" -> "PURCHASE"
                                "PAYMENT_IN" -> "CASH IN"
                                "PAYMENT_OUT" -> "CASH OUT"
                                else -> tx.type
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (tx.type) {
                                "SALE" -> TeaGreen
                                "SALE_RETURN" -> Color(0xFFB45309)
                                "PURCHASE" -> TeaRed
                                else -> TeaGold
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "#${tx.invoiceNo.ifBlank { "N/A" }}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tx.partyName.ifBlank { "Cash / Walk-in Party" },
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                val summary = tx.items.joinToString(", ") {
                    val qtyParts = buildList {
                        if (it.ctns > 0) add("${it.ctns}C")
                        if (it.pkts > 0) add("${it.pkts}P")
                        if (it.bdls > 0) add("${it.bdls}B")
                        if (it.kgs > 0) add("${formatBillWeight(it.kgs)}KG")
                    }.joinToString("/")
                    "${it.itemName} ($qtyParts)"
                }
                Text(
                    text = summary.ifBlank {
                        tx.notes.ifBlank {
                            android.text.format.DateFormat.format("dd MMM yyyy", tx.date).toString()
                        }
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (onWhatsAppClick != null && (tx.type == "SALE" || tx.type == "SALE_RETURN" || tx.type == "PURCHASE")) {
                    IconButton(
                        onClick = onWhatsAppClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send on WhatsApp",
                            tint = TeaWhatsApp,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = formatRs(tx.totalAmount), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    val due = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                    Text(
                        text = if (due <= 0.01) "Paid" else "Due: ${formatRs(due)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (due <= 0.01) TeaGreen else TeaRed
                    )
                }
            }
        }
    }
}

private fun formatBillWeight(value: Double): String {
    return if (value % 1.0 == 0.0) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
