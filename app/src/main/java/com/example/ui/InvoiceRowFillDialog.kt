package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Party
import com.example.data.TeaItem
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.util.formatDiscountPercent
import com.example.util.formatInvoiceDate
import com.example.util.formatNumberClean
import com.example.util.formatRs
import java.util.Locale

data class FilledRowResult(
    val linkedItem: TeaItem?,
    val itemName: String,
    val ctnStr: String,
    val pktStr: String,
    val ctnRateStr: String,
    val pktRateStr: String,
    val discountStr: String,
    val ctnWeightKg: Double,
    val pktWeightKg: Double,
    val pktsPerCtn: Int,
    val ctnKgs: Double,
    val pktKgs: Double,
    val totalKgs: Double
)

private fun fmtFillNum(value: Double, decimals: Int = 2): String {
    if (value <= 0.0 || value.isNaN() || value.isInfinite()) return ""
    val s = String.format(Locale.US, "%.${decimals}f", value)
    return s.trimEnd('0').trimEnd('.')
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FillInvoiceRowDialog(
    rowNumber: Int,
    txType: String,
    teaItems: List<TeaItem>,
    initialItem: TeaItem?,
    initialName: String,
    initialCtn: String,
    initialPkt: String,
    initialCtnRate: String,
    initialPktRate: String,
    initialDiscountRs: String,
    initialCtnWeightKg: Double,
    initialPktsPerCtn: Int,
    onDismiss: () -> Unit,
    onApply: (FilledRowResult) -> Unit
) {
    var selectedItem by remember { mutableStateOf(initialItem) }
    var itemDropdownExpanded by remember { mutableStateOf(false) }
    var itemName by remember { mutableStateOf(initialName) }

    var ctnStr by remember { mutableStateOf(initialCtn) }
    var pktStr by remember { mutableStateOf(initialPkt) }

    // Packing & Auto-Weight fields
    var ctnWtStr by remember {
        val v = if (initialCtnWeightKg > 0) initialCtnWeightKg else initialItem?.ctnWeightKg ?: 0.0
        mutableStateOf(if (v > 0) fmtFillNum(v, 3) else "")
    }
    var pktsPerCtnStr by remember {
        val v = if (initialPktsPerCtn > 0) initialPktsPerCtn else initialItem?.pktsPerCtn ?: 0
        mutableStateOf(if (v > 0) v.toString() else "")
    }

    var ctnRateStr by remember { mutableStateOf(initialCtnRate) }
    var pktRateStr by remember { mutableStateOf(initialPktRate) }

    val ctnWt = ctnWtStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val pktsPerCtn = pktsPerCtnStr.toIntOrNull()?.coerceAtLeast(0) ?: 0

    // Auto 1 PKT weight from CTN weight / PKT per CTN
    val autoPktWt = when {
        ctnWt > 0.0 && pktsPerCtn > 0 -> ctnWt / pktsPerCtn
        (selectedItem?.pktWeightKg ?: 0.0) > 0.0 -> selectedItem!!.pktWeightKg
        else -> 0.0
    }

    val ctnQty = ctnStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val pktQty = pktStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    // Merged KGS = CTN weight + PKT weight
    val ctnKgs = ctnQty * ctnWt
    val pktKgs = pktQty * autoPktWt
    val mergedTotalKgs = ctnKgs + pktKgs

    val ctnRate = ctnRateStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val pktRate = pktRateStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val gross = (ctnQty * ctnRate) + (pktQty * pktRate)

    var discountRsStr by remember { mutableStateOf(initialDiscountRs) }
    var discountPctStr by remember {
        val ic = initialCtn.toDoubleOrNull() ?: 0.0
        val ip = initialPkt.toDoubleOrNull() ?: 0.0
        val icr = initialCtnRate.toDoubleOrNull() ?: 0.0
        val ipr = initialPktRate.toDoubleOrNull() ?: 0.0
        val d = initialDiscountRs.toDoubleOrNull() ?: 0.0
        val g = (ic * icr) + (ip * ipr)
        val pct = if (g > 0 && d > 0) (d / g) * 100.0 else 0.0
        mutableStateOf(if (pct > 0) fmtFillNum(pct, 3) else "")
    }

    val discRs = (discountRsStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0).coerceAtMost(gross)
    val discPct = if (gross > 0 && discRs > 0) (discRs / gross) * 100.0 else 0.0
    val amount = (gross - discRs).coerceAtLeast(0.0)
    val finalRateDisplay = when {
        ctnQty > 0 && pktQty == 0.0 -> amount / ctnQty
        pktQty > 0 && ctnQty == 0.0 -> amount / pktQty
        ctnQty > 0 && pktQty > 0 && pktsPerCtn > 0 -> amount / (ctnQty + (pktQty / pktsPerCtn))
        (ctnQty + pktQty) > 0 -> amount / (ctnQty + pktQty)
        ctnRate > 0 -> ctnRate
        else -> pktRate
    }

    fun updateDiscountFromRs(newRsStr: String) {
        discountRsStr = newRsStr
        val d = newRsStr.toDoubleOrNull() ?: 0.0
        discountPctStr = if (gross > 0 && d > 0) fmtFillNum((d / gross) * 100.0, 3) else ""
    }

    fun updateDiscountFromPct(newPctStr: String) {
        discountPctStr = newPctStr
        val pct = newPctStr.toDoubleOrNull() ?: 0.0
        discountRsStr = if (gross > 0 && pct > 0) fmtFillNum(gross * (pct / 100.0), 2) else ""
    }

    fun resolveCtnAndPktRates(item: TeaItem): Pair<Double, Double> {
        val isPurchase = txType == "PURCHASE"
        val savedCtn = if (isPurchase) item.purchaseCtnRate else item.saleCtnRate
        val savedPkt = if (isPurchase) item.purchasePktRate else item.salePktRate
        val pktR = when {
            savedPkt > 0.0 -> savedPkt
            savedCtn > 0.0 && item.pktsPerCtn > 0 -> savedCtn / item.pktsPerCtn
            item.pktWeightKg > 0.0 && item.pricePerKg > 0.0 -> item.pktWeightKg * item.pricePerKg
            else -> 0.0
        }
        val ctnR = when {
            savedCtn > 0.0 -> savedCtn
            pktR > 0.0 && item.pktsPerCtn > 0 -> pktR * item.pktsPerCtn
            item.ctnWeightKg > 0.0 && item.pricePerKg > 0.0 -> item.ctnWeightKg * item.pricePerKg
            else -> 0.0
        }
        return ctnR to pktR
    }

    var nameError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = R.drawable.bg_bill_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.84f))
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TeaGreenDark)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            val modeLabel = when (txType) {
                                "PURCHASE" -> "Purchase"
                                "SALE_RETURN" -> "Sale Return"
                                else -> "Sale"
                            }
                            Text(
                                text = "Fill Row #$rowNumber ($modeLabel)",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "CTN + PKT → Merged KGS • Auto Rates • Discount",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Warehouse Item Selector (S. No wise) + custom name
                        ExposedDropdownMenuBox(
                            expanded = itemDropdownExpanded,
                            onExpandedChange = { itemDropdownExpanded = it },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = itemName,
                                onValueChange = {
                                    itemName = it
                                    if (nameError && it.isNotBlank()) nameError = false
                                    selectedItem = teaItems.firstOrNull { t ->
                                        t.name.equals(it.trim(), ignoreCase = true)
                                    }
                                },
                                label = { Text("Item Name * (Pick by S. No or type)") },
                                isError = nameError,
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = itemDropdownExpanded)
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = Color.White.copy(alpha = 0.92f),
                                    focusedContainerColor = Color.White
                                ),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                                    .fillMaxWidth()
                                    .testTag("fill_row_item_name_input")
                            )
                            ExposedDropdownMenu(
                                expanded = itemDropdownExpanded,
                                onDismissRequest = { itemDropdownExpanded = false }
                            ) {
                                teaItems.forEach { item ->
                                    DropdownMenuItem(
                                        text = {
                                            val sPrefix = if (item.serialNo > 0) "#${item.serialNo} " else ""
                                            Column {
                                                Text(
                                                    "$sPrefix${item.name}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "Stock: ${item.stockCtns} CTN • ${item.stockPkts} PKT • ${formatNumberClean(item.ctnWeightKg)} kg/CTN",
                                                    fontSize = 10.sp,
                                                    color = Color.Gray
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedItem = item
                                            itemName = item.name
                                            nameError = false
                                            if (item.ctnWeightKg > 0) ctnWtStr = fmtFillNum(item.ctnWeightKg, 3)
                                            if (item.pktsPerCtn > 0) pktsPerCtnStr = item.pktsPerCtn.toString()
                                            val (cR, pR) = resolveCtnAndPktRates(item)
                                            if (cR > 0) ctnRateStr = fmtFillNum(cR, 2)
                                            if (pR > 0) pktRateStr = fmtFillNum(pR, 2)
                                            itemDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Separate CTN, PKT, and Merged KGS card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.92f)),
                            border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.28f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Quantity (CTN + PKT → Merged KGS)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TeaGreenPrimary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = ctnStr,
                                        onValueChange = { ctnStr = it },
                                        label = { Text("CTN") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fill_row_ctn_input")
                                    )
                                    OutlinedTextField(
                                        value = pktStr,
                                        onValueChange = { pktStr = it },
                                        label = { Text("PKT") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fill_row_pkt_input")
                                    )
                                    Surface(
                                        color = TeaGreenPrimary.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.3f)),
                                        modifier = Modifier.weight(1.15f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("Merged KGS", fontSize = 9.5.sp, color = TeaGreenPrimary)
                                            Text(
                                                text = "${formatNumberClean(mergedTotalKgs)} kg",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TeaGreenDark
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "CTN: ${formatNumberClean(ctnKgs)} kg  +  PKT: ${formatNumberClean(pktKgs)} kg  =  ${formatNumberClean(mergedTotalKgs)} KG",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TeaGreenPrimary
                                )
                            }
                        }

                        // Rates Card: PKT Rate <-> Auto CTN Rate
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.92f)),
                            border = BorderStroke(1.dp, TeaGreen.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Rate Setup (PKT ↔ CTN Auto Sync)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TeaGreen
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = pktRateStr,
                                        onValueChange = { valStr ->
                                            pktRateStr = valStr
                                            val pr = valStr.toDoubleOrNull() ?: 0.0
                                            if (pktsPerCtn > 0 && pr > 0) {
                                                ctnRateStr = fmtFillNum(pr * pktsPerCtn, 2)
                                            }
                                        },
                                        label = { Text("Price / PKT") },
                                        prefix = { Text("Rs ", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fill_row_pkt_rate_input")
                                    )
                                    OutlinedTextField(
                                        value = ctnRateStr,
                                        onValueChange = { valStr ->
                                            ctnRateStr = valStr
                                            val cr = valStr.toDoubleOrNull() ?: 0.0
                                            if (pktsPerCtn > 0 && cr > 0) {
                                                pktRateStr = fmtFillNum(cr / pktsPerCtn, 2)
                                            }
                                        },
                                        label = { Text("Price / CTN") },
                                        prefix = { Text("Rs ", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fill_row_ctn_rate_input")
                                    )
                                }
                            }
                        }

                        // Auto-Weight Packing Card (CTN KGS + PKT/CTN -> Auto 1 PKT Wt)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.92f)),
                            border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.2f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Packing Weight (CTN KGS → Auto 1 PKT Wt)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TeaGreenPrimary
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = ctnWtStr,
                                        onValueChange = { ctnWtStr = it },
                                        label = { Text("CTN KGS", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = pktsPerCtnStr,
                                        onValueChange = { pktsPerCtnStr = it.filter { c -> c.isDigit() } },
                                        label = { Text("PKT / CTN", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.95f)
                                    )
                                    Surface(
                                        color = TeaGreenPrimary.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.22f)),
                                        modifier = Modifier.weight(1.05f)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                                            Text("1 PKT (Auto)", fontSize = 9.5.sp, color = Color.DarkGray)
                                            Text(
                                                "${formatNumberClean(autoPktWt)} kg",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TeaGreenPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Two-Way Discount Sync Card (Rs <-> %)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.92f)),
                            border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Item Discount (Rs ↔ % Auto Sync)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7A5E00)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = discountRsStr,
                                        onValueChange = { updateDiscountFromRs(it) },
                                        label = { Text("Discount (Rs)") },
                                        prefix = { Text("Rs ", fontSize = 12.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fill_row_discount_rs_input")
                                    )
                                    OutlinedTextField(
                                        value = discountPctStr,
                                        onValueChange = { updateDiscountFromPct(it) },
                                        label = { Text("Discount (%)") },
                                        suffix = { Text("%", fontSize = 12.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fill_row_discount_pct_input")
                                    )
                                }
                            }
                        }

                        // Live Totals Preview Strip
                        Surface(
                            color = Color.White.copy(alpha = 0.95f),
                            border = BorderStroke(1.dp, TeaGreen.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Unit Price (CTN+PKT)", fontSize = 10.sp, color = Color.DarkGray)
                                    Text(formatRs(gross), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TeaGreenDark)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Discount", fontSize = 10.sp, color = Color.DarkGray)
                                    Text(
                                        if (discRs > 0) "${formatRs(discRs)} (${formatDiscountPercent(discPct)})" else "Rs 0.00",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF7A5E00)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Amount", fontSize = 10.sp, color = Color.DarkGray)
                                    Text(formatRs(amount), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = TeaGreen)
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                if (itemName.isBlank()) {
                                    nameError = true
                                    return@Button
                                }
                                onApply(
                                    FilledRowResult(
                                        linkedItem = selectedItem,
                                        itemName = itemName.trim(),
                                        ctnStr = ctnStr,
                                        pktStr = pktStr,
                                        ctnRateStr = ctnRateStr,
                                        pktRateStr = pktRateStr,
                                        discountStr = if (discRs > 0) fmtFillNum(discRs, 2) else "",
                                        ctnWeightKg = ctnWt,
                                        pktWeightKg = autoPktWt,
                                        pktsPerCtn = pktsPerCtn,
                                        ctnKgs = ctnKgs,
                                        pktKgs = pktKgs,
                                        totalKgs = mergedTotalKgs
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            modifier = Modifier
                                .weight(1.45f)
                                .heightIn(min = 48.dp)
                                .testTag("apply_fill_row_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Apply to Invoice", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FillInvoiceHeaderDialog(
    parties: List<Party>,
    initialParty: Party?,
    initialPartyName: String,
    initialInvoiceNo: String,
    initialDate: Long,
    initialBillDiscount: String,
    initialBillTax: String,
    initialReceived: String,
    initialNotes: String,
    onDismiss: () -> Unit,
    onApply: (Party?, String, String, Long, String, String, String, String) -> Unit
) {
    var selectedParty by remember { mutableStateOf(initialParty) }
    var partyName by remember { mutableStateOf(initialPartyName) }
    var partyExpanded by remember { mutableStateOf(false) }
    var invNo by remember { mutableStateOf(initialInvoiceNo) }
    var dateMillis by remember { mutableStateOf(initialDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var billDisc by remember { mutableStateOf(initialBillDiscount) }
    var billTax by remember { mutableStateOf(initialBillTax) }
    var received by remember { mutableStateOf(initialReceived) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fill Bill Details", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = partyExpanded,
                    onExpandedChange = { partyExpanded = it }
                ) {
                    OutlinedTextField(
                        value = partyName,
                        onValueChange = {
                            partyName = it
                            selectedParty = parties.firstOrNull { p -> p.name.equals(it.trim(), ignoreCase = true) }
                        },
                        label = { Text("Bill To (Party Name)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = partyExpanded,
                        onDismissRequest = { partyExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Walk-in Customer") },
                            onClick = {
                                selectedParty = null
                                partyName = "Walk-in Customer"
                                partyExpanded = false
                            }
                        )
                        parties.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.name} (${formatRs(p.currentBalance)})") },
                                onClick = {
                                    selectedParty = p
                                    partyName = p.name
                                    partyExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = invNo,
                        onValueChange = { invNo = it },
                        label = { Text("Invoice No") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = formatInvoiceDate(dateMillis),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Date") },
                        trailingIcon = {
                            IconButton(onClick = { showDatePicker = true }) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    contentDescription = "Pick Date",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1.1f)
                            .clickable { showDatePicker = true }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = billDisc,
                        onValueChange = { billDisc = it },
                        label = { Text("Discount (-)") },
                        prefix = { Text("Rs ", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = billTax,
                        onValueChange = { billTax = it },
                        label = { Text("Tax (+)") },
                        prefix = { Text("Rs ", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = received,
                    onValueChange = { received = it },
                    label = { Text("Received Amount (Rs)") },
                    prefix = { Text("Rs ", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(selectedParty, partyName, invNo, dateMillis, billDisc, billTax, received, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Apply Details", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dateMillis = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
