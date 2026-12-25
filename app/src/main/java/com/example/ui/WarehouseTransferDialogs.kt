package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DEFAULT_WAREHOUSE_NAME
import com.example.data.TeaItem
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenPrimary

@Composable
fun AddWarehouseDialog(
    existingWarehouses: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var nameInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AddBusiness, contentDescription = null, tint = TeaGreenPrimary) },
        title = { Text("Add Warehouse", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Create a new godown or depot to track Cartons, Packets, and Kilograms separately in real time.",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        errorText = null
                    },
                    label = { Text("Warehouse Name") },
                    placeholder = { Text("e.g. City Godown, North Depot") },
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_warehouse_name_input")
                )
                if (existingWarehouses.isNotEmpty()) {
                    Text(
                        text = "Current: ${existingWarehouses.joinToString(", ")}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = nameInput.trim()
                    when {
                        clean.isEmpty() -> errorText = "Enter a warehouse name"
                        existingWarehouses.any { it.equals(clean, ignoreCase = true) } ->
                            errorText = "Warehouse already exists"
                        else -> onAdd(clean)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_add_warehouse_button")
            ) {
                Text("Add Warehouse", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun TransferStockDialog(
    items: List<TeaItem>,
    warehouses: List<String>,
    preselectedItem: TeaItem? = null,
    onDismiss: () -> Unit,
    onConfirmTransfer: (sourceItemId: String, targetWarehouse: String, ctns: Int, pkts: Int, bdls: Int, kgs: Double) -> Unit
) {
    var selectedItemId by remember {
        mutableStateOf(preselectedItem?.id ?: items.firstOrNull()?.id.orEmpty())
    }
    val sourceItem = items.firstOrNull { it.id == selectedItemId } ?: items.firstOrNull()
    val sourceWarehouse = sourceItem?.warehouseName?.ifBlank { DEFAULT_WAREHOUSE_NAME } ?: DEFAULT_WAREHOUSE_NAME

    val candidateTargets = remember(warehouses, sourceWarehouse) {
        warehouses.filterNot { it.equals(sourceWarehouse, ignoreCase = true) }
    }

    var targetWarehouseInput by remember {
        mutableStateOf(candidateTargets.firstOrNull().orEmpty())
    }
    var ctnsStr by remember { mutableStateOf("1") }
    var pktsStr by remember { mutableStateOf("0") }
    var bdlsStr by remember { mutableStateOf("0") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val ctns = (ctnsStr.toIntOrNull() ?: 0).coerceAtLeast(0)
    val pkts = (pktsStr.toIntOrNull() ?: 0).coerceAtLeast(0)
    val bdls = (bdlsStr.toIntOrNull() ?: 0).coerceAtLeast(0)
    val moveKgs = if (sourceItem != null) {
        (ctns * sourceItem.ctnWeightKg) + (pkts * sourceItem.pktWeightKg) + (bdls * sourceItem.bdlWeightKg)
    } else 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = TeaGreenPrimary) },
        title = { Text("Transfer Between Warehouses", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (items.isEmpty()) {
                    Text("No tea items available to transfer.")
                } else {
                    if (preselectedItem == null && items.size > 1) {
                        Text(
                            text = "Select Source Item",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(items, key = { it.id }) { item ->
                                val isSelected = item.id == sourceItem?.id
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedItemId = item.id
                                        errorMessage = null
                                    },
                                    label = {
                                        Text(
                                            text = "${item.name} (${item.warehouseName})",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    if (sourceItem != null) {
                        Surface(
                            color = TeaGreenPrimary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${sourceItem.name} • From: $sourceWarehouse",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TeaGreenPrimary
                                )
                                Text(
                                    text = "Available: ${sourceItem.stockCtns} CTN • ${sourceItem.stockPkts} PKT • ${sourceItem.stockBdls} BDL • ${formatDecimal(sourceItem.stockKgs, 1)} kg",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        text = "Destination Warehouse",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (candidateTargets.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(candidateTargets) { wh ->
                                FilterChip(
                                    selected = targetWarehouseInput.equals(wh, ignoreCase = true),
                                    onClick = {
                                        targetWarehouseInput = wh
                                        errorMessage = null
                                    },
                                    label = { Text(wh, fontSize = 11.5.sp) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = targetWarehouseInput,
                        onValueChange = {
                            targetWarehouseInput = it
                            errorMessage = null
                        },
                        label = { Text("To Warehouse Name") },
                        placeholder = { Text("Select above or type new warehouse") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_target_warehouse_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = ctnsStr,
                            onValueChange = { ctnsStr = it.filter(Char::isDigit); errorMessage = null },
                            label = { Text("CTN") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("transfer_ctn_input")
                        )
                        OutlinedTextField(
                            value = pktsStr,
                            onValueChange = { pktsStr = it.filter(Char::isDigit); errorMessage = null },
                            label = { Text("PKT") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("transfer_pkt_input")
                        )
                        OutlinedTextField(
                            value = bdlsStr,
                            onValueChange = { bdlsStr = it.filter(Char::isDigit); errorMessage = null },
                            label = { Text("BDL") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("transfer_bdl_input")
                        )
                    }

                    Text(
                        text = "Moving Weight: ${formatDecimal(moveKgs, 2)} kg (Auto)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TeaGreen
                    )

                    errorMessage?.let { msg ->
                        Text(msg, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val src = sourceItem ?: return@Button
                    val target = targetWarehouseInput.trim()
                    when {
                        target.isEmpty() -> errorMessage = "Enter a destination warehouse"
                        target.equals(sourceWarehouse, ignoreCase = true) ->
                            errorMessage = "Choose a different destination warehouse"
                        ctns <= 0 && pkts <= 0 && bdls <= 0 ->
                            errorMessage = "Enter CTN, PKT, or BDL quantity"
                        ctns > src.stockCtns || pkts > src.stockPkts || bdls > src.stockBdls ->
                            errorMessage = "Cannot transfer more than available stock"
                        else -> onConfirmTransfer(src.id, target, ctns, pkts, bdls, moveKgs)
                    }
                },
                enabled = sourceItem != null,
                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_transfer_stock_button")
            ) {
                Text("Transfer Now", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}
