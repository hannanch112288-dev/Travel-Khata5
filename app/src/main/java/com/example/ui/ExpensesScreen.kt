package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.formatInvoiceDate
import com.example.util.formatRs
import java.util.Calendar
import java.util.UUID

private data class ExpenseCategorySpec(
    val name: String,
    val icon: ImageVector,
    val color: Color,
    val hint: String,
    val aliases: List<String> = emptyList()
)

private val EXPENSE_CATEGORY_SPECS = listOf(
    ExpenseCategorySpec(
        name = "Fuel",
        icon = Icons.Default.LocalGasStation,
        color = Color(0xFFD97706),
        hint = "e.g. Delivery van petrol / diesel",
        aliases = listOf("Petrol / Fuel", "Petrol", "Diesel")
    ),
    ExpenseCategorySpec(
        name = "Transport",
        icon = Icons.Default.LocalShipping,
        color = Color(0xFF0284C7),
        hint = "e.g. Freight, loader van, rickshaw fare",
        aliases = listOf("Loader / Labour", "Delivery", "Freight")
    ),
    ExpenseCategorySpec(
        name = "Office Supplies",
        icon = Icons.Default.Inventory2,
        color = Color(0xFF0F766E),
        hint = "e.g. Bill books, pens, printer paper",
        aliases = listOf("Stationery", "Office")
    ),
    ExpenseCategorySpec(
        name = "Vehicle Repair",
        icon = Icons.Default.Build,
        color = Color(0xFF7C3AED),
        hint = "e.g. Oil change, tire puncture, service"
    ),
    ExpenseCategorySpec(
        name = "Staff Salary",
        icon = Icons.Default.Groups,
        color = Color(0xFF2563EB),
        hint = "e.g. Monthly salary or advance"
    ),
    ExpenseCategorySpec(
        name = "Shop Rent",
        icon = Icons.Default.Store,
        color = Color(0xFF9333EA),
        hint = "e.g. Shop / godown rent"
    ),
    ExpenseCategorySpec(
        name = "Electricity / Bill",
        icon = Icons.Default.Bolt,
        color = Color(0xFFEA580C),
        hint = "e.g. Electricity, gas, or internet bill"
    ),
    ExpenseCategorySpec(
        name = "Tea / Food",
        icon = Icons.Default.LocalCafe,
        color = Color(0xFF15803D),
        hint = "e.g. Staff tea or lunch"
    ),
    ExpenseCategorySpec(
        name = "Other",
        icon = Icons.Default.Receipt,
        color = Color(0xFF64748B),
        hint = "e.g. Miscellaneous daily expense"
    )
)

private val EXPENSE_CATEGORIES = EXPENSE_CATEGORY_SPECS.map { it.name }

private fun resolveExpenseSpec(rawCategory: String): ExpenseCategorySpec {
    val clean = rawCategory.trim()
    return EXPENSE_CATEGORY_SPECS.firstOrNull { spec ->
        spec.name.equals(clean, ignoreCase = true) ||
            spec.aliases.any { it.equals(clean, ignoreCase = true) }
    } ?: EXPENSE_CATEGORY_SPECS.last()
}

private fun isSameDay(millisA: Long, calNow: Calendar, scratch: Calendar = Calendar.getInstance()): Boolean {
    scratch.timeInMillis = millisA
    return scratch.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
        scratch.get(Calendar.DAY_OF_YEAR) == calNow.get(Calendar.DAY_OF_YEAR)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    transactions: List<TransactionRecord>,
    onAddExpense: (TransactionRecord, (Boolean) -> Unit) -> Unit,
    onDeleteExpense: (TransactionRecord) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedCategory by remember { mutableStateOf("All") }
    var onlyToday by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    val allExpenses = remember(transactions) {
        transactions.filter { it.type == "EXPENSE" }.sortedByDescending { it.date }
    }

    val nowCal = remember { Calendar.getInstance() }
    val expenseTotals = remember(allExpenses) {
        val nowYear = nowCal.get(Calendar.YEAR)
        val nowDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val nowMonth = nowCal.get(Calendar.MONTH)
        val scratch = Calendar.getInstance()
        val todayList = mutableListOf<TransactionRecord>()
        var tTotal = 0.0
        var mTotal = 0.0
        var gTotal = 0.0
        for (tx in allExpenses) {
            scratch.timeInMillis = tx.date
            val txYear = scratch.get(Calendar.YEAR)
            val amt = tx.totalAmount
            gTotal += amt
            if (txYear == nowYear && scratch.get(Calendar.MONTH) == nowMonth) {
                mTotal += amt
            }
            if (txYear == nowYear && scratch.get(Calendar.DAY_OF_YEAR) == nowDay) {
                todayList.add(tx)
                tTotal += amt
            }
        }
        object {
            val todayExpenses: List<TransactionRecord> = todayList
            val todayTotal = tTotal
            val monthTotal = mTotal
            val grandTotal = gTotal
        }
    }
    val todayExpenses = expenseTotals.todayExpenses
    val todayTotal = expenseTotals.todayTotal
    val monthTotal = expenseTotals.monthTotal
    val grandTotal = expenseTotals.grandTotal

    // Daily breakdown highlighting Fuel, Transport, Office Supplies + any other spent category today
    val dailyBreakdown = remember(todayExpenses) {
        val grouped = todayExpenses.groupBy { resolveExpenseSpec(it.partyName).name }
            .mapValues { (_, list) -> list.sumOf { it.totalAmount } }
        val core = listOf("Fuel", "Transport", "Office Supplies")
        val extras = grouped.keys.filter { it !in core }.sortedByDescending { grouped[it] ?: 0.0 }
        (core + extras).map { name ->
            resolveExpenseSpec(name) to (grouped[name] ?: 0.0)
        }
    }

    val filteredExpenses = remember(allExpenses, selectedCategory, onlyToday, searchQuery) {
        val scratch = Calendar.getInstance()
        allExpenses.filter { tx ->
            val resolvedName = resolveExpenseSpec(tx.partyName).name
            val matchesCat = selectedCategory == "All" || resolvedName.equals(selectedCategory, ignoreCase = true)
            val matchesDate = !onlyToday || isSameDay(tx.date, nowCal, scratch)
            val matchesSearch = searchQuery.isBlank() ||
                tx.partyName.contains(searchQuery, ignoreCase = true) ||
                resolvedName.contains(searchQuery, ignoreCase = true) ||
                tx.notes.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesDate && matchesSearch
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("expenses_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("Daily Expenses", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "${todayExpenses.size} today • ${allExpenses.size} total",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .heightIn(min = 48.dp)
                            .testTag("add_expense_top_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = "Add Expense") },
                text = { Text("Add Expense", fontWeight = FontWeight.Bold) },
                containerColor = TeaGreenPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_expense_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Hero KPI Summary Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = TeaGreenDark.copy(alpha = 0.95f)),
                    border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Total Distribution Expenses",
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Text(
                                    formatRs(grandTotal),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TeaGold
                                )
                            }
                            FilterChip(
                                selected = onlyToday,
                                onClick = { onlyToday = !onlyToday },
                                label = {
                                    Text(
                                        if (onlyToday) "Today Only" else "All Dates",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TeaGold,
                                    selectedLabelColor = TeaGreenDark,
                                    containerColor = Color.White.copy(alpha = 0.14f),
                                    labelColor = Color.White
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("expenses_today_toggle_chip")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.11f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Today", fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.75f))
                                    Text(formatRs(todayTotal), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.11f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("This Month", fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.75f))
                                    Text(formatRs(monthTotal), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Categorized Daily Breakdown Card (Fuel • Transport • Office Supplies + active today)
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("daily_expense_breakdown_card")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Today by Category",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatRs(todayTotal),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        dailyBreakdown.forEach { (spec, amt) ->
                            val pct = if (todayTotal > 0.0) (amt / todayTotal).toFloat().coerceIn(0f, 1f) else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(spec.color.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = spec.icon,
                                                contentDescription = spec.name,
                                                tint = spec.color,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = spec.name,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "${formatRs(amt)} (${(pct * 100).toInt()}%)",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (amt > 0.0) spec.color else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    color = spec.color,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                            }
                        }
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search fuel, transport, supplies, or note...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        focusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Category Filter Chips with icons
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "cat_all") {
                        FilterChip(
                            selected = selectedCategory == "All",
                            onClick = { selectedCategory = "All" },
                            label = { Text("All", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TeaGreenPrimary,
                                selectedLabelColor = Color.White,
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("expense_filter_all")
                        )
                    }
                    items(EXPENSE_CATEGORY_SPECS, key = { it.name }) { spec ->
                        val selected = selectedCategory == spec.name
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = spec.name },
                            leadingIcon = {
                                Icon(
                                    imageVector = spec.icon,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else spec.color,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(spec.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = spec.color,
                                selectedLabelColor = Color.White,
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("expense_filter_${spec.name.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }

            if (filteredExpenses.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                            Text("No expenses recorded yet", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Tap 'Add Expense' to record Fuel, Transport, Office Supplies, and daily bills.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredExpenses, key = { it.id }) { exp ->
                    val spec = resolveExpenseSpec(exp.partyName)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
                        border = BorderStroke(1.dp, spec.color.copy(alpha = 0.24f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = spec.color.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(spec.icon, contentDescription = spec.name, tint = spec.color, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    exp.partyName.ifBlank { spec.name },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (exp.notes.isNotBlank()) {
                                    Text(
                                        exp.notes,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    formatInvoiceDate(exp.date),
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    formatRs(exp.totalAmount),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = TeaRed
                                )
                                IconButton(
                                    onClick = { onDeleteExpense(exp) },
                                    modifier = Modifier.size(48.dp).testTag("delete_expense_${exp.id}")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete Expense",
                                        tint = TeaRed.copy(alpha = 0.85f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog) {
        AddExpenseDialog(
            initialCategory = if (selectedCategory != "All") selectedCategory else EXPENSE_CATEGORIES.first(),
            onDismiss = { showAddDialog = false },
            onSave = { tx ->
                onAddExpense(tx) { success ->
                    if (success) showAddDialog = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExpenseDialog(
    initialCategory: String = EXPENSE_CATEGORIES.first(),
    onDismiss: () -> Unit,
    onSave: (TransactionRecord) -> Unit
) {
    var category by remember { mutableStateOf(initialCategory) }
    var amountStr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }
    val activeSpec = remember(category) { resolveExpenseSpec(category) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(activeSpec.icon, contentDescription = null, tint = activeSpec.color)
                Text("Add Daily Expense", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Category", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EXPENSE_CATEGORY_SPECS, key = { it.name }) { spec ->
                        val selected = category == spec.name
                        FilterChip(
                            selected = selected,
                            onClick = { category = spec.name },
                            leadingIcon = {
                                Icon(
                                    imageVector = spec.icon,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else spec.color,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(spec.name, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = spec.color,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_expense_cat_${spec.name.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = {
                        amountStr = it
                        if (amountError) amountError = false
                    },
                    label = { Text("Amount (Rs) *") },
                    prefix = { Text("Rs ", fontSize = 12.sp) },
                    isError = amountError,
                    supportingText = if (amountError) ({ Text("Enter a valid amount") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_amount_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Description / Note") },
                    placeholder = { Text(activeSpec.hint) },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_note_input")
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Date: ${formatInvoiceDate(dateMillis)}")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    if (amt <= 0.0) {
                        amountError = true
                        return@Button
                    }
                    val tx = TransactionRecord(
                        id = UUID.randomUUID().toString(),
                        partyId = "",
                        partyName = category,
                        type = "EXPENSE",
                        invoiceNo = "EXP-${System.currentTimeMillis().toString().takeLast(5)}",
                        items = emptyList(),
                        subtotal = amt,
                        totalAmount = amt,
                        paidAmount = amt,
                        notes = notes.trim(),
                        date = dateMillis
                    )
                    onSave(tx)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_expense_button")
            ) {
                Text("Save Expense", fontWeight = FontWeight.Bold)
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
