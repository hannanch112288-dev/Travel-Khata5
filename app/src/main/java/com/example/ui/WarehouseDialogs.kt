package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DEFAULT_WAREHOUSE_NAME
import com.example.data.TeaItem
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.formatRs
import java.util.Locale

internal val WAREHOUSE_CATEGORIES = listOf("CTN", "PKT", "BDL", "KGS")

internal fun formatDecimal(value: Double, decimals: Int = 2): String {
    if (value == 0.0 || value.isNaN() || value.isInfinite()) return "0"
    val formatted = String.format(Locale.US, "%.${decimals}f", value)
    return formatted.trimEnd('0').trimEnd('.')
}

@Composable
fun QuickAdjustStockDialog(
    item: TeaItem,
    isInward: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int, Int, Double, String) -> Unit
) {
    var ctnsInput by remember { mutableStateOf("1") }
    var pktsInput by remember { mutableStateOf("0") }
    var bdlsInput by remember { mutableStateOf("0") }
    var kgsInput by remember { mutableStateOf(formatDecimal(item.ctnWeightKg, 2)) }
    var noteInput by remember { mutableStateOf(if (isInward) "Warehouse arrival" else "Dispatched") }

    fun recomputeKgs(cStr: String, pStr: String, bStr: String) {
        val c = cStr.toIntOrNull() ?: 0
        val p = pStr.toIntOrNull() ?: 0
        val b = bStr.toIntOrNull() ?: 0
        val total = (c * item.ctnWeightKg) + (p * item.pktWeightKg) + (b * item.bdlWeightKg)
        kgsInput = formatDecimal(total, 2)
    }

    val ctns = ctnsInput.toIntOrNull() ?: 0
    val pkts = pktsInput.toIntOrNull() ?: 0
    val bdls = bdlsInput.toIntOrNull() ?: 0
    val kgs = kgsInput.toDoubleOrNull() ?: 0.0

    val accent = if (isInward) TeaGreen else TeaRed
    val previewCtns = if (isInward) item.stockCtns + ctns else (item.stockCtns - ctns).coerceAtLeast(0)
    val previewPkts = if (isInward) item.stockPkts + pkts else (item.stockPkts - pkts).coerceAtLeast(0)
    val previewBdls = if (isInward) item.stockBdls + bdls else (item.stockBdls - bdls).coerceAtLeast(0)
    val previewKgs = if (isInward) item.stockKgs + kgs else (item.stockKgs - kgs).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (isInward) Icons.Default.AddCircle else Icons.Default.RemoveCircle,
                    contentDescription = null,
                    tint = accent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (isInward) "Stock Inward (+)" else "Stock Outward (-)",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (item.serialNo > 0) {
                        Surface(
                            color = TeaGreenPrimary,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "#${item.serialNo}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${item.name} (${item.category})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = accent.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Current: ${item.stockCtns} CTN | ${item.stockPkts} PKT | ${item.stockBdls} BDL | ${formatDecimal(item.stockKgs, 1)} KG",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        )
                        Text(
                            text = "New: $previewCtns CTN | $previewPkts PKT | $previewBdls BDL | ${formatDecimal(previewKgs, 1)} KG",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = ctnsInput,
                        onValueChange = {
                            ctnsInput = it
                            recomputeKgs(it, pktsInput, bdlsInput)
                        },
                        label = { Text("CTN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adjust_ctn_input")
                    )
                    OutlinedTextField(
                        value = pktsInput,
                        onValueChange = {
                            pktsInput = it
                            recomputeKgs(ctnsInput, it, bdlsInput)
                        },
                        label = { Text("PKT") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adjust_pkt_input")
                    )
                    OutlinedTextField(
                        value = bdlsInput,
                        onValueChange = {
                            bdlsInput = it
                            recomputeKgs(ctnsInput, pktsInput, it)
                        },
                        label = { Text("BDL") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adjust_bdl_input")
                    )
                }

                OutlinedTextField(
                    value = kgsInput,
                    onValueChange = { kgsInput = it },
                    label = { Text("Net Weight (KGS - Auto)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Note / Reference") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(ctns, pkts, bdls, kgs, noteInput) },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_adjust_stock_button")
            ) {
                Text(if (isInward) "Add Stock" else "Deduct Stock", fontWeight = FontWeight.Bold)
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
fun AddEditWarehouseItemDialog(
    item: TeaItem?,
    nextSerialNo: Int,
    warehouses: List<String> = listOf(DEFAULT_WAREHOUSE_NAME),
    defaultWarehouse: String = DEFAULT_WAREHOUSE_NAME,
    onDismiss: () -> Unit,
    onSave: (TeaItem) -> Unit
) {
    var serialNoStr by remember {
        mutableStateOf(
            if (item != null && item.serialNo > 0) item.serialNo.toString()
            else nextSerialNo.coerceAtLeast(1).toString()
        )
    }
    var name by remember { mutableStateOf(item?.name ?: "") }
    var category by remember {
        mutableStateOf(
            if (item?.category in WAREHOUSE_CATEGORIES) item!!.category else "CTN"
        )
    }
    var warehouseName by remember {
        mutableStateOf(
            item?.warehouseName?.trim()?.ifBlank { defaultWarehouse } ?: defaultWarehouse
        )
    }

    // Packing counts and CTN weight — PKT & BDL weights ALWAYS auto-calculate live from CTN KGS!
    var ctnWeightStr by remember { mutableStateOf(formatDecimal(item?.ctnWeightKg ?: 20.0, 3)) }
    var pktsPerCtnStr by remember { mutableStateOf((item?.pktsPerCtn ?: 20).toString()) }
    var bdlsPerCtnStr by remember { mutableStateOf((item?.bdlsPerCtn ?: 4).toString()) }

    val ctnWeightKg = (ctnWeightStr.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val pktsPerCtn = (pktsPerCtnStr.toIntOrNull() ?: 0).coerceAtLeast(0)
    val bdlsPerCtn = (bdlsPerCtnStr.toIntOrNull() ?: 0).coerceAtLeast(0)

    val pktWeightKg = when {
        ctnWeightKg > 0.0 && pktsPerCtn > 0 -> ctnWeightKg / pktsPerCtn
        (item?.pktsPerCtn ?: 0) == 0 && (item?.pktWeightKg ?: 0.0) > 0.0 -> item!!.pktWeightKg
        else -> 0.0
    }
    val bdlWeightKg = when {
        ctnWeightKg > 0.0 && bdlsPerCtn > 0 -> ctnWeightKg / bdlsPerCtn
        (item?.bdlsPerCtn ?: 0) == 0 && (item?.bdlWeightKg ?: 0.0) > 0.0 -> item!!.bdlWeightKg
        else -> 0.0
    }

    // Purchase Rate: enter PKT price -> auto CTN price
    var purchasePktRateStr by remember {
        mutableStateOf(if ((item?.purchasePktRate ?: 0.0) > 0) formatDecimal(item!!.purchasePktRate, 2) else "")
    }
    val purchasePktRate = purchasePktRateStr.toDoubleOrNull() ?: 0.0
    val autoPurchaseCtnRate = if (purchasePktRate > 0 && pktsPerCtn > 0) purchasePktRate * pktsPerCtn else 0.0
    val autoPurchaseBdlRate = if (autoPurchaseCtnRate > 0 && bdlsPerCtn > 0) autoPurchaseCtnRate / bdlsPerCtn else 0.0
    val autoPurchasePerKg = if (autoPurchaseCtnRate > 0 && ctnWeightKg > 0) autoPurchaseCtnRate / ctnWeightKg else 0.0

    // Sale Rate: enter PKT price -> auto CTN price
    var salePktRateStr by remember {
        mutableStateOf(if ((item?.salePktRate ?: 0.0) > 0) formatDecimal(item!!.salePktRate, 2) else "")
    }
    val salePktRate = salePktRateStr.toDoubleOrNull() ?: 0.0
    val autoSaleCtnRate = if (salePktRate > 0 && pktsPerCtn > 0) salePktRate * pktsPerCtn else 0.0
    val autoSaleBdlRate = if (autoSaleCtnRate > 0 && bdlsPerCtn > 0) autoSaleCtnRate / bdlsPerCtn else 0.0
    val autoSaleRatePerKg = when {
        ctnWeightKg > 0 && autoSaleCtnRate > 0 -> autoSaleCtnRate / ctnWeightKg
        pktWeightKg > 0 && salePktRate > 0 -> salePktRate / pktWeightKg
        else -> 0.0
    }

    // Separate Opening Stock Quantities: CTN, PKT, BDL, KGS
    var stockCtnsStr by remember { mutableStateOf((item?.stockCtns ?: 0).toString()) }
    var stockPktsStr by remember { mutableStateOf((item?.stockPkts ?: 0).toString()) }
    var stockBdlsStr by remember { mutableStateOf((item?.stockBdls ?: 0).toString()) }
    var minStockAlertStr by remember { mutableStateOf((item?.minStockAlert ?: 5).toString()) }

    val stockCtns = stockCtnsStr.toIntOrNull() ?: 0
    val stockPkts = stockPktsStr.toIntOrNull() ?: 0
    val stockBdls = stockBdlsStr.toIntOrNull() ?: 0

    val ctnStockKgs = stockCtns * ctnWeightKg
    val pktStockKgs = stockPkts * pktWeightKg
    val bdlStockKgs = stockBdls * bdlWeightKg
    val totalStockKgs = ctnStockKgs + pktStockKgs + bdlStockKgs

    var showNameError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Branded Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TeaGreenDark)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(TeaGold.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (item == null) Icons.Default.AddBox else Icons.Default.Edit,
                                contentDescription = null,
                                tint = TeaGold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (item == null) "Add Warehouse Item" else "Edit Warehouse Item",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "S. No • Auto PKT Wt • Auto CTN Price",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // S. No + Item Name
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = serialNoStr,
                            onValueChange = { input ->
                                serialNoStr = input.filter { it.isDigit() }
                            },
                            label = { Text("S. No *") },
                            prefix = { Text("#", fontWeight = FontWeight.Bold, color = TeaGreenPrimary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .width(98.dp)
                                .testTag("warehouse_item_serial_input")
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                if (showNameError && it.isNotBlank()) showNameError = false
                            },
                            label = { Text("Item Name *") },
                            placeholder = { Text("e.g. Travel Chai 950g") },
                            isError = showNameError,
                            supportingText = if (showNameError) {
                                { Text("Item name required") }
                            } else null,
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warehouse_item_name_input")
                        )
                    }

                    // Tea Category (Unit): ONLY CTN, PKT, BDL, KGS
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Primary Unit (CTN / PKT / BDL / KGS)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WAREHOUSE_CATEGORIES.forEach { cat ->
                                FilterChip(
                                    selected = category == cat,
                                    onClick = { category = cat },
                                    label = {
                                        Text(
                                            cat,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TeaGreenPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("unit_chip_$cat")
                                )
                            }
                        }
                    }

                    // Warehouse Location selector
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Warehouse Location",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        )
                        val selectableWarehouses = remember(warehouses, warehouseName) {
                            val list = warehouses.toMutableList()
                            if (warehouseName.isNotBlank() && list.none { it.equals(warehouseName, ignoreCase = true) }) {
                                list.add(warehouseName)
                            }
                            if (list.isEmpty()) list.add(DEFAULT_WAREHOUSE_NAME)
                            list
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(selectableWarehouses) { wh ->
                                FilterChip(
                                    selected = warehouseName.equals(wh, ignoreCase = true),
                                    onClick = { warehouseName = wh },
                                    label = { Text(wh, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TeaGreenPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    // Weight & Packing Card: Clear CTN + PKT -> Auto PKT Weight (+ separate BDL row)
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = TeaGreenPrimary.copy(alpha = 0.06f)
                        ),
                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Scale,
                                        contentDescription = null,
                                        tint = TeaGreenPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "Weight Setup (CTN • PKT • KGS)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TeaGreenPrimary
                                    )
                                }
                                Surface(
                                    color = TeaGreenPrimary.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "LIVE AUTO",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TeaGreenPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            // Row 1: CTN KGS + PKT / CTN -> Auto 1 PKT Weight
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = ctnWeightStr,
                                    onValueChange = { ctnWeightStr = it },
                                    label = { Text("CTN KGS") },
                                    suffix = { Text("kg", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ctn_weight_input")
                                )
                                OutlinedTextField(
                                    value = pktsPerCtnStr,
                                    onValueChange = { pktsPerCtnStr = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("PKT / CTN") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .testTag("pkts_per_ctn_input")
                                )
                                AutoValueChip(
                                    label = "1 PKT Wt (Auto)",
                                    value = "${formatDecimal(pktWeightKg, 3)} kg",
                                    accent = TeaGreenPrimary,
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .testTag("auto_pkt_weight_chip")
                                )
                            }

                            // Row 2: Separate optional BDL / CTN -> Auto 1 BDL Weight
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = bdlsPerCtnStr,
                                    onValueChange = { bdlsPerCtnStr = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("BDL / CTN (Optional)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("bdls_per_ctn_input")
                                )
                                AutoValueChip(
                                    label = "1 BDL Wt (Auto)",
                                    value = "${formatDecimal(bdlWeightKg, 3)} kg",
                                    accent = Color(0xFF1E3A8A),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("auto_bdl_weight_chip")
                                )
                            }

                            Surface(
                                color = TeaGreenPrimary.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (ctnWeightKg > 0 && pktsPerCtn > 0) {
                                        "Auto PKT Wt: ${formatDecimal(ctnWeightKg, 2)} kg ÷ $pktsPerCtn PKT = ${formatDecimal(pktWeightKg, 3)} kg / PKT" +
                                            if (bdlsPerCtn > 0) "  •  ÷ $bdlsPerCtn BDL = ${formatDecimal(bdlWeightKg, 3)} kg" else ""
                                    } else {
                                        "Enter CTN KGS and PKT / CTN to auto-show 1 PKT weight."
                                    },
                                    fontSize = 10.sp,
                                    color = TeaGreenPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Purchase Price Card (PKT -> Auto CTN)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TeaGold.copy(alpha = 0.12f)),
                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Purchase Price (PKT → Auto CTN)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7A5E00)
                                )
                                Surface(
                                    color = Color(0xFF7A5E00).copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "AUTO",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF7A5E00),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = purchasePktRateStr,
                                    onValueChange = { purchasePktRateStr = it },
                                    label = { Text("Purchase / PKT") },
                                    prefix = { Text("Rs ", fontSize = 12.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("purchase_pkt_rate_input")
                                )
                                AutoValueChip(
                                    label = "CTN Price (Auto)",
                                    value = formatRs(autoPurchaseCtnRate),
                                    accent = Color(0xFF7A5E00),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("auto_purchase_ctn_chip")
                                )
                            }
                            Text(
                                text = if (autoPurchaseCtnRate > 0) {
                                    "${formatRs(purchasePktRate)} × $pktsPerCtn PKT = ${formatRs(autoPurchaseCtnRate)} / CTN  •  1 BDL: ${formatRs(autoPurchaseBdlRate)}  •  1 KG: ${formatRs(autoPurchasePerKg)}"
                                } else {
                                    "Enter PKT purchase price to auto-show CTN price."
                                },
                                fontSize = 10.sp,
                                color = Color(0xFF7A5E00)
                            )
                        }
                    }

                    // Sale Price Card (PKT -> Auto CTN)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TeaGreen.copy(alpha = 0.08f)),
                        border = BorderStroke(1.dp, TeaGreen.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Sale Price (PKT → Auto CTN)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TeaGreen
                                )
                                Surface(
                                    color = TeaGreen.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "AUTO",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TeaGreen,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = salePktRateStr,
                                    onValueChange = { salePktRateStr = it },
                                    label = { Text("Sale / PKT") },
                                    prefix = { Text("Rs ", fontSize = 12.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sale_pkt_rate_input")
                                )
                                AutoValueChip(
                                    label = "CTN Price (Auto)",
                                    value = formatRs(autoSaleCtnRate),
                                    accent = TeaGreen,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("auto_sale_ctn_chip")
                                )
                            }
                            Text(
                                text = if (autoSaleCtnRate > 0) {
                                    "${formatRs(salePktRate)} × $pktsPerCtn PKT = ${formatRs(autoSaleCtnRate)} / CTN  •  1 BDL: ${formatRs(autoSaleBdlRate)}  •  1 KG: ${formatRs(autoSaleRatePerKg)}"
                                } else {
                                    "Enter PKT sale price to auto-show CTN price."
                                },
                                fontSize = 10.sp,
                                color = TeaGreen
                            )
                        }
                    }

                    // Separate Opening Stock Sections: CTN, PKT, BDL paired with their KGS + Total KGS
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Separate Stock (CTN • PKT • BDL • KGS)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Separate CTN column
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "CTN",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TeaGreenPrimary
                                    )
                                    OutlinedTextField(
                                        value = stockCtnsStr,
                                        onValueChange = { stockCtnsStr = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("CTN Qty") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                            focusedContainerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("stock_ctn_qty_input")
                                    )
                                    AutoValueChip(
                                        label = "CTN KGS",
                                        value = "${formatDecimal(ctnStockKgs, 2)} kg",
                                        accent = TeaGreenPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // Separate PKT column
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "PKT",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF8A6800)
                                    )
                                    OutlinedTextField(
                                        value = stockPktsStr,
                                        onValueChange = { stockPktsStr = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("PKT Qty") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                            focusedContainerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("stock_pkt_qty_input")
                                    )
                                    AutoValueChip(
                                        label = "PKT KGS",
                                        value = "${formatDecimal(pktStockKgs, 2)} kg",
                                        accent = Color(0xFF8A6800),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // Separate BDL column
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "BDL",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E3A8A)
                                    )
                                    OutlinedTextField(
                                        value = stockBdlsStr,
                                        onValueChange = { stockBdlsStr = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("BDL Qty") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                            focusedContainerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("stock_bdl_qty_input")
                                    )
                                    AutoValueChip(
                                        label = "BDL KGS",
                                        value = "${formatDecimal(bdlStockKgs, 2)} kg",
                                        accent = Color(0xFF1E3A8A),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            // Prominent Total KGS (Auto) + Low-stock alert
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AutoValueChip(
                                    label = "Total Stock KGS (Auto)",
                                    value = "${formatDecimal(totalStockKgs, 2)} kg",
                                    accent = TeaGreen,
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .testTag("total_stock_kgs_chip")
                                )
                                OutlinedTextField(
                                    value = minStockAlertStr,
                                    onValueChange = { minStockAlertStr = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Min CTN Alert") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (name.isBlank()) {
                                showNameError = true
                                return@Button
                            }
                            val parsedSerial = serialNoStr.toIntOrNull()?.takeIf { it > 0 }
                                ?: item?.serialNo?.takeIf { it > 0 }
                                ?: nextSerialNo.coerceAtLeast(1)
                            onSave(
                                TeaItem(
                                    id = item?.id ?: "",
                                    serialNo = parsedSerial,
                                    name = name.trim(),
                                    category = category,
                                    warehouseName = warehouseName.trim().ifBlank { DEFAULT_WAREHOUSE_NAME },
                                    ctnWeightKg = ctnWeightKg,
                                    pktWeightKg = pktWeightKg,
                                    bdlWeightKg = bdlWeightKg,
                                    pktsPerCtn = pktsPerCtn,
                                    bdlsPerCtn = bdlsPerCtn,
                                    stockCtns = stockCtns,
                                    stockPkts = stockPkts,
                                    stockBdls = stockBdls,
                                    ctnStockKgs = ctnStockKgs,
                                    pktStockKgs = pktStockKgs,
                                    bdlStockKgs = bdlStockKgs,
                                    stockKgs = totalStockKgs,
                                    minStockAlert = minStockAlertStr.toIntOrNull() ?: 5,
                                    purchasePktRate = purchasePktRate,
                                    purchaseCtnRate = autoPurchaseCtnRate,
                                    salePktRate = salePktRate,
                                    saleCtnRate = autoSaleCtnRate,
                                    pricePerKg = autoSaleRatePerKg
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                        modifier = Modifier
                            .weight(1.45f)
                            .height(48.dp)
                            .testTag("save_warehouse_item_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Item", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoValueChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = TeaGreenPrimary
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TeaPackCalculatorDialog(onDismiss: () -> Unit) {
    var cartonCountStr by remember { mutableStateOf("1") }
    var cartonWeightStr by remember { mutableStateOf("20") }
    var pktsPerCtnStr by remember { mutableStateOf("20") }
    var bdlsPerCtnStr by remember { mutableStateOf("4") }
    var pktPriceStr by remember { mutableStateOf("300") }

    val cartons = cartonCountStr.toIntOrNull() ?: 0
    val ctnWeight = cartonWeightStr.toDoubleOrNull() ?: 0.0
    val pktsPerCtn = pktsPerCtnStr.toIntOrNull() ?: 0
    val bdlsPerCtn = bdlsPerCtnStr.toIntOrNull() ?: 0
    val pktPrice = pktPriceStr.toDoubleOrNull() ?: 0.0

    val totalKgs = cartons * ctnWeight
    val pktWeight = if (pktsPerCtn > 0) ctnWeight / pktsPerCtn else 0.0
    val bdlWeight = if (bdlsPerCtn > 0) ctnWeight / bdlsPerCtn else 0.0
    val autoCtnPrice = if (pktPrice > 0 && pktsPerCtn > 0) pktPrice * pktsPerCtn else 0.0
    val autoBdlPrice = if (autoCtnPrice > 0 && bdlsPerCtn > 0) autoCtnPrice / bdlsPerCtn else 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Calculate, contentDescription = null, tint = TeaGreenPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Weight & Price Calculator", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = cartonCountStr,
                        onValueChange = { cartonCountStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("CTN Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cartonWeightStr,
                        onValueChange = { cartonWeightStr = it },
                        label = { Text("CTN Wt (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = pktsPerCtnStr,
                        onValueChange = { pktsPerCtnStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("PKT / CTN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bdlsPerCtnStr,
                        onValueChange = { bdlsPerCtnStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("BDL / CTN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = pktPriceStr,
                    onValueChange = { pktPriceStr = it },
                    label = { Text("PKT Price (Rs)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    color = TeaGreenPrimary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Auto Weight Results", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TeaGreenPrimary)
                        Text("• 1 PKT Weight = ${formatDecimal(pktWeight, 3)} kg", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("• 1 BDL Weight = ${formatDecimal(bdlWeight, 3)} kg", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("• Total Weight = ${formatDecimal(totalKgs, 2)} kg", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Auto Price Results", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TeaGreen)
                        Text("• 1 CTN Price = ${formatRs(autoCtnPrice)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TeaGreen)
                        Text("• 1 BDL Price = ${formatRs(autoBdlPrice)}", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close")
            }
        }
    )
}
