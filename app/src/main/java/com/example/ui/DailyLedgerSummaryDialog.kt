package com.example.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

data class DailySummaryRow(
    val dateString: String,
    val dateLong: Long,
    val totalBills: Int,
    val totalCtns: Int,
    val totalPkts: Int,
    val totalBdls: Int,
    val totalKgs: Double,
    val totalRevenue: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyLedgerSummaryDialog(
    transactions: List<TransactionRecord>,
    currencyFormat: NumberFormat,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale

    // Group transactions by date (yyyy-MM-dd)
    val summaryRows = remember(transactions, locale) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", locale)
        val displayDateFormat = SimpleDateFormat("dd MMM yyyy", locale)
        val grouped = transactions.groupBy { tx ->
            dateFormat.format(Date(tx.date))
        }

        grouped.map { (dateStr, txList) ->
            val sampleDate = txList.firstOrNull()?.date ?: System.currentTimeMillis()
            var ctns = 0
            var pkts = 0
            var bdls = 0
            var kgs = 0.0
            var revenue = 0.0

            txList.forEach { tx ->
                if (tx.type == "SALE") {
                    revenue += tx.totalAmount
                }
                tx.items.forEach { item ->
                    ctns += item.ctns
                    pkts += item.pkts
                    bdls += item.bdls
                    kgs += item.kgs
                }
            }

            DailySummaryRow(
                dateString = runCatching { displayDateFormat.format(dateFormat.parse(dateStr) ?: Date(sampleDate)) }.getOrNull() ?: dateStr,
                dateLong = sampleDate,
                totalBills = txList.size,
                totalCtns = ctns,
                totalPkts = pkts,
                totalBdls = bdls,
                totalKgs = kgs,
                totalRevenue = revenue
            )
        }.sortedByDescending { it.dateLong }
    }

    val grandTotalCtns = summaryRows.sumOf { it.totalCtns }
    val grandTotalPkts = summaryRows.sumOf { it.totalPkts }
    val grandTotalBdls = summaryRows.sumOf { it.totalBdls }
    val grandTotalKgs = summaryRows.sumOf { it.totalKgs }
    val grandTotalRevenue = summaryRows.sumOf { it.totalRevenue }

    fun shareSummaryText() {
        val sb = StringBuilder()
        sb.append("*TRAVEL KHATA - DAILY LEDGER SUMMARY*\n\n")
        sb.append("OVERALL TOTALS:\n")
        sb.append("• Total Tea Distributed: $grandTotalCtns CTN, $grandTotalPkts PKT, $grandTotalBdls BDL, %.1f KG\n".format(grandTotalKgs))
        sb.append("• Total Revenue: ${currencyFormat.format(grandTotalRevenue)}\n\n")
        sb.append("DATE-WISE BREAKDOWN:\n")
        summaryRows.forEach { row ->
            sb.append("📅 ${row.dateString} (${row.totalBills} bills):\n")
            sb.append("  - Distributed: ${row.totalCtns} CTN, ${row.totalPkts} PKT, ${row.totalBdls} BDL, %.1f KG\n".format(row.totalKgs))
            sb.append("  - Revenue: ${currencyFormat.format(row.totalRevenue)}\n")
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Daily Ledger Summary - Travel Khata")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Daily Summary"))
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
                    title = { Text("Daily Ledger Summary Report", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    },
                    actions = {
                        IconButton(onClick = { shareSummaryText() }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Report", tint = TeaGreenPrimary)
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
                    // Grand Total Banner Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = TeaGreenPrimary),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Overall Summary", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Icon(Icons.Default.Assessment, contentDescription = null, tint = Color.White)
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.3f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Total Revenue", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                                        Text(currencyFormat.format(grandTotalRevenue), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Total Distributed", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                                        Text("$grandTotalCtns CTN • $grandTotalPkts PKT • $grandTotalBdls BDL", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("%.1f KG".format(grandTotalKgs), color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("Date-Wise Breakdown (${summaryRows.size} Days)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    if (summaryRows.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No transaction records found for report generation.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                            }
                        }
                    } else {
                        items(summaryRows) { row ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.medium,
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Event, contentDescription = null, tint = TeaGreenPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(row.dateString, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        }
                                        Surface(
                                            color = TeaGreenPrimary.copy(alpha = 0.12f),
                                            shape = MaterialTheme.shapes.extraSmall
                                        ) {
                                            Text(
                                                text = "${row.totalBills} bill(s)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TeaGreenPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Tea Distributed", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                            Text("${row.totalCtns} CTN • ${row.totalPkts} PKT • ${row.totalBdls} BDL • %.1f KG".format(row.totalKgs), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("Revenue", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                            Text(currencyFormat.format(row.totalRevenue), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TeaGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { shareSummaryText() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share Report")
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Close", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
