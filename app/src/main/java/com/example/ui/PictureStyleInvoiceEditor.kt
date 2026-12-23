package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DistributionProfileManager
import com.example.data.Party
import com.example.data.TeaItem
import com.example.data.TransactionItem
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.*
import java.util.Locale
import java.util.UUID

private class EditableInvoiceRow(
    val key: String = UUID.randomUUID().toString(),
    item: TeaItem? = null,
    name: String = "",
    ctn: String = "1",
    pkt: String = "",
    ctnRate: String = "",
    pktRate: String = "",
    discount: String = "",
    ctnWt: Double = 0.0,
    pktWt: Double = 0.0,
    pktsPerCtn: Int = 0,
    explicitTotalKgs: Double = 0.0
) {
    var linkedItem by mutableStateOf(item)
    var itemName by mutableStateOf(name)
    var ctnStr by mutableStateOf(ctn)
    var pktStr by mutableStateOf(pkt)
    var ctnRateStr by mutableStateOf(ctnRate)
    var pktRateStr by mutableStateOf(pktRate)
    var discountStr by mutableStateOf(discount)
    var ctnWeightKg by mutableDoubleStateOf(ctnWt)
    var pktWeightKg by mutableDoubleStateOf(pktWt)
    var pktsPerCtn by mutableIntStateOf(pktsPerCtn)
    var customTotalKgs by mutableDoubleStateOf(explicitTotalKgs)

    val ctnQty: Double get() = ctnStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val pktQty: Double get() = pktStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val effectiveCtnWt: Double
        get() = if (ctnWeightKg > 0.0) ctnWeightKg else (linkedItem?.ctnWeightKg ?: 0.0)

    val effectivePktWt: Double
        get() = when {
            effectiveCtnWt > 0.0 && pktsPerCtn > 0 -> effectiveCtnWt / pktsPerCtn
            pktWeightKg > 0.0 -> pktWeightKg
            else -> linkedItem?.pktWeightKg ?: 0.0
        }

    val ctnKgs: Double get() = ctnQty * effectiveCtnWt
    val pktKgs: Double get() = pktQty * effectivePktWt
    val mergedKgs: Double
        get() = if (ctnQty > 0.0 || pktQty > 0.0) ctnKgs + pktKgs else customTotalKgs

    val ctnRate: Double get() = ctnRateStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val pktRate: Double get() = pktRateStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val gross: Double get() = (ctnQty * ctnRate) + (pktQty * pktRate)
    val discountRs: Double get() = (discountStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0).coerceAtMost(gross)
    val discountPercent: Double get() = if (gross > 0.0 && discountRs > 0.0) (discountRs / gross) * 100.0 else 0.0
    val amount: Double get() = (gross - discountRs).coerceAtLeast(0.0)

    val isPktOnlyMode: Boolean get() = ctnQty == 0.0 && pktQty > 0.0

    val displayUnitPrice: Double
        get() = if (isPktOnlyMode) pktRate else ctnRate

    val activeUnitPriceStr: String
        get() = if (isPktOnlyMode) pktRateStr else ctnRateStr

    val finalRate: Double
        get() = when {
            ctnQty > 0.0 && pktQty == 0.0 -> amount / ctnQty
            pktQty > 0.0 && ctnQty == 0.0 -> amount / pktQty
            ctnQty > 0.0 && pktQty > 0.0 && pktsPerCtn > 0 -> amount / (ctnQty + (pktQty / pktsPerCtn))
            (ctnQty + pktQty) > 0.0 -> amount / (ctnQty + pktQty)
            else -> displayUnitPrice
        }

    val isActive: Boolean get() = itemName.isNotBlank() && (ctnQty > 0.0 || pktQty > 0.0 || ctnRate > 0.0 || pktRate > 0.0)
}

private fun defaultRatesFor(item: TeaItem, txType: String): Pair<Double, Double> {
    val isPurchase = txType == "PURCHASE"
    val savedCtn = if (isPurchase) item.purchaseCtnRate else item.saleCtnRate
    val savedPkt = if (isPurchase) item.purchasePktRate else item.salePktRate
    val pktRate = when {
        savedPkt > 0.0 -> savedPkt
        savedCtn > 0.0 && item.pktsPerCtn > 0 -> savedCtn / item.pktsPerCtn
        item.pktWeightKg > 0.0 && item.pricePerKg > 0.0 -> item.pktWeightKg * item.pricePerKg
        else -> 0.0
    }
    val ctnRate = when {
        savedCtn > 0.0 -> savedCtn
        pktRate > 0.0 && item.pktsPerCtn > 0 -> pktRate * item.pktsPerCtn
        item.ctnWeightKg > 0.0 && item.pricePerKg > 0.0 -> item.ctnWeightKg * item.pricePerKg
        else -> 0.0
    }
    return ctnRate to pktRate
}

private fun formatEditableNumber(value: Double): String {
    if (value <= 0.0) return ""
    return if (value % 1.0 == 0.0) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

/**
 * Redesigned New Bill Editor with lush Emerald Green background + watermarked Travel Khata logo,
 * and structured wholesale bill-table layout featuring explicit CTN | PKT | KGS columns before Unit Price.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PictureStyleInvoiceEditor(
    parties: List<Party>,
    teaItems: List<TeaItem>,
    nextInvoiceNumber: String,
    initialType: String = "SALE",
    editingTx: TransactionRecord? = null,
    onDismiss: () -> Unit,
    onSave: (TransactionRecord, Boolean, (Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val profile = remember(context) { DistributionProfileManager(context).getProfile() }

    val sortedTeaItems = remember(teaItems) {
        teaItems.sortedWith(
            compareBy<TeaItem> { if (it.serialNo > 0) 0 else 1 }
                .thenBy { it.serialNo }
                .thenBy { it.name.lowercase() }
        )
    }

    val txType = remember(editingTx, initialType) {
        when {
            editingTx?.type == "SALE_RETURN" -> "SALE_RETURN"
            initialType == "SALE_RETURN" -> "SALE_RETURN"
            else -> "SALE"
        }
    }
    var invoiceNo by remember { mutableStateOf(editingTx?.invoiceNo?.ifBlank { nextInvoiceNumber } ?: nextInvoiceNumber) }
    var invoiceDate by remember { mutableStateOf(editingTx?.date ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    var selectedParty by remember {
        mutableStateOf(
            editingTx?.let { tx ->
                parties.firstOrNull {
                    (tx.partyId.isNotBlank() && it.id == tx.partyId) ||
                        it.name.equals(tx.partyName, ignoreCase = true)
                }
            }
        )
    }
    var partyNameInput by remember { mutableStateOf(editingTx?.partyName ?: "") }
    var partyDropdownExpanded by remember { mutableStateOf(false) }

    val rows = remember {
        mutableStateListOf<EditableInvoiceRow>().apply {
            if (editingTx != null && editingTx.items.isNotEmpty()) {
                editingTx.items.forEach { ti ->
                    val matched = teaItems.firstOrNull {
                        (ti.itemId.isNotBlank() && it.id == ti.itemId) ||
                            it.name.equals(ti.itemName, ignoreCase = true)
                    }
                    val c = ti.resolvedCtns()
                    val p = ti.resolvedPkts()
                    val pktsInCtn = matched?.pktsPerCtn ?: 0
                    val defaultPair = matched?.let { defaultRatesFor(it, editingTx.type) } ?: (0.0 to 0.0)
                    val unitPrice = ti.resolvedUnitPrice()

                    val initialCtnRate = when {
                        c > 0.0 && p == 0.0 && unitPrice > 0.0 -> unitPrice
                        c > 0.0 && defaultPair.first > 0.0 -> defaultPair.first
                        defaultPair.first > 0.0 -> defaultPair.first
                        else -> unitPrice
                    }
                    val initialPktRate = when {
                        p > 0.0 && c == 0.0 && unitPrice > 0.0 -> unitPrice
                        p > 0.0 && defaultPair.second > 0.0 -> defaultPair.second
                        pktsInCtn > 0 && initialCtnRate > 0.0 -> initialCtnRate / pktsInCtn
                        defaultPair.second > 0.0 -> defaultPair.second
                        else -> 0.0
                    }

                    add(
                        EditableInvoiceRow(
                            item = matched,
                            name = ti.itemName,
                            ctn = formatEditableNumber(c),
                            pkt = formatEditableNumber(p),
                            ctnRate = formatEditableNumber(initialCtnRate),
                            pktRate = formatEditableNumber(initialPktRate),
                            discount = formatEditableNumber(ti.itemDiscountRs),
                            ctnWt = matched?.ctnWeightKg ?: if (ti.ctns > 0 && ti.ctnKgs > 0) ti.ctnKgs / ti.ctns else 0.0,
                            pktWt = matched?.pktWeightKg ?: if (ti.pkts > 0 && ti.pktKgs > 0) ti.pktKgs / ti.pkts else 0.0,
                            pktsPerCtn = pktsInCtn,
                            explicitTotalKgs = ti.resolvedMergedKgs()
                        )
                    )
                }
            } else {
                add(EditableInvoiceRow())
            }
        }
    }

    var billDiscountStr by remember { mutableStateOf(formatEditableNumber(editingTx?.discountAmount ?: 0.0)) }
    var billTaxStr by remember { mutableStateOf(formatEditableNumber(editingTx?.taxAmount ?: 0.0)) }
    var receivedStr by remember { mutableStateOf(formatEditableNumber(editingTx?.paidAmount ?: 0.0)) }
    var notesInput by remember { mutableStateOf(editingTx?.notes ?: "") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var fillRowIndex by remember { mutableStateOf<Int?>(null) }
    var showFillHeaderDialog by remember { mutableStateOf(false) }
    var previewDraftTx by remember { mutableStateOf<TransactionRecord?>(null) }

    // Live calculations
    val activeRows = rows.filter { it.isActive }
    val totalCtns = activeRows.sumOf { it.ctnQty }
    val totalPkts = activeRows.sumOf { it.pktQty }
    val totalMergedKgs = activeRows.sumOf { it.mergedKgs }
    val totalItemDiscount = activeRows.sumOf { it.discountRs }
    val subTotal = activeRows.sumOf { it.amount }
    val billDiscount = billDiscountStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val billTax = billTaxStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val netTotal = (subTotal - billDiscount + billTax).coerceAtLeast(0.0)
    val received = receivedStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val billBalance = (netTotal - received).coerceAtLeast(0.0)
    val prevBalance = if (editingTx != null && editingTx.partyId == (selectedParty?.id ?: "")) {
        editingTx.previousBalance
    } else {
        selectedParty?.currentBalance ?: 0.0
    }
    val currBalance = if (txType == "SALE_RETURN") prevBalance - billBalance else prevBalance + billBalance
    val totalSaved = totalItemDiscount + billDiscount
    val wordsText = amountInWords(netTotal)

    val topBarBrush = if (txType == "SALE_RETURN") {
        Brush.horizontalGradient(listOf(Color(0xFF78350F), Color(0xFFB45309)))
    } else {
        Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary))
    }

    val greenBackdropBrush = Brush.verticalGradient(
        listOf(
            TeaGreenDark,
            TeaGreenPrimary,
            Color(0xFF1E5E42),
            TeaGreenDark
        )
    )

    fun buildDraftRecord(itemsToInclude: List<EditableInvoiceRow>): TransactionRecord {
        val finalPartyName = partyNameInput.trim().ifBlank { "Walk-in Customer" }
        val finalInvoiceNo = invoiceNo.trim().ifBlank { nextInvoiceNumber }
        val txItems = itemsToInclude.map { row ->
            val linked = row.linkedItem
            val cCount = row.ctnQty.toInt()
            val pCount = row.pktQty.toInt()
            val cKgs = row.ctnKgs
            val pKgs = row.pktKgs
            val totalKgs = row.mergedKgs
            val ratePerKg = if (totalKgs > 0.0) row.amount / totalKgs else 0.0
            val savedUnit = when {
                row.ctnQty > 0.0 && row.pktQty > 0.0 -> "Ctn+Pkt"
                row.pktQty > 0.0 -> "Pkt"
                else -> "Ctn"
            }
            val savedQty = if (row.ctnQty > 0.0) row.ctnQty else row.pktQty
            val savedPrice = if (row.ctnQty > 0.0) row.ctnRate else row.pktRate

            TransactionItem(
                itemId = linked?.id ?: "",
                itemName = row.itemName.trim(),
                ctns = cCount,
                pkts = pCount,
                bdls = 0,
                ctnKgs = cKgs,
                pktKgs = pKgs,
                bdlKgs = 0.0,
                kgs = totalKgs,
                ratePerKg = ratePerKg,
                unit = savedUnit,
                quantity = savedQty,
                unitPrice = savedPrice,
                itemDiscountRs = row.discountRs,
                itemDiscountPercent = row.discountPercent,
                finalRate = row.finalRate,
                amount = row.amount
            )
        }

        return TransactionRecord(
            id = editingTx?.id ?: UUID.randomUUID().toString(),
            partyId = selectedParty?.id ?: "",
            partyName = finalPartyName,
            type = txType,
            invoiceNo = finalInvoiceNo,
            items = txItems,
            subtotal = subTotal,
            discountAmount = billDiscount,
            taxAmount = billTax,
            totalAmount = netTotal,
            paidAmount = received,
            previousBalance = prevBalance,
            currentBalance = currBalance,
            notes = notesInput.trim(),
            date = invoiceDate
        )
    }

    fun openLivePreview() {
        val itemsToPreview = rows.filter { it.isActive }
        if (itemsToPreview.isEmpty()) {
            errorMessage = "Please select or add at least 1 item to view the bill."
            return
        }
        errorMessage = null
        previewDraftTx = buildDraftRecord(itemsToPreview)
    }

    fun saveInvoice(openPdf: Boolean, sendWhatsApp: Boolean = false) {
        if (isSaving) return
        val itemsToSave = rows.filter { it.isActive }
        if (itemsToSave.isEmpty()) {
            errorMessage = "Please select an item and enter quantity/rate before saving."
            return
        }
        val record = buildDraftRecord(itemsToSave)
        errorMessage = null
        isSaving = true
        onSave(record, openPdf) { success ->
            isSaving = false
            if (!success) {
                errorMessage = "Could not save bill. Please try again."
            } else if (sendWhatsApp) {
                WhatsAppShareHelper.shareInvoiceToWhatsApp(
                    context = context,
                    tx = record,
                    profile = profile,
                    partyPhone = selectedParty?.phone ?: "",
                    partyAddress = selectedParty?.address ?: ""
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.98f)
                .fillMaxHeight(0.96f),
            shape = RoundedCornerShape(20.dp),
            color = TeaGreenDark,
            border = BorderStroke(1.5.dp, TeaGold.copy(alpha = 0.7f)),
            tonalElevation = 8.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(greenBackdropBrush)
            ) {
                // Travel Khata Logo watermarked softly on the green background
                Image(
                    painter = painterResource(id = R.drawable.bg_bill_logo),
                    contentDescription = "Travel Khata Logo Background",
                    contentScale = ContentScale.Fit,
                    alpha = 0.14f,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(topBarBrush)
                            .padding(horizontal = 6.dp, vertical = 7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("close_invoice_editor_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.4.dp, TeaGold),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.bg_bill_logo),
                                        contentDescription = "Travel Khata Logo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    val titlePrefix = when {
                                        editingTx != null -> "Edit Bill"
                                        txType == "SALE_RETURN" -> "Sale Return"
                                        else -> "New Bill"
                                    }
                                    Text(
                                        text = "$titlePrefix #${invoiceNo.ifBlank { "-" }}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.5.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = profile.name.ifBlank { "Travel Khata" },
                                        fontSize = 11.sp,
                                        color = TeaGold,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            FilledTonalIconButton(
                                onClick = { showFillHeaderDialog = true },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = TeaGold
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("fill_bill_details_button")
                            ) {
                                Icon(Icons.Default.EditNote, contentDescription = "Bill Details", tint = TeaGold)
                            }
                        }
                    }

                    // Gold hairline rule
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(TeaGold)
                    )

                    // Error Banner
                    if (errorMessage != null) {
                        Surface(
                            color = TeaRed,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text(errorMessage!!, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Scrollable Bill Sheet Body on Lush Green Background
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 9.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        // SECTION 1: Party & Bill Details Sheet Card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f)),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.65f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GreenCellInput(
                                        label = "Bill #",
                                        value = invoiceNo,
                                        placeholder = "001",
                                        onValueChange = { invoiceNo = it },
                                        accentColor = TeaGreenPrimary,
                                        keyboardType = KeyboardType.Text,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier.weight(0.85f),
                                        testTag = "invoice_number_input"
                                    )
                                    Surface(
                                        onClick = { showDatePicker = true },
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFE9F5EE),
                                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .weight(1.15f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Date", fontSize = 9.5.sp, color = TeaGreenPrimary, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = formatInvoiceDate(invoiceDate),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TeaGreenDark
                                                )
                                            }
                                            Icon(
                                                Icons.Default.CalendarToday,
                                                contentDescription = "Change Date",
                                                tint = TeaGreenPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                // Party Selector + Cash pill
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFFE9F5EE),
                                            border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.35f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(start = 10.dp, end = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Storefront,
                                                    contentDescription = null,
                                                    tint = TeaGreenPrimary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Party / Customer",
                                                        fontSize = 9.sp,
                                                        color = TeaGreenPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Box(modifier = Modifier.fillMaxWidth()) {
                                                        if (partyNameInput.isEmpty()) {
                                                            Text(
                                                                text = "Select or type party...",
                                                                fontSize = 12.sp,
                                                                color = Color(0xFF6B8074)
                                                            )
                                                        }
                                                        BasicTextField(
                                                            value = partyNameInput,
                                                            onValueChange = { text ->
                                                                partyNameInput = text
                                                                selectedParty = parties.firstOrNull {
                                                                    it.name.equals(text.trim(), ignoreCase = true)
                                                                }
                                                            },
                                                            singleLine = true,
                                                            cursorBrush = SolidColor(TeaGreenPrimary),
                                                            textStyle = TextStyle(
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = TeaGreenDark
                                                            ),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("invoice_party_name_input")
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { partyDropdownExpanded = true },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Party", tint = TeaGreenDark)
                                                }
                                            }
                                        }

                                        DropdownMenu(
                                            expanded = partyDropdownExpanded,
                                            onDismissRequest = { partyDropdownExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Walk-in / Cash Customer", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                                onClick = {
                                                    selectedParty = null
                                                    partyNameInput = "Walk-in Customer"
                                                    partyDropdownExpanded = false
                                                }
                                            )
                                            parties.forEach { party ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Column {
                                                            Text(party.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                            val meta = listOf(party.town, party.phone).filter { it.isNotBlank() }.joinToString(" • ")
                                                            Text(
                                                                text = if (meta.isNotBlank()) "$meta | Bal: ${formatRs(party.currentBalance)}" else "Sabqa: ${formatRs(party.currentBalance)}",
                                                                fontSize = 10.5.sp,
                                                                color = Color(0xFF56665C)
                                                            )
                                                        }
                                                    },
                                                    onClick = {
                                                        selectedParty = party
                                                        partyNameInput = party.name
                                                        partyDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            selectedParty = null
                                            partyNameInput = "Walk-in Customer"
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = TeaGreen,
                                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.7f)),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 13.dp)
                                        ) {
                                            Text("Cash", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }

                                // Sabqa Baqaya Pill when party selected
                                selectedParty?.let { party ->
                                    Surface(
                                        color = if (prevBalance > 0) Color(0xFFFEF2F2) else Color(0xFFEAF6EE),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(0.9.dp, if (prevBalance > 0) TeaRed.copy(alpha = 0.35f) else TeaGreen.copy(alpha = 0.4f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 9.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val info = listOf(party.town, party.phone).filter { it.isNotBlank() }.joinToString(" • ")
                                            Text(
                                                text = info.ifBlank { "Party Ledger Active" },
                                                fontSize = 11.sp,
                                                color = Color(0xFF334155),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "Sabqa: ${formatRs(prevBalance)}",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (prevBalance > 0) TeaRed else TeaGreen
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 2: WHOLESALE BILL TABLE CARD
                        // Columns ordered explicitly: CTN | PKT | KGS | Unit Price | Disc | Amount
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.96f)),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.65f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Items Title Bar + Quick Add Item Button
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFE7F3EC))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = TeaGreenDark, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Bill Items (${activeRows.size})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = TeaGreenDark
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            val blankIdx = rows.indexOfFirst { it.itemName.isBlank() }
                                            if (blankIdx >= 0) {
                                                fillRowIndex = blankIdx
                                            } else {
                                                rows.add(EditableInvoiceRow())
                                                fillRowIndex = rows.lastIndex
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = TeaGreen),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.65f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("invoice_fill_item_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add Item", modifier = Modifier.size(16.dp), tint = TeaGold)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add Item", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }

                                // Dark Emerald Ruled Column Header Strip: CTN | PKT | KGS | Unit Price | Disc | Amount
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(TeaGreenDark)
                                        .height(30.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BillTableHeaderCell("CTN", Modifier.weight(0.13f), TextAlign.Center)
                                    BillTableVLine(Color.White.copy(alpha = 0.25f))
                                    BillTableHeaderCell("PKT", Modifier.weight(0.13f), TextAlign.Center)
                                    BillTableVLine(Color.White.copy(alpha = 0.25f))
                                    BillTableHeaderCell("KGS", Modifier.weight(0.15f), TextAlign.Center, color = TeaGold)
                                    BillTableVLine(Color.White.copy(alpha = 0.25f))
                                    BillTableHeaderCell("UNIT PRICE", Modifier.weight(0.21f), TextAlign.End)
                                    BillTableVLine(Color.White.copy(alpha = 0.25f))
                                    BillTableHeaderCell("DISC", Modifier.weight(0.16f), TextAlign.End)
                                    BillTableVLine(Color.White.copy(alpha = 0.25f))
                                    BillTableHeaderCell("AMOUNT", Modifier.weight(0.22f), TextAlign.End, color = TeaGold)
                                }

                                // Item Rows
                                rows.forEachIndexed { index, row ->
                                    key(row.key) {
                                        MarketRuledItemRow(
                                            index = index,
                                            row = row,
                                            txType = txType,
                                            teaItems = sortedTeaItems,
                                            canRemove = rows.size > 1,
                                            onOpenFill = { fillRowIndex = index },
                                            onRemove = { rows.removeAt(index) }
                                        )
                                        if (index < rows.lastIndex) {
                                            HorizontalDivider(color = TeaGreenPrimary.copy(alpha = 0.28f), thickness = 1.dp)
                                        }
                                    }
                                }

                                // Table Totals Footer Row (CTN | PKT | KGS | Add Row)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFE7F3EC))
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { rows.add(EditableInvoiceRow()) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.6f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White,
                                            contentColor = TeaGreenDark
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .height(48.dp)
                                            .testTag("invoice_add_row_button")
                                    ) {
                                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add Row", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Surface(
                                        color = TeaGreenDark,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CompactTopStat("CTN", formatNumberClean(totalCtns), Color.White)
                                            CompactTopStat("PKT", formatNumberClean(totalPkts), Color.White)
                                            CompactTopStat("KGS", "${formatNumberClean(totalMergedKgs)}kg", TeaGold)
                                        }
                                    }
                                }
                            }
                        }

                        // SECTION 3: Hisab Summary Card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.95f)),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.65f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Items Sub Total",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TeaGreenDark
                                        )
                                        Text(
                                            text = formatRs(subTotal),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = TeaGreenDark
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GreenCellInput(
                                            label = "Less / Disc (Rs)",
                                            value = billDiscountStr,
                                            placeholder = "0",
                                            onValueChange = { billDiscountStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            accentColor = TeaRed,
                                            modifier = Modifier.weight(1f)
                                        )
                                        GreenCellInput(
                                            label = "Freight / Tax (+ Rs)",
                                            value = billTaxStr,
                                            placeholder = "0",
                                            onValueChange = { billTaxStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            accentColor = TeaGreenPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                // Highlighted Emerald + Gold NET BILL TOTAL Strip
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(topBarBrush)
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "NET BILL TOTAL",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TeaGold,
                                                letterSpacing = 0.6.sp
                                            )
                                            Text(
                                                text = wordsText,
                                                fontSize = 10.sp,
                                                color = Color.White.copy(alpha = 0.90f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = formatRs(netTotal),
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GreenCellInput(
                                            label = if (txType == "SALE_RETURN") "Return Paid (Rs)" else "Cash Wasool (Rs)",
                                            value = receivedStr,
                                            placeholder = "0",
                                            onValueChange = { receivedStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            accentColor = TeaGreen,
                                            modifier = Modifier.weight(1f),
                                            testTag = "invoice_received_input"
                                        )
                                        Surface(
                                            onClick = { receivedStr = formatEditableNumber(netTotal) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = TeaGreen,
                                            border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.65f)),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            ) {
                                                Text("Full Paid", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        CompactBalanceMiniBox(
                                            label = "Bill Baqaya",
                                            value = if (billBalance <= 0.01 && netTotal > 0.0) "Paid" else formatRs(billBalance),
                                            bgColor = if (billBalance > 0.01) Color(0xFFFEF2F2) else Color(0xFFEAF6EE),
                                            borderColor = if (billBalance > 0.01) TeaRed.copy(alpha = 0.35f) else TeaGreen.copy(alpha = 0.4f),
                                            valueColor = if (billBalance > 0.01) TeaRed else TeaGreen,
                                            modifier = Modifier.weight(1f)
                                        )
                                        CompactBalanceMiniBox(
                                            label = "Sabqa Khata",
                                            value = formatRs(prevBalance),
                                            bgColor = Color(0xFFF1F6F3),
                                            borderColor = Color(0xFFC5D5CB),
                                            valueColor = Color(0xFF334155),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        CompactBalanceMiniBox(
                                            label = "Kul New Balance",
                                            value = formatRs(currBalance),
                                            bgColor = if (currBalance > 0.0) Color(0xFFFFF7ED) else Color(0xFFEAF6EE),
                                            borderColor = if (currBalance > 0.0) Color(0xFFD97706).copy(alpha = 0.45f) else TeaGreen.copy(alpha = 0.4f),
                                            valueColor = if (currBalance > 0.0) TeaRed else TeaGreenDark,
                                            modifier = Modifier.weight(1f)
                                        )
                                        CompactBalanceMiniBox(
                                            label = "You Saved",
                                            value = formatRs(totalSaved),
                                            bgColor = Color(0xFFFEFCE8),
                                            borderColor = TeaGold.copy(alpha = 0.6f),
                                            valueColor = Color(0xFF92400E),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    GreenCellInput(
                                        label = "Notes / Bilty / Driver (optional)",
                                        value = notesInput,
                                        placeholder = "Add delivery / bilty note...",
                                        onValueChange = { notesInput = it },
                                        accentColor = TeaGreenPrimary,
                                        keyboardType = KeyboardType.Text,
                                        textAlign = TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    // Bottom Action Bar
                    Surface(
                        color = TeaGreenDark.copy(alpha = 0.96f),
                        shadowElevation = 8.dp,
                        border = BorderStroke(0.8.dp, TeaGold.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { openLivePreview() },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.10f),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 5.dp),
                                modifier = Modifier
                                    .weight(0.76f)
                                    .height(48.dp)
                                    .testTag("invoice_view_button")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = "View Bill", tint = TeaGold, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("View", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = { saveInvoice(openPdf = true) },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.10f),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 5.dp),
                                modifier = Modifier
                                    .weight(0.72f)
                                    .height(48.dp)
                                    .testTag("invoice_save_pdf_button")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = "Save & PDF", tint = TeaGold, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }

                            Button(
                                onClick = { saveInvoice(openPdf = false, sendWhatsApp = true) },
                                enabled = !isSaving,
                                colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier
                                    .weight(1.12f)
                                    .height(48.dp)
                                    .testTag("invoice_whatsapp_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send on WhatsApp", tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("WhatsApp", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            }

                            Button(
                                onClick = { saveInvoice(openPdf = false) },
                                enabled = !isSaving,
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreen),
                                border = BorderStroke(1.dp, TeaGold),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(48.dp)
                                    .testTag("save_bill_invoice_button")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp), tint = TeaGold)
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = if (editingTx != null) "Update" else "Save",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Live Preview dialog before saving
    previewDraftTx?.let { draft ->
        WholesaleInvoiceDialog(
            tx = draft,
            party = selectedParty,
            onEdit = { previewDraftTx = null },
            onDelete = { previewDraftTx = null },
            onDismiss = { previewDraftTx = null }
        )
    }

    // Detailed Item Row Fill Dialog
    fillRowIndex?.let { idx ->
        if (idx in rows.indices) {
            val r = rows[idx]
            FillInvoiceRowDialog(
                rowNumber = idx + 1,
                txType = txType,
                teaItems = sortedTeaItems,
                initialItem = r.linkedItem,
                initialName = r.itemName,
                initialCtn = r.ctnStr,
                initialPkt = r.pktStr,
                initialCtnRate = r.ctnRateStr,
                initialPktRate = r.pktRateStr,
                initialDiscountRs = r.discountStr,
                initialCtnWeightKg = r.effectiveCtnWt,
                initialPktsPerCtn = r.pktsPerCtn,
                onDismiss = { fillRowIndex = null },
                onApply = { res ->
                    r.linkedItem = res.linkedItem
                    r.itemName = res.itemName
                    r.ctnStr = res.ctnStr
                    r.pktStr = res.pktStr
                    r.ctnRateStr = res.ctnRateStr
                    r.pktRateStr = res.pktRateStr
                    r.discountStr = res.discountStr
                    r.ctnWeightKg = res.ctnWeightKg
                    r.pktWeightKg = res.pktWeightKg
                    r.pktsPerCtn = res.pktsPerCtn
                    r.customTotalKgs = res.totalKgs
                    fillRowIndex = null
                }
            )
        }
    }

    // Full Bill Header/Summary Fill Dialog
    if (showFillHeaderDialog) {
        FillInvoiceHeaderDialog(
            parties = parties,
            initialParty = selectedParty,
            initialPartyName = partyNameInput,
            initialInvoiceNo = invoiceNo,
            initialDate = invoiceDate,
            initialBillDiscount = billDiscountStr,
            initialBillTax = billTaxStr,
            initialReceived = receivedStr,
            initialNotes = notesInput,
            onDismiss = { showFillHeaderDialog = false },
            onApply = { p, pName, inv, dt, disc, tax, rec, nt ->
                selectedParty = p
                partyNameInput = pName
                invoiceNo = inv
                invoiceDate = dt
                billDiscountStr = disc
                billTaxStr = tax
                receivedStr = rec
                notesInput = nt
                showFillHeaderDialog = false
            }
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = invoiceDate)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { invoiceDate = it }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun BillTableHeaderCell(
    title: String,
    modifier: Modifier,
    textAlign: TextAlign,
    color: Color = Color.White
) {
    Text(
        text = title,
        fontSize = 8.5.sp,
        fontWeight = FontWeight.ExtraBold,
        color = color,
        textAlign = textAlign,
        maxLines = 1,
        modifier = modifier.padding(horizontal = 3.dp)
    )
}

@Composable
private fun BillTableVLine(color: Color) {
    Box(
        modifier = Modifier
            .width(0.8.dp)
            .fillMaxHeight()
            .background(color)
    )
}

@Composable
private fun MarketRuledItemRow(
    index: Int,
    row: EditableInvoiceRow,
    txType: String,
    teaItems: List<TeaItem>,
    canRemove: Boolean,
    onOpenFill: () -> Unit,
    onRemove: () -> Unit
) {
    var itemMenuExpanded by remember { mutableStateOf(false) }
    val rowTint = if (index % 2 == 1) Color(0xFFF3F9F5) else Color.White
    val gridColor = TeaGreenPrimary.copy(alpha = 0.22f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowTint)
    ) {
        // Line 1: # Badge | Tea Brand / Item Selector | Tune/Fill | Delete
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                color = TeaGreenDark,
                shape = CircleShape,
                border = BorderStroke(1.dp, TeaGold),
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TeaGold
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFE9F5EE),
                    border = BorderStroke(0.9.dp, TeaGreenPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 8.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Item Description", fontSize = 8.5.sp, color = TeaGreenPrimary, fontWeight = FontWeight.Bold)
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (row.itemName.isEmpty()) {
                                    Text("Select or type item...", fontSize = 11.5.sp, color = Color(0xFF6B8074))
                                }
                                BasicTextField(
                                    value = row.itemName,
                                    onValueChange = { text ->
                                        row.itemName = text
                                        row.linkedItem = teaItems.firstOrNull { it.name.equals(text.trim(), ignoreCase = true) }
                                    },
                                    singleLine = true,
                                    cursorBrush = SolidColor(TeaGreenPrimary),
                                    textStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TeaGreenDark),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("invoice_row_name_$index")
                                )
                            }
                        }
                        IconButton(
                            onClick = { itemMenuExpanded = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Pick Warehouse Item", tint = TeaGreenPrimary)
                        }
                    }
                }

                DropdownMenu(
                    expanded = itemMenuExpanded,
                    onDismissRequest = { itemMenuExpanded = false }
                ) {
                    if (teaItems.isEmpty()) {
                        DropdownMenuItem(text = { Text("No warehouse items yet", fontSize = 12.sp) }, onClick = { itemMenuExpanded = false })
                    }
                    teaItems.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                val sPrefix = if (item.serialNo > 0) "#${item.serialNo} " else ""
                                Column {
                                    Text("$sPrefix${item.name}", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${item.stockCtns} CTN • ${item.stockPkts} PKT | ${formatNumberClean(item.ctnWeightKg)} kg",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF56665C)
                                    )
                                }
                            },
                            onClick = {
                                row.linkedItem = item
                                row.itemName = item.name
                                row.ctnWeightKg = item.ctnWeightKg
                                row.pktWeightKg = item.pktWeightKg
                                row.pktsPerCtn = item.pktsPerCtn
                                val (cR, pR) = defaultRatesFor(item, txType)
                                if (cR > 0.0) row.ctnRateStr = formatEditableNumber(cR)
                                if (pR > 0.0) row.pktRateStr = formatEditableNumber(pR)
                                if (row.ctnStr.isBlank() && row.pktStr.isBlank()) row.ctnStr = "1"
                                itemMenuExpanded = false
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenFill,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = "Customize Rates & Packing",
                    tint = TeaGreenPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }

            if (canRemove) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Remove Row ${index + 1}",
                        tint = TeaRed,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Line 2: Ruled 6-Column Grid Matching Header Order:
        // CTN | PKT | KGS | Unit Price | Disc | Amount
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, gridColor)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. CTN
            TableEditableCell(
                value = row.ctnStr,
                placeholder = "0",
                onValueChange = { row.ctnStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                textAlign = TextAlign.Center,
                textColor = TeaGreenDark,
                modifier = Modifier.weight(0.13f),
                testTag = "invoice_row_ctn_$index"
            )
            BillTableVLine(gridColor)

            // 2. PKT
            TableEditableCell(
                value = row.pktStr,
                placeholder = "0",
                onValueChange = { row.pktStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                textAlign = TextAlign.Center,
                textColor = TeaGreen,
                modifier = Modifier.weight(0.13f),
                testTag = "invoice_row_pkt_$index"
            )
            BillTableVLine(gridColor)

            // 3. KGS (Tap to customize packing weight / rates)
            Box(
                modifier = Modifier
                    .weight(0.15f)
                    .fillMaxHeight()
                    .background(Color(0xFFEAF6EE))
                    .clickable(onClick = onOpenFill)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = formatNumberClean(row.mergedKgs),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TeaGreenPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
            BillTableVLine(gridColor)

            // 4. UNIT PRICE (CTN Rate or PKT Rate)
            TableEditableCell(
                value = row.activeUnitPriceStr,
                placeholder = "0",
                onValueChange = { input ->
                    val clean = input.filter { ch -> ch.isDigit() || ch == '.' }
                    val parsed = clean.toDoubleOrNull() ?: 0.0
                    if (row.isPktOnlyMode) {
                        row.pktRateStr = clean
                        if (row.pktsPerCtn > 0 && parsed > 0.0) {
                            row.ctnRateStr = formatEditableNumber(parsed * row.pktsPerCtn)
                        }
                    } else {
                        row.ctnRateStr = clean
                        if (row.pktsPerCtn > 0 && parsed > 0.0) {
                            row.pktRateStr = formatEditableNumber(parsed / row.pktsPerCtn)
                        }
                    }
                },
                textAlign = TextAlign.End,
                textColor = TeaGreenDark,
                modifier = Modifier.weight(0.21f),
                testTag = "invoice_row_price_$index"
            )
            BillTableVLine(gridColor)

            // 5. DISC (Rs)
            TableEditableCell(
                value = row.discountStr,
                placeholder = "0",
                onValueChange = { row.discountStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                textAlign = TextAlign.End,
                textColor = TeaRed,
                modifier = Modifier.weight(0.16f),
                testTag = "invoice_row_discount_$index"
            )
            BillTableVLine(gridColor)

            // 6. AMOUNT
            Box(
                modifier = Modifier
                    .weight(0.22f)
                    .fillMaxHeight()
                    .background(TeaGreenDark.copy(alpha = 0.08f))
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = if (row.amount <= 0.0) "0" else formatNumberClean(row.amount),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black,
                    color = TeaGreenDark,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Helper hint only when mixed CTN + PKT or discount % exists
        if ((row.ctnQty > 0.0 && row.pktQty > 0.0) || row.discountRs > 0.0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (row.ctnQty > 0.0 && row.pktQty > 0.0) {
                    Text(
                        text = "CTN @${formatNumberClean(row.ctnRate)} + PKT @${formatNumberClean(row.pktRate)}",
                        fontSize = 9.5.sp,
                        color = TeaGreenPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (row.discountRs > 0.0) {
                    Text(
                        text = "Disc: ${formatDiscountPercent(row.discountPercent)}",
                        fontSize = 9.5.sp,
                        color = TeaRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun TableEditableCell(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    textAlign: TextAlign,
    textColor: Color,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 4.dp),
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterEnd
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontSize = 11.5.sp,
                color = Color(0xFF94A89C),
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth()
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            cursorBrush = SolidColor(TeaGreenPrimary),
            textStyle = TextStyle(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                textAlign = textAlign
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        )
    }
}

@Composable
private fun GreenCellInput(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    textAlign: TextAlign = TextAlign.End,
    testTag: String? = null
) {
    Column(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFE9F5EE))
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 12.sp,
                    color = Color(0xFF7B9184),
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                cursorBrush = SolidColor(TeaGreenPrimary),
                textStyle = TextStyle(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TeaGreenDark,
                    textAlign = textAlign
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            )
        }
    }
}

@Composable
private fun CompactTopStat(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 9.sp, color = Color.White.copy(alpha = 0.80f), fontWeight = FontWeight.SemiBold)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
    }
}

@Composable
private fun CompactBalanceMiniBox(
    label: String,
    value: String,
    bgColor: Color,
    borderColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bgColor)
            .border(0.9.dp, borderColor, RoundedCornerShape(9.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF475569),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
