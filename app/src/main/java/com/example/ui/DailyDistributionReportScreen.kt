package com.example.ui

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.ReportPdfGenerator
import com.example.util.WhatsAppShareHelper
import com.example.util.formatNumberClean
import com.example.util.formatRs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyDistributionReportScreen(
    parties: List<Party>,
    items: List<TeaItem>,
    transactions: List<TransactionRecord>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val profile = remember(context) { DistributionProfileManager(context).getProfile() }

    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedViewMode by remember { mutableIntStateOf(0) } // 0 = Product Breakdown, 1 = Shop Manifest
    var showTrendGraph by remember { mutableStateOf(true) }
    var selectedTxForPreview by remember { mutableStateOf<TransactionRecord?>(null) }

    val distData = remember(transactions, selectedDateMillis) {
        BusinessReportsHelper.calculateDailyDistribution(transactions, selectedDateMillis)
    }

    val cal = remember(selectedDateMillis) {
        Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
    }

    fun openDatePicker() {
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val newCal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                }
                selectedDateMillis = newCal.timeInMillis
            },
            currentYear,
            currentMonth,
            currentDay
        ).show()
    }

    fun getPdfFile() = ReportPdfGenerator.generateDailyDistributionPdf(context, profile, distData)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Daily Sales & Distribution", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            text = "Delivered CTN, PKT & KGS Manifest",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("daily_dist_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showTrendGraph = !showTrendGraph },
                        modifier = Modifier.size(48.dp).testTag("daily_dist_toggle_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShowChart,
                            contentDescription = "Toggle Trend Graph",
                            tint = if (showTrendGraph) TeaGreenDark else TeaGreenPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            WhatsAppShareHelper.shareDailyDistributionToWhatsApp(
                                context = context,
                                profile = profile,
                                distData = distData
                            )
                        },
                        modifier = Modifier.size(48.dp).testTag("daily_dist_top_whatsapp_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "One-tap WhatsApp Share",
                            tint = TeaWhatsApp
                        )
                    }
                    IconButton(
                        onClick = { openDatePicker() },
                        modifier = Modifier.size(48.dp).testTag("daily_dist_calendar_button")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = "Select Date", tint = TeaGreenPrimary)
                    }
                    IconButton(
                        onClick = {
                            val file = getPdfFile()
                            ReportPdfGenerator.printPdfFile(context, file, file.nameWithoutExtension)
                        },
                        modifier = Modifier.size(48.dp).testTag("daily_dist_print_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Print Manifest", tint = TeaGreenPrimary)
                    }
                    IconButton(
                        onClick = {
                            val file = getPdfFile()
                            val saved = ReportPdfGenerator.savePdfToDownloads(context, file, file.name)
                            Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier.size(48.dp).testTag("daily_dist_download_pdf_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Download PDF", tint = TeaGreenPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick Date Switcher Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val today = remember { Calendar.getInstance() }
                    val isToday = cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                        cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)

                    FilterChip(
                        selected = isToday,
                        onClick = { selectedDateMillis = System.currentTimeMillis() },
                        label = { Text("Today") },
                        modifier = Modifier.testTag("dist_chip_today")
                    )

                    FilterChip(
                        selected = false,
                        onClick = {
                            val yest = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                            selectedDateMillis = yest.timeInMillis
                        },
                        label = { Text("Yesterday") },
                        modifier = Modifier.testTag("dist_chip_yesterday")
                    )

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = TeaGreenPrimary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { openDatePicker() }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Event, contentDescription = null, tint = TeaGreenPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = distData.dateLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TeaGreenDark
                            )
                        }
                    }
                }
            }

            // Hero Executive Metrics Card (CTN, PKT, KGS DELIVERED)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = TeaGreenDark),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth().testTag("daily_dist_hero_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = TeaGold,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.LocalShipping, contentDescription = null, tint = TeaGreenDark, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column {
                                    Text("DAILY DISTRIBUTION DISPATCH", fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = TeaGold, letterSpacing = 0.6.sp)
                                    Text(distData.dateLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "${distData.dropCount} Drops / Shops",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Divider(color = Color.White.copy(alpha = 0.18f), thickness = 1.dp)

                        // 3 Key Quantities Row: CTN | PKT | KGS
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            DeliveryMetricItem(
                                label = "TOTAL CTN",
                                value = "${distData.totalCtns}",
                                unit = "Cartons",
                                color = TeaGold
                            )
                            DeliveryMetricItem(
                                label = "TOTAL PKT",
                                value = "${distData.totalPkts}",
                                unit = "Packets",
                                color = Color.White
                            )
                            DeliveryMetricItem(
                                label = "TOTAL KGS",
                                value = formatNumberClean(distData.totalKgs),
                                unit = "Kilograms",
                                color = Color(0xFF6EE7B7)
                            )
                        }

                        Divider(color = Color.White.copy(alpha = 0.18f), thickness = 1.dp)

                        // Financial Summary Row: Total Delivered Sales | Wasool Received | Due
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Delivered Bill Amount", fontSize = 10.sp, color = Color.White.copy(alpha = 0.75f))
                                Text(formatRs(distData.totalRevenue), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Wasool / Cash Received", fontSize = 10.sp, color = Color.White.copy(alpha = 0.75f))
                                Text(formatRs(distData.totalReceived), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF6EE7B7))
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Balance Due", fontSize = 10.sp, color = Color.White.copy(alpha = 0.75f))
                                Text(formatRs(distData.totalBalance), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (distData.totalBalance > 0.0) Color(0xFFFCA5A5) else Color.White)
                            }
                        }
                    }
                }
            }

            // Action Row: WhatsApp Share & PDF export
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            WhatsAppShareHelper.shareDailyDistributionToWhatsApp(
                                context = context,
                                profile = profile,
                                distData = distData
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("daily_dist_whatsapp_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share on WhatsApp", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            val file = getPdfFile()
                            ReportPdfGenerator.openPdfPreview(context, file)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.7f)
                            .height(48.dp)
                            .testTag("daily_dist_preview_button")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("View PDF", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }

            // Interactive Daily / Weekly / Monthly Distribution (CTN, PKT, KGS) & Sales+Recovery Trend Graph
            if (showTrendGraph) {
                item(key = "daily_dist_trend_graph") {
                    SalesAnalyticsChartCard(
                        transactions = transactions,
                        defaultMode = AnalyticsPeriodMode.DAILY,
                        defaultMetricMode = AnalyticsMetricMode.DISTRIBUTION_QTY,
                        defaultChartStyle = AnalyticsChartStyle.TREND,
                        onClose = { showTrendGraph = false }
                    )
                }
            }

            // View Selector Tabs (Product Breakdown vs Shop Manifest)
            item {
                TabRow(
                    selectedTabIndex = selectedViewMode,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = selectedViewMode == 0,
                        onClick = { selectedViewMode = 0 },
                        text = { Text("Product-wise Totals (${distData.itemBreakdowns.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }
                    )
                    Tab(
                        selected = selectedViewMode == 1,
                        onClick = { selectedViewMode = 1 },
                        text = { Text("Shop Deliveries (${distData.shopDeliveries.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }
                    )
                }
            }

            // Tab 0: Product-wise Aggregated Delivery Breakdown
            if (selectedViewMode == 0) {
                if (distData.itemBreakdowns.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No goods delivered on ${distData.dateLabel}.",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                } else {
                    items(distData.itemBreakdowns) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
                            shape = RoundedCornerShape(14.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.itemName,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = TeaGreenPrimary.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "${item.ctns} CTN",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TeaGreenDark,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Surface(
                                            color = Color(0xFFD97706).copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "${item.pkts} PKT",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFB45309),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (item.bdls > 0) {
                                            Surface(
                                                color = Color(0xFF4338CA).copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = "${item.bdls} BDL",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF4338CA),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${formatNumberClean(item.kgs)} KG",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = TeaGreenPrimary
                                    )
                                    Text(
                                        text = formatRs(item.totalAmount),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tab 1: Shop-by-Shop Delivery Drop Manifest
            if (selectedViewMode == 1) {
                if (distData.shopDeliveries.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No delivery drops recorded for ${distData.dateLabel}.",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                } else {
                    items(distData.shopDeliveries) { del ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                            shape = RoundedCornerShape(14.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedTxForPreview = transactions.find { it.id == del.transactionId }
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = del.shopName,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Invoice #${del.invoiceNo} ${if (del.timeFormatted.isNotBlank()) "• ${del.timeFormatted}" else ""}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                    Surface(
                                        color = TeaGreenPrimary.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${formatNumberClean(del.kgs)} KG",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black,
                                            color = TeaGreenDark,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), thickness = 0.8.dp)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${del.ctns} CTN  •  ${del.pkts} PKT ${if (del.bdls > 0) " • ${del.bdls} BDL" else ""}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                    )
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "Bill: ${formatRs(del.totalAmount)}",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (del.balanceDue > 0.01) {
                                            Text(
                                                text = "Due: ${formatRs(del.balanceDue)}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TeaRed
                                            )
                                        } else {
                                            Text(
                                                text = "Fully Paid",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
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
    }

    if (selectedTxForPreview != null) {
        val currentTx = selectedTxForPreview!!
        val party = parties.find { it.id == currentTx.partyId }
        WholesaleInvoiceDialog(
            tx = currentTx,
            party = party,
            onDismiss = { selectedTxForPreview = null }
        )
    }
}

@Composable
private fun DeliveryMetricItem(label: String, value: String, unit: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.75f))
        Text(text = value, fontSize = 18.sp, fontWeight = FontWeight.Black, color = color)
        Text(text = unit, fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f))
    }
}
