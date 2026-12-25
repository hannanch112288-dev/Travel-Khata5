package com.example.ui

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DistributionProfile
import com.example.data.DistributorCompanyManager
import com.example.data.DistributorCompanyProfile
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.PeriodReportRow
import com.example.util.ReportPdfGenerator
import com.example.util.SaleRecoveryPdfTheme
import com.example.util.StyledSaleRecoveryPdfGenerator
import com.example.util.WhatsAppShareHelper
import com.example.util.formatNumberClean
import com.example.util.formatRs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class CompanySalePeriod(val label: String, val pdfTag: String) {
    DAILY("Daily", "COMPANY_DAILY_SALE"),
    WEEKLY("Weekly", "COMPANY_WEEKLY_SALE"),
    MONTHLY("Monthly", "COMPANY_MONTHLY_SALE")
}

@Composable
fun CompanySaleReportDialog(
    companyProfile: DistributorCompanyProfile,
    transactions: List<TransactionRecord>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedPeriod by remember { mutableStateOf(CompanySalePeriod.DAILY) }

    val reportRows = remember(transactions, selectedPeriod) {
        buildCompanySaleRows(transactions, selectedPeriod)
    }

    val totalBills = remember(reportRows) { reportRows.sumOf { it.billCount } }
    val totalCtns = remember(reportRows) { reportRows.sumOf { it.totalCtns } }
    val totalPkts = remember(reportRows) { reportRows.sumOf { it.totalPkts } }
    val totalBdls = remember(reportRows) { reportRows.sumOf { it.totalBdls } }
    val totalKgs = remember(reportRows) { reportRows.sumOf { it.totalKgs } }
    val totalSales = remember(reportRows) { reportRows.sumOf { it.salesAmount } }
    val totalRecovery = remember(reportRows) { reportRows.sumOf { it.cashReceived } }
    val totalDue = (totalSales - totalRecovery).coerceAtLeast(0.0)
    val recoveryPct = if (totalSales > 0.0) ((totalRecovery / totalSales) * 100.0).toInt().coerceIn(0, 999) else 0

    val pdfProfile = remember(companyProfile) {
        DistributionProfile(
            name = companyProfile.companyName.ifBlank { "Company Sale Report" },
            address = companyProfile.address,
            city = companyProfile.city,
            mobile1 = "",
            mobile2 = "",
            logoPath = companyProfile.logoPath
        )
    }

    fun buildPdfFile(): java.io.File {
        val companyLogo = DistributorCompanyManager.loadLogoBitmapUncached(companyProfile.logoPath)
        val file = StyledSaleRecoveryPdfGenerator.generateSaleRecoveryPdf(
            context = context,
            profile = pdfProfile,
            rows = reportRows,
            periodLabel = selectedPeriod.label.uppercase(Locale.US),
            theme = SaleRecoveryPdfTheme.NAVY_COMPANY,
            includeChart = true,
            customLogoBitmap = companyLogo,
            filePrefix = selectedPeriod.pdfTag
        )
        companyLogo?.recycle()
        return file
    }

    fun buildCombinedPdfFile(): java.io.File =
        StyledSaleRecoveryPdfGenerator.generateCombinedCompanySaleRecoveryPdf(
            context = context,
            companyProfile = companyProfile,
            transactions = transactions
        )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("company_sale_report_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF0F2957), Color(0xFF1D4ED8))
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(TeaGold.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.BarChart,
                                contentDescription = null,
                                tint = TeaGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Company Sale Report",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${companyProfile.companyName.ifBlank { "Company" }} • Daily / Weekly / Monthly",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("company_sale_report_close_button")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close Report",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Body
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Period selector chips
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompanySalePeriod.entries.forEach { period ->
                                val selected = selectedPeriod == period
                                Surface(
                                    onClick = { selectedPeriod = period },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) Color(0xFF1D4ED8) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 0.75.dp,
                                        color = if (selected) TeaGold else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("company_sale_period_${period.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = period.label,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Executive Summary Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, Color(0xFF1D4ED8).copy(alpha = 0.28f)),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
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
                                    Text(
                                        text = "${selectedPeriod.label} Totals ($totalBills Bills)",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val badgeColor = when {
                                        totalSales <= 0.0 -> MaterialTheme.colorScheme.outline
                                        recoveryPct >= 80 -> Color(0xFF16A34A)
                                        recoveryPct >= 50 -> Color(0xFFD97706)
                                        else -> TeaRed
                                    }
                                    Surface(
                                        color = badgeColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Text(
                                            text = "$recoveryPct% Rec.",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CompanyReportKpiBox(
                                        label = "TOTAL SALE",
                                        value = formatRs(totalSales),
                                        color = Color(0xFF1D4ED8),
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompanyReportKpiBox(
                                        label = "RECOVERY",
                                        value = formatRs(totalRecovery),
                                        color = Color(0xFF16A34A),
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompanyReportKpiBox(
                                        label = "DUE",
                                        value = formatRs(totalDue),
                                        color = TeaRed,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Unit Totals Strip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    UnitMiniChip("CTN", "$totalCtns", TeaGreenPrimary, Modifier.weight(1f))
                                    UnitMiniChip("PKT", "$totalPkts", Color(0xFFB45309), Modifier.weight(1f))
                                    UnitMiniChip("BDL", "$totalBdls", Color(0xFF1E3A8A), Modifier.weight(1f))
                                    UnitMiniChip("KGS", formatNumberClean(totalKgs), Color(0xFF0F766E), Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Action Buttons Row (View PDF, Save PDF, WhatsApp)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (reportRows.isEmpty()) {
                                        Toast.makeText(context, "No sales found for PDF", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val file = buildPdfFile()
                                        ReportPdfGenerator.openPdfPreview(context, file)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("company_sale_view_pdf_button")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("View", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    if (reportRows.isEmpty()) {
                                        Toast.makeText(context, "No sales found to download", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val file = buildPdfFile()
                                        val saved = ReportPdfGenerator.savePdfToDownloads(
                                            context,
                                            file,
                                            "${selectedPeriod.pdfTag}.pdf"
                                        )
                                        Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenDark),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("company_sale_save_pdf_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    if (reportRows.isEmpty()) {
                                        Toast.makeText(context, "No sales found to share", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val file = buildPdfFile()
                                        WhatsAppShareHelper.sharePdfToWhatsApp(
                                            context = context,
                                            pdfFile = file,
                                            caption = "*${companyProfile.companyName.ifBlank { "Company" }}* - ${selectedPeriod.label} Sale Report\nSale: ${formatRs(totalSales)} | Recovery: ${formatRs(totalRecovery)} ($recoveryPct%) | Due: ${formatRs(totalDue)}",
                                            subject = "${selectedPeriod.pdfTag}.pdf"
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .testTag("company_sale_whatsapp_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            }
                        }
                    }

                    // Combined Daily + Weekly + Monthly Executive PDF Export button
                    item {
                        OutlinedButton(
                            onClick = {
                                if (transactions.none { it.type == "SALE" || it.type == "PAYMENT_IN" || it.type == "RECOVERY" }) {
                                    Toast.makeText(context, "No sales or recoveries found to export", Toast.LENGTH_SHORT).show()
                                } else {
                                    val file = buildCombinedPdfFile()
                                    val saved = ReportPdfGenerator.savePdfToDownloads(
                                        context,
                                        file,
                                        "Sale_Recovery_Daily_Weekly_Monthly.pdf"
                                    )
                                    Toast.makeText(context, "Saved D/W/M PDF: $saved", Toast.LENGTH_LONG).show()
                                    ReportPdfGenerator.openPdfPreview(context, file)
                                }
                            },
                            border = BorderStroke(1.dp, Color(0xFF1D4ED8).copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("company_sale_combined_pdf_button")
                        ) {
                            Icon(
                                Icons.Default.PictureAsPdf,
                                contentDescription = "Export Combined Daily Weekly Monthly PDF",
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Export Combined Daily • Weekly • Monthly PDF",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1D4ED8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Breakdown List Header
                    item {
                        Text(
                            text = "${selectedPeriod.label} Breakdown (${reportRows.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }

                    if (reportRows.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.InsertChartOutlined,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = "No company sales recorded yet",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Add a Sale or Recovery in the Company section to see ${selectedPeriod.label.lowercase()} totals here.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(reportRows, key = { "${selectedPeriod.name}_${it.sortKey}_${it.periodLabel}" }) { row ->
                            val rowPct = if (row.salesAmount > 0.0) {
                                ((row.cashReceived / row.salesAmount) * 100.0).toInt().coerceIn(0, 999)
                            } else 0
                            val rowAccent = when {
                                row.salesAmount <= 0.0 -> Color(0xFF16A34A)
                                rowPct >= 80 -> Color(0xFF16A34A)
                                rowPct >= 50 -> Color(0xFFD97706)
                                else -> TeaRed
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(rowAccent)
                                            )
                                            Text(
                                                text = row.periodLabel,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "${row.billCount} Bill(s) • $rowPct%",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = rowAccent
                                        )
                                    }

                                    Text(
                                        text = "${row.totalCtns} CTN • ${row.totalPkts} PKT • ${row.totalBdls} BDL • ${formatNumberClean(row.totalKgs)} KG",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Sale: ${formatRs(row.salesAmount)}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1D4ED8)
                                        )
                                        Text(
                                            text = "Rec: ${formatRs(row.cashReceived)}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF16A34A)
                                        )
                                        Text(
                                            text = "Due: ${formatRs(row.dueAmount)}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TeaRed
                                        )
                                    }

                                    LinearProgressIndicator(
                                        progress = { (rowPct / 100f).coerceIn(0f, 1f) },
                                        color = rowAccent,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp))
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

@Composable
private fun CompanyReportKpiBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.09f),
        border = BorderStroke(0.75.dp, color.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color,
                maxLines = 1
            )
            Text(
                text = value,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UnitMiniChip(
    unit: String,
    qty: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = unit,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = qty,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildCompanySaleRows(
    transactions: List<TransactionRecord>,
    period: CompanySalePeriod
): List<PeriodReportRow> {
    val relevant = transactions.filter {
        it.type == "SALE" || it.type == "PAYMENT_IN" || it.type == "RECOVERY"
    }
    if (relevant.isEmpty()) return emptyList()

    val dayFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
    val monthFmt = SimpleDateFormat("MMM yyyy", Locale.US)

    data class Bucket(
        val label: String,
        val sortKey: Long,
        var bills: Int = 0,
        var ctns: Int = 0,
        var pkts: Int = 0,
        var bdls: Int = 0,
        var kgs: Double = 0.0,
        var saleAmt: Double = 0.0,
        var recAmt: Double = 0.0
    )

    val map = linkedMapOf<String, Bucket>()
    for (tx in relevant) {
        val c = Calendar.getInstance().apply { timeInMillis = tx.date }
        val (key, label, sortKey) = when (period) {
            CompanySalePeriod.DAILY -> {
                c.set(Calendar.HOUR_OF_DAY, 0)
                c.set(Calendar.MINUTE, 0)
                c.set(Calendar.SECOND, 0)
                c.set(Calendar.MILLISECOND, 0)
                Triple(
                    "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}",
                    dayFmt.format(Date(c.timeInMillis)),
                    c.timeInMillis
                )
            }
            CompanySalePeriod.WEEKLY -> {
                val wk = c.get(Calendar.WEEK_OF_YEAR)
                val yr = c.get(Calendar.YEAR)
                c.set(Calendar.DAY_OF_WEEK, c.firstDayOfWeek)
                c.set(Calendar.HOUR_OF_DAY, 0)
                c.set(Calendar.MINUTE, 0)
                c.set(Calendar.SECOND, 0)
                c.set(Calendar.MILLISECOND, 0)
                Triple(
                    "$yr-W$wk",
                    "Week $wk (${dayFmt.format(Date(c.timeInMillis)).substring(0, 6)})",
                    c.timeInMillis
                )
            }
            CompanySalePeriod.MONTHLY -> {
                c.set(Calendar.DAY_OF_MONTH, 1)
                c.set(Calendar.HOUR_OF_DAY, 0)
                c.set(Calendar.MINUTE, 0)
                c.set(Calendar.SECOND, 0)
                c.set(Calendar.MILLISECOND, 0)
                Triple(
                    "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH)}",
                    monthFmt.format(Date(c.timeInMillis)),
                    c.timeInMillis
                )
            }
        }

        val bucket = map.getOrPut(key) { Bucket(label = label, sortKey = sortKey) }
        when (tx.type) {
            "SALE" -> {
                bucket.bills += 1
                bucket.saleAmt += tx.totalAmount
                bucket.recAmt += tx.paidAmount.coerceAtLeast(0.0)
                bucket.ctns += tx.items.sumOf { it.ctns }
                bucket.pkts += tx.items.sumOf { it.pkts }
                bucket.bdls += tx.items.sumOf { it.bdls }
                bucket.kgs += tx.items.sumOf { it.kgs }
            }
            "PAYMENT_IN", "RECOVERY" -> {
                bucket.recAmt += if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
            }
        }
    }

    return map.values
        .sortedByDescending { it.sortKey }
        .map { b ->
            PeriodReportRow(
                periodLabel = b.label,
                sortKey = b.sortKey,
                billCount = b.bills,
                totalCtns = b.ctns,
                totalPkts = b.pkts,
                totalBdls = b.bdls,
                totalKgs = b.kgs,
                salesAmount = b.saleAmt,
                purchaseAmount = 0.0,
                cashReceived = b.recAmt,
                discountAmount = 0.0,
                taxAmount = 0.0,
                dueAmount = (b.saleAmt - b.recAmt).coerceAtLeast(0.0)
            )
        }
}
