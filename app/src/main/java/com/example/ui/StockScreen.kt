package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DistributionProfileManager
import com.example.data.TeaItem
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.ReportPdfGenerator
import com.example.util.formatInvoiceDate
import com.example.util.formatRs

private val IndigoBundle = Color(0xFF1E3A8A)
private val GoldTextDark = Color(0xFF7A5E00)

private fun ctnKgsOf(item: TeaItem): Double =
    if (item.ctnStockKgs > 0 || item.stockCtns == 0) item.ctnStockKgs else item.stockCtns * item.ctnWeightKg

private fun pktKgsOf(item: TeaItem): Double =
    if (item.pktStockKgs > 0 || item.stockPkts == 0) item.pktStockKgs else item.stockPkts * item.pktWeightKg

private fun bdlKgsOf(item: TeaItem): Double =
    if (item.bdlStockKgs > 0 || item.stockBdls == 0) item.bdlStockKgs else item.stockBdls * item.bdlWeightKg

private fun itemValuation(item: TeaItem): Double = when {
    item.saleCtnRate > 0 && (item.stockCtns > 0 || item.stockPkts > 0 || item.stockBdls > 0) -> {
        val bdlRate = if (item.bdlsPerCtn > 0) item.saleCtnRate / item.bdlsPerCtn
        else if (item.bdlWeightKg > 0 && item.pricePerKg > 0) item.bdlWeightKg * item.pricePerKg else 0.0
        (item.stockCtns * item.saleCtnRate) + (item.stockPkts * item.salePktRate) + (item.stockBdls * bdlRate)
    }
    item.pricePerKg > 0 -> item.stockKgs * item.pricePerKg
    else -> 0.0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(
    items: List<TeaItem>,
    onSaveItem: (TeaItem, (Boolean) -> Unit) -> Unit,
    onAdjustStock: (String, Int, Int, Int, Double, String, (Boolean) -> Unit) -> Unit = { _, _, _, _, _, _, cb -> cb(true) },
    onDeleteItem: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }
    val context = LocalContext.current

    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<TeaItem?>(null) }
    var adjustingItem by remember { mutableStateOf<Pair<TeaItem, Boolean>?>(null) }
    var showCalcDialog by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<TeaItem?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("ALL") }
    var isTableView by remember { mutableStateOf(false) }

    // Ensure items always display strictly sorted by S. No (1, 2, 3...)
    val sortedItems = remember(items) {
        items.sortedWith(
            compareBy<TeaItem> { if (it.serialNo > 0) 0 else 1 }
                .thenBy { it.serialNo }
                .thenBy { it.name.lowercase() }
        )
    }

    val nextSerialNo = remember(sortedItems) {
        (sortedItems.maxOfOrNull { it.serialNo } ?: 0) + 1
    }

    val lowStockCount = remember(sortedItems) {
        sortedItems.count { it.stockCtns <= it.minStockAlert }
    }

    val filteredItems = remember(sortedItems, selectedCategoryFilter, searchQuery) {
        val q = searchQuery.trim().removePrefix("#")
        sortedItems.filter { item ->
            val matchesCategory = when (selectedCategoryFilter) {
                "ALL" -> true
                "LOW_STOCK" -> item.stockCtns <= item.minStockAlert
                else -> item.category.equals(selectedCategoryFilter, ignoreCase = true)
            }
            val matchesQuery = q.isBlank() ||
                item.serialNo.toString().contains(q) ||
                item.name.contains(q, ignoreCase = true) ||
                item.category.contains(q, ignoreCase = true)

            matchesCategory && matchesQuery
        }
    }

    val totalCtns = remember(sortedItems) { sortedItems.sumOf { it.stockCtns } }
    val totalPkts = remember(sortedItems) { sortedItems.sumOf { it.stockPkts } }
    val totalBdls = remember(sortedItems) { sortedItems.sumOf { it.stockBdls } }
    val totalCtnKgs = remember(sortedItems) { sortedItems.sumOf { ctnKgsOf(it) } }
    val totalPktKgs = remember(sortedItems) { sortedItems.sumOf { pktKgsOf(it) } }
    val totalBdlKgs = remember(sortedItems) { sortedItems.sumOf { bdlKgsOf(it) } }
    val totalKgs = remember(sortedItems) { sortedItems.sumOf { it.stockKgs } }
    val totalValuation = remember(sortedItems) { sortedItems.sumOf { itemValuation(it) } }

    fun openStockPdfPreview() {
        val profile = DistributionProfileManager(context).getProfile()
        val file = ReportPdfGenerator.generateStockReportPdf(context, profile, sortedItems)
        ReportPdfGenerator.openPdfPreview(context, file)
    }

    fun downloadStockPdf() {
        val profile = DistributionProfileManager(context).getProfile()
        val file = ReportPdfGenerator.generateStockReportPdf(context, profile, sortedItems)
        val saved = ReportPdfGenerator.savePdfToDownloads(
            context,
            file,
            "Stock_Report_${formatInvoiceDate(System.currentTimeMillis())}.pdf"
        )
        Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("warehouse_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Home"
                            )
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            "Warehouse",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            "S. No Wise • CTN • PKT • BDL • KGS",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { isTableView = !isTableView },
                        modifier = Modifier.testTag("warehouse_view_toggle_button")
                    ) {
                        Icon(
                            if (isTableView) Icons.Default.ViewAgenda else Icons.Default.TableChart,
                            contentDescription = if (isTableView) "Switch to Card View" else "Switch to Table View",
                            tint = TeaGreenPrimary
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            editingItem = null
                            showAddEditDialog = true
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TeaGreenPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .heightIn(min = 40.dp)
                            .testTag("top_add_item_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Item", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingItem = null
                    showAddEditDialog = true
                },
                icon = { Icon(Icons.Default.AddBox, contentDescription = null) },
                text = { Text("Add Item", fontWeight = FontWeight.Bold) },
                containerColor = TeaGreenPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("fab_add_warehouse_item")
            )
        },
        containerColor = Color.Transparent
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Hero Warehouse Dashboard Card
            item(key = "hero_dashboard") {
                WarehouseHeroDashboardCard(
                    itemCount = sortedItems.size,
                    totalValuation = totalValuation,
                    totalCtns = totalCtns,
                    totalPkts = totalPkts,
                    totalBdls = totalBdls,
                    totalCtnKgs = totalCtnKgs,
                    totalPktKgs = totalPktKgs,
                    totalBdlKgs = totalBdlKgs,
                    totalKgs = totalKgs,
                    lowStockCount = lowStockCount,
                    onAddItem = {
                        editingItem = null
                        showAddEditDialog = true
                    },
                    onOpenCalculator = { showCalcDialog = true },
                    onViewPdf = { openStockPdfPreview() },
                    onSavePdf = { downloadStockPdf() },
                    onFilterLowStock = {
                        selectedCategoryFilter = if (selectedCategoryFilter == "LOW_STOCK") "ALL" else "LOW_STOCK"
                    }
                )
            }

            // 2. Search Bar (S. No, Name, Unit)
            item(key = "search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by S. No, item name or unit...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("warehouse_search_input")
                )
            }

            // 3. Category Filters + S. No indicator
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCategoryFilter == "ALL",
                                onClick = { selectedCategoryFilter = "ALL" },
                                label = { Text("All (${sortedItems.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TeaGreenPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                        items(WAREHOUSE_CATEGORIES) { cat ->
                            val count = sortedItems.count { it.category.equals(cat, ignoreCase = true) }
                            FilterChip(
                                selected = selectedCategoryFilter == cat,
                                onClick = { selectedCategoryFilter = cat },
                                label = { Text("$cat ($count)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TeaGreenPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                        if (lowStockCount > 0) {
                            item {
                                FilterChip(
                                    selected = selectedCategoryFilter == "LOW_STOCK",
                                    onClick = { selectedCategoryFilter = "LOW_STOCK" },
                                    label = {
                                        Text(
                                            "Low ($lowStockCount)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selectedCategoryFilter == "LOW_STOCK") Color.White else TeaRed
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TeaRed,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Showing ${filteredItems.size} item(s) • Sorted by S. No",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                        Text(
                            text = if (isTableView) "Table View" else "Card View",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TeaGreenPrimary
                        )
                    }
                }
            }

            // 4. Empty State OR Table View OR Card List
            if (filteredItems.isEmpty()) {
                item(key = "empty_state") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Warehouse,
                                contentDescription = null,
                                tint = TeaGreenPrimary.copy(alpha = 0.45f),
                                modifier = Modifier.size(54.dp)
                            )
                            Text(
                                text = if (sortedItems.isEmpty()) "No items in warehouse yet" else "No matching warehouse items",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (sortedItems.isEmpty()) "Add your first tea item with S. No, auto PKT weight & auto CTN price."
                                else "Try searching by S. No, item name or switching unit filter.",
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    editingItem = null
                                    showAddEditDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("empty_add_warehouse_item_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Item", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else if (isTableView) {
                item(key = "table_view") {
                    WarehouseSerialTable(
                        items = filteredItems,
                        onRowClick = { item ->
                            editingItem = item
                            showAddEditDialog = true
                        }
                    )
                }
            } else {
                items(
                    items = filteredItems,
                    key = { it.id.ifBlank { "${it.serialNo}_${it.name}" } }
                ) { item ->
                    WarehouseItemCard(
                        item = item,
                        onInward = { adjustingItem = Pair(item, true) },
                        onOutward = { adjustingItem = Pair(item, false) },
                        onEdit = {
                            editingItem = item
                            showAddEditDialog = true
                        },
                        onDelete = { itemToDelete = item }
                    )
                }
            }
        }
    }

    if (showAddEditDialog) {
        AddEditWarehouseItemDialog(
            item = editingItem,
            nextSerialNo = nextSerialNo,
            onDismiss = { showAddEditDialog = false },
            onSave = { teaItem ->
                onSaveItem(teaItem) { success ->
                    if (success) showAddEditDialog = false
                }
            }
        )
    }

    if (adjustingItem != null) {
        val (targetItem, isInward) = adjustingItem!!
        QuickAdjustStockDialog(
            item = targetItem,
            isInward = isInward,
            onDismiss = { adjustingItem = null },
            onConfirm = { deltaCtns, deltaPkts, deltaBdls, deltaKgs, _ ->
                val sign = if (isInward) 1 else -1
                val label = if (isInward) {
                    "+$deltaCtns CTN / +$deltaPkts PKT / +$deltaBdls BDL Inward (#${targetItem.serialNo} ${targetItem.name})"
                } else {
                    "-$deltaCtns CTN / -$deltaPkts PKT / -$deltaBdls BDL Outward (#${targetItem.serialNo} ${targetItem.name})"
                }
                onAdjustStock(
                    targetItem.id,
                    deltaCtns * sign,
                    deltaPkts * sign,
                    deltaBdls * sign,
                    deltaKgs * sign,
                    label
                ) { success ->
                    if (success) adjustingItem = null
                }
            }
        )
    }

    if (itemToDelete != null) {
        val target = itemToDelete!!
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = TeaRed) },
            title = { Text("Delete Item?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove #${target.serialNo} ${target.name} from Warehouse? Existing bills will stay safe.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(target.id)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { itemToDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCalcDialog) {
        TeaPackCalculatorDialog(onDismiss = { showCalcDialog = false })
    }
}

@Composable
private fun WarehouseHeroDashboardCard(
    itemCount: Int,
    totalValuation: Double,
    totalCtns: Int,
    totalPkts: Int,
    totalBdls: Int,
    totalCtnKgs: Double,
    totalPktKgs: Double,
    totalBdlKgs: Double,
    totalKgs: Double,
    lowStockCount: Int,
    onAddItem: () -> Unit,
    onOpenCalculator: () -> Unit,
    onViewPdf: () -> Unit,
    onSavePdf: () -> Unit,
    onFilterLowStock: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 4.dp,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(TeaGreenDark, TeaGreenPrimary, Color(0xFF235D4B))
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header: Value + Item Count Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TeaGold.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Warehouse,
                            contentDescription = null,
                            tint = TeaGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Inventory Value",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = formatRs(totalValuation),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TeaGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = "$itemCount Items",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 4 Separate KPI Tiles: CTN / PKT / BDL / KGS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeroUnitMetricTile(
                    label = "CTN",
                    qty = "$totalCtns",
                    subLabel = "${formatDecimal(totalCtnKgs, 1)} kg",
                    accent = Color(0xFF9EE6C7),
                    modifier = Modifier.weight(1f)
                )
                HeroUnitMetricTile(
                    label = "PKT",
                    qty = "$totalPkts",
                    subLabel = "${formatDecimal(totalPktKgs, 1)} kg",
                    accent = Color(0xFFFCE28B),
                    modifier = Modifier.weight(1f)
                )
                HeroUnitMetricTile(
                    label = "BDL",
                    qty = "$totalBdls",
                    subLabel = "${formatDecimal(totalBdlKgs, 1)} kg",
                    accent = Color(0xFFBFD7FF),
                    modifier = Modifier.weight(1f)
                )
                HeroUnitMetricTile(
                    label = "KGS",
                    qty = formatDecimal(totalKgs, 1),
                    subLabel = "Total Net",
                    accent = Color.White,
                    modifier = Modifier.weight(1f)
                )
            }

            // Low Stock Banner inside Hero (Clickable to filter)
            if (lowStockCount > 0) {
                Surface(
                    color = TeaRed.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, Color(0xFFFFB4AB).copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onFilterLowStock)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFFFDAD6),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$lowStockCount item(s) low stock — tap to filter",
                                fontSize = 11.sp,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Quick Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeroQuickActionTile(
                    icon = Icons.Default.AddBox,
                    label = "Add Item",
                    bgColor = TeaGold,
                    contentColor = Color(0xFF1A1400),
                    testTag = "hero_add_item_button",
                    onClick = onAddItem,
                    modifier = Modifier.weight(1f)
                )
                HeroQuickActionTile(
                    icon = Icons.Default.Calculate,
                    label = "Calc",
                    bgColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                    testTag = "unit_calculator_button",
                    onClick = onOpenCalculator,
                    modifier = Modifier.weight(1f)
                )
                HeroQuickActionTile(
                    icon = Icons.Default.Visibility,
                    label = "View PDF",
                    bgColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                    testTag = "stock_view_pdf_button",
                    onClick = onViewPdf,
                    modifier = Modifier.weight(1f)
                )
                HeroQuickActionTile(
                    icon = Icons.Default.Download,
                    label = "Save PDF",
                    bgColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                    testTag = "stock_download_pdf_button",
                    onClick = onSavePdf,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroUnitMetricTile(
    label: String,
    qty: String,
    subLabel: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = qty,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLabel,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeroQuickActionTile(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WarehouseItemCard(
    item: TeaItem,
    onInward: () -> Unit,
    onOutward: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isLowStock = item.stockCtns <= item.minStockAlert
    val categoryColor = when (item.category.uppercase()) {
        "CTN" -> TeaGreenPrimary
        "PKT" -> GoldTextDark
        "BDL" -> IndigoBundle
        "KGS" -> TeaGreen
        else -> TeaGreenPrimary
    }

    val ctnKg = ctnKgsOf(item)
    val pktKg = pktKgsOf(item)
    val bdlKg = bdlKgsOf(item)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            width = if (isLowStock) 1.dp else 0.75.dp,
            color = if (isLowStock) TeaRed.copy(alpha = 0.45f) else TeaGreenPrimary.copy(alpha = 0.12f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("warehouse_item_card_${item.serialNo}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Header Row: S. No badge + Name/Meta + Edit/Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (isLowStock) TeaRed else TeaGreenPrimary,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.sizeIn(minWidth = 38.dp, minHeight = 38.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "S.No",
                                fontSize = 8.sp,
                                color = Color.White.copy(alpha = 0.78f),
                                lineHeight = 8.sp
                            )
                            Text(
                                text = "${if (item.serialNo > 0) item.serialNo else "-"}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = categoryColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = item.category.uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = categoryColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (isLowStock) {
                            Surface(
                                color = TeaRed.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = "LOW STOCK",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TeaRed,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${item.pktsPerCtn} PKT/CTN",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit #${item.serialNo} ${item.name}",
                            tint = TeaGreenPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete #${item.serialNo} ${item.name}",
                            tint = TeaRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 4 Separate Stock Boxes: CTN | PKT | BDL | KGS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SeparateStockUnitBox(
                    unitLabel = "CTN",
                    qtyText = "${item.stockCtns}",
                    kgText = "${formatDecimal(ctnKg, 1)} kg",
                    tint = if (isLowStock) TeaRed else TeaGreenPrimary,
                    modifier = Modifier.weight(1f)
                )
                SeparateStockUnitBox(
                    unitLabel = "PKT",
                    qtyText = "${item.stockPkts}",
                    kgText = "${formatDecimal(pktKg, 1)} kg",
                    tint = GoldTextDark,
                    modifier = Modifier.weight(1f)
                )
                SeparateStockUnitBox(
                    unitLabel = "BDL",
                    qtyText = "${item.stockBdls}",
                    kgText = "${formatDecimal(bdlKg, 1)} kg",
                    tint = IndigoBundle,
                    modifier = Modifier.weight(1f)
                )
                SeparateStockUnitBox(
                    unitLabel = "KGS",
                    qtyText = formatDecimal(item.stockKgs, 1),
                    kgText = "Total Net",
                    tint = TeaGreen,
                    modifier = Modifier.weight(1f)
                )
            }

            // Unit Weights + Purchase/Sale Rate Strip
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Unit Wt: CTN ${formatDecimal(item.ctnWeightKg, 2)} kg • PKT ${formatDecimal(item.pktWeightKg, 3)} kg • BDL ${formatDecimal(item.bdlWeightKg, 2)} kg",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PURCHASE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldTextDark
                            )
                            Text(
                                text = "PKT ${formatRs(item.purchasePktRate)}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "CTN ${formatRs(item.purchaseCtnRate)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldTextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(34.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SALE",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = TeaGreen
                            )
                            Text(
                                text = "PKT ${formatRs(item.salePktRate)}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "CTN ${formatRs(item.saleCtnRate)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TeaGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Action Buttons: Inward (+) / Outward (-)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onInward,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("inward_button_${item.serialNo}"),
                    border = BorderStroke(1.dp, TeaGreen.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = TeaGreen.copy(alpha = 0.06f),
                        contentColor = TeaGreen
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Inward (+)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOutward,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("outward_button_${item.serialNo}"),
                    border = BorderStroke(1.dp, TeaRed.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = TeaRed.copy(alpha = 0.05f),
                        contentColor = TeaRed
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Outward (-)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SeparateStockUnitBox(
    unitLabel: String,
    qtyText: String,
    kgText: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.18f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = unitLabel,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tint
            )
            Text(
                text = qtyText,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = kgText,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WarehouseSerialTable(
    items: List<TeaItem>,
    onRowClick: (TeaItem) -> Unit
) {
    val columns: List<Pair<String, Dp>> = listOf(
        "S. No" to 48.dp,
        "Item Name" to 156.dp,
        "Unit" to 52.dp,
        "CTN (kg)" to 84.dp,
        "PKT (kg)" to 84.dp,
        "BDL (kg)" to 82.dp,
        "Total KG" to 74.dp,
        "PKT Wt" to 66.dp,
        "Sale/PKT" to 92.dp,
        "Sale/CTN" to 96.dp
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier
                    .background(TeaGreenPrimary)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                columns.forEach { (title, width) ->
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .width(width)
                            .padding(horizontal = 6.dp)
                    )
                }
            }

            // Rows sorted by S. No
            items.forEachIndexed { idx, item ->
                val bg = if (idx % 2 == 0) Color.Transparent else TeaGreenPrimary.copy(alpha = 0.04f)
                val rowValues = listOf(
                    "${if (item.serialNo > 0) item.serialNo else idx + 1}",
                    item.name,
                    item.category,
                    "${item.stockCtns} (${formatDecimal(ctnKgsOf(item), 1)})",
                    "${item.stockPkts} (${formatDecimal(pktKgsOf(item), 1)})",
                    "${item.stockBdls} (${formatDecimal(bdlKgsOf(item), 1)})",
                    formatDecimal(item.stockKgs, 1),
                    "${formatDecimal(item.pktWeightKg, 2)} kg",
                    formatRs(item.salePktRate),
                    formatRs(item.saleCtnRate)
                )
                Row(
                    modifier = Modifier
                        .background(bg)
                        .clickable { onRowClick(item) }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowValues.forEachIndexed { colIdx, text ->
                        Text(
                            text = text,
                            fontSize = 11.sp,
                            fontWeight = if (colIdx == 0 || colIdx == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (colIdx == 0) TeaGreenPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .width(columns[colIdx].second)
                                .padding(horizontal = 6.dp)
                        )
                    }
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(color = TeaGreenPrimary.copy(alpha = 0.12f))
                }
            }
        }
    }
}
