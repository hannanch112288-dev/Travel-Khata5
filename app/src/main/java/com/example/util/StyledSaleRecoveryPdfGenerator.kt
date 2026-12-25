package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import com.example.R
import com.example.data.DistributionProfile
import com.example.data.DistributionProfileManager
import com.example.data.DistributorCompanyManager
import com.example.data.DistributorCompanyProfile
import com.example.data.TransactionRecord
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

enum class SaleRecoveryPdfTheme {
    EMERALD_DISTRIBUTION,
    NAVY_COMPANY
}

data class SaleRecoveryPdfSection(
    val title: String,
    val periodTag: String,
    val rows: List<PeriodReportRow>
)

/**
 * Generates executive, publication-grade Daily / Weekly / Monthly Sale & Recovery PDFs
 * featuring dual logos, KPI summary cards, a Sales vs Recovery vector bar chart,
 * zebra-striped tables, inline Recovery % badges with progress bars, and grand totals.
 */
object StyledSaleRecoveryPdfGenerator {
    private const val PAGE_WIDTH = 842
    private const val PAGE_HEIGHT = 595
    private const val MARGIN = 24f

    fun generateSaleRecoveryPdf(
        context: Context,
        profile: DistributionProfile,
        rows: List<PeriodReportRow>,
        periodLabel: String,
        theme: SaleRecoveryPdfTheme = SaleRecoveryPdfTheme.EMERALD_DISTRIBUTION,
        subtitleOverride: String? = null,
        includeChart: Boolean = true,
        customLogoBitmap: Bitmap? = null,
        filePrefix: String? = null
    ): File {
        val doc = PdfDocument()
        val palette = createPalette(theme)
        val brandLogo = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo)
        }.getOrNull()
        val ownCustomLogo = customLogoBitmap == null
        val orgLogo = customLogoBitmap ?: DistributionProfileManager.loadLogoBitmapUncached(profile.logoPath)

        val cleanPeriod = periodLabel
            .replace("COMPANY_", "")
            .replace("_SALE", "")
            .replace("_", " ")
            .trim()
            .ifBlank { "SUMMARY" }

        val sections = listOf(
            SaleRecoveryPdfSection(
                title = "$cleanPeriod SALE & RECOVERY REPORT",
                periodTag = cleanPeriod,
                rows = rows
            )
        )

        drawSectionsToDocument(
            doc = doc,
            palette = palette,
            orgName = profile.name.trim().ifBlank { "Travel Khata" },
            orgLocation = listOf(profile.address, profile.city).filter { it.isNotBlank() }.joinToString(", "),
            orgContact = listOf(profile.mobile1, profile.mobile2).filter { it.isNotBlank() }.joinToString(" | "),
            reportHeaderTitle = "$cleanPeriod SALE & RECOVERY",
            subtitle = subtitleOverride ?: "Generated: ${formatInvoiceDate(System.currentTimeMillis())}  •  ${rows.size} period(s)",
            sections = sections,
            brandLogo = brandLogo,
            orgLogo = orgLogo,
            includeChart = includeChart
        )

        brandLogo?.recycle()
        if (ownCustomLogo) orgLogo?.recycle()

        val safeName = (filePrefix ?: "${cleanPeriod}_Sale_Recovery_Report")
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = createCacheFile(context, safeName)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Generates a single combined executive PDF packet containing Daily, Weekly,
     * and Monthly Sale & Recovery sections (with charts and grand totals per section).
     */
    fun generateCombinedCompanySaleRecoveryPdf(
        context: Context,
        companyProfile: DistributorCompanyProfile,
        transactions: List<TransactionRecord>,
        periodFilterLabel: String = "Daily • Weekly • Monthly"
    ): File {
        val doc = PdfDocument()
        val palette = createPalette(SaleRecoveryPdfTheme.NAVY_COMPANY)
        val brandLogo = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo)
        }.getOrNull()
        val companyLogo = DistributorCompanyManager.loadLogoBitmapUncached(companyProfile.logoPath)

        val dailyRows = buildSaleRecoveryRows(transactions, "DAILY")
        val weeklyRows = buildSaleRecoveryRows(transactions, "WEEKLY")
        val monthlyRows = buildSaleRecoveryRows(transactions, "MONTHLY")

        val sections = listOf(
            SaleRecoveryPdfSection("DAILY SALE & RECOVERY BREAKDOWN", "DAILY", dailyRows),
            SaleRecoveryPdfSection("WEEKLY SALE & RECOVERY BREAKDOWN", "WEEKLY", weeklyRows),
            SaleRecoveryPdfSection("MONTHLY SALE & RECOVERY BREAKDOWN", "MONTHLY", monthlyRows)
        )

        val orgName = companyProfile.companyName.trim().ifBlank { "Company Sale Report" }
        val orgLoc = listOf(companyProfile.address, companyProfile.city).filter { it.isNotBlank() }.joinToString(", ")

        drawSectionsToDocument(
            doc = doc,
            palette = palette,
            orgName = orgName,
            orgLocation = orgLoc,
            orgContact = "",
            reportHeaderTitle = "SALE & RECOVERY REPORT",
            subtitle = "$periodFilterLabel  •  Generated: ${formatInvoiceDate(System.currentTimeMillis())}",
            sections = sections,
            brandLogo = brandLogo,
            orgLogo = companyLogo,
            includeChart = true
        )

        brandLogo?.recycle()
        companyLogo?.recycle()

        val safeOrg = orgName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)
        val file = createCacheFile(context, "Sale_Recovery_DWM_${safeOrg}_${formatInvoiceDate(System.currentTimeMillis())}")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Groups transactions into Daily / Weekly / Monthly PeriodReportRow items sorted newest-first.
     */
    fun buildSaleRecoveryRows(
        transactions: List<TransactionRecord>,
        periodMode: String
    ): List<PeriodReportRow> {
        val relevant = transactions.filter {
            it.type == "SALE" || it.type == "PAYMENT_IN" || it.type == "RECOVERY"
        }
        if (relevant.isEmpty()) return emptyList()

        val dayFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val shortDayFmt = SimpleDateFormat("dd MMM", Locale.US)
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
            val (key, label, sortKey) = when (periodMode.uppercase(Locale.US)) {
                "WEEKLY" -> {
                    val wk = c.get(Calendar.WEEK_OF_YEAR)
                    val yr = c.get(Calendar.YEAR)
                    c.set(Calendar.DAY_OF_WEEK, c.firstDayOfWeek)
                    c.set(Calendar.HOUR_OF_DAY, 0)
                    c.set(Calendar.MINUTE, 0)
                    c.set(Calendar.SECOND, 0)
                    c.set(Calendar.MILLISECOND, 0)
                    Triple("$yr-W$wk", "Wk $wk (${shortDayFmt.format(Date(c.timeInMillis))})", c.timeInMillis)
                }
                "MONTHLY" -> {
                    c.set(Calendar.DAY_OF_MONTH, 1)
                    c.set(Calendar.HOUR_OF_DAY, 0)
                    c.set(Calendar.MINUTE, 0)
                    c.set(Calendar.SECOND, 0)
                    c.set(Calendar.MILLISECOND, 0)
                    Triple("${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH)}", monthFmt.format(Date(c.timeInMillis)), c.timeInMillis)
                }
                else -> {
                    c.set(Calendar.HOUR_OF_DAY, 0)
                    c.set(Calendar.MINUTE, 0)
                    c.set(Calendar.SECOND, 0)
                    c.set(Calendar.MILLISECOND, 0)
                    Triple("${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}", dayFmt.format(Date(c.timeInMillis)), c.timeInMillis)
                }
            }

            val b = map.getOrPut(key) { Bucket(label = label, sortKey = sortKey) }
            when (tx.type) {
                "SALE" -> {
                    b.bills += 1
                    b.saleAmt += tx.totalAmount
                    b.recAmt += tx.paidAmount.coerceAtLeast(0.0)
                    b.ctns += tx.items.sumOf { it.ctns }
                    b.pkts += tx.items.sumOf { it.pkts }
                    b.bdls += tx.items.sumOf { it.bdls }
                    b.kgs += tx.items.sumOf { it.kgs }
                }
                "PAYMENT_IN", "RECOVERY" -> {
                    b.recAmt += if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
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

    private data class PdfPalette(
        val primaryDark: Int,
        val primaryMid: Int,
        val gold: Int,
        val softFill: Int,
        val zebraFill: Int,
        val grid: Int,
        val inkDark: Int,
        val inkMuted: Int,
        val greenOk: Int,
        val amberWarn: Int,
        val redDue: Int,
        val saleBar: Int
    )

    private fun createPalette(theme: SaleRecoveryPdfTheme): PdfPalette = when (theme) {
        SaleRecoveryPdfTheme.NAVY_COMPANY -> PdfPalette(
            primaryDark = Color.rgb(15, 41, 87),
            primaryMid = Color.rgb(29, 78, 216),
            gold = Color.rgb(212, 175, 55),
            softFill = Color.rgb(235, 241, 252),
            zebraFill = Color.rgb(245, 248, 254),
            grid = Color.rgb(203, 213, 232),
            inkDark = Color.rgb(20, 29, 46),
            inkMuted = Color.rgb(79, 92, 114),
            greenOk = Color.rgb(22, 130, 68),
            amberWarn = Color.rgb(194, 108, 12),
            redDue = Color.rgb(185, 28, 28),
            saleBar = Color.rgb(29, 78, 216)
        )
        SaleRecoveryPdfTheme.EMERALD_DISTRIBUTION -> PdfPalette(
            primaryDark = Color.rgb(22, 62, 46),
            primaryMid = Color.rgb(38, 100, 74),
            gold = Color.rgb(212, 175, 55),
            softFill = Color.rgb(234, 243, 238),
            zebraFill = Color.rgb(245, 250, 247),
            grid = Color.rgb(200, 216, 207),
            inkDark = Color.rgb(22, 33, 27),
            inkMuted = Color.rgb(78, 94, 85),
            greenOk = Color.rgb(22, 130, 68),
            amberWarn = Color.rgb(194, 108, 12),
            redDue = Color.rgb(185, 28, 28),
            saleBar = Color.rgb(38, 100, 74)
        )
    }

    private fun drawSectionsToDocument(
        doc: PdfDocument,
        palette: PdfPalette,
        orgName: String,
        orgLocation: String,
        orgContact: String,
        reportHeaderTitle: String,
        subtitle: String,
        sections: List<SaleRecoveryPdfSection>,
        brandLogo: Bitmap?,
        orgLogo: Bitmap?,
        includeChart: Boolean
    ) {
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val headers = arrayOf(
            "#", "PERIOD", "BILLS", "CTN", "PKT", "BDL", "KG",
            "SALES (Rs)", "RECOVERY (Rs)", "DUE (Rs)", "REC %"
        )
        val weights = floatArrayOf(
            0.035f, 0.145f, 0.055f, 0.055f, 0.055f, 0.05f, 0.075f,
            0.14f, 0.145f, 0.135f, 0.11f
        )
        val rightCols = setOf(2, 3, 4, 5, 6, 7, 8, 9)
        val colX = FloatArray(weights.size + 1)
        colX[0] = left
        for (i in weights.indices) {
            colX[i + 1] = colX[i] + weights[i] * width
        }

        val headerH = 23f
        val rowH = 21f
        val footerReserveY = PAGE_HEIGHT - MARGIN - 16f

        // Compute total pages across all sections (each section starts cleanly on a new page)
        val sectionPageCounts = sections.map { section ->
            val chartH = if (includeChart && section.rows.size >= 2) 114f else 0f
            val firstStart = MARGIN + 60f + 10f + 58f + 10f + chartH + (if (chartH > 0f) 10f else 0f) + 18f + headerH
            val nextStart = MARGIN + 44f + 10f + 18f + headerH
            val maxContentY = footerReserveY - rowH - 8f
            val firstCap = ((maxContentY - firstStart) / rowH).toInt().coerceAtLeast(1)
            val nextCap = ((maxContentY - nextStart) / rowH).toInt().coerceAtLeast(1)
            if (section.rows.size <= firstCap) 1
            else 1 + ceil((section.rows.size - firstCap).toDouble() / nextCap).toInt()
        }
        val grandTotalPages = sectionPageCounts.sum().coerceAtLeast(1)

        var globalPageNum = 1

        sections.forEach { section ->
            val rows = section.rows
            val totalBills = rows.sumOf { it.billCount }
            val totalCtns = rows.sumOf { it.totalCtns }
            val totalPkts = rows.sumOf { it.totalPkts }
            val totalBdls = rows.sumOf { it.totalBdls }
            val totalKgs = rows.sumOf { it.totalKgs }
            val totalSales = rows.sumOf { it.salesAmount }
            val totalRecovery = rows.sumOf { it.cashReceived }
            val totalDue = (totalSales - totalRecovery).coerceAtLeast(0.0)
            val overallPct = if (totalSales > 0.0) ((totalRecovery / totalSales) * 100.0).toInt().coerceIn(0, 999) else 0

            val showChartHere = includeChart && rows.size >= 2
            var rowIndex = 0
            var sectionPageIdx = 0

            do {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, globalPageNum).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                // Subtle watermark
                if (brandLogo != null) {
                    val wmSize = 250f
                    val wmLeft = (PAGE_WIDTH - wmSize) / 2f
                    val wmTop = (PAGE_HEIGHT - wmSize) / 2f + 28f
                    val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 12 }
                    canvas.drawBitmap(brandLogo, null, RectF(wmLeft, wmTop, wmLeft + wmSize, wmTop + wmSize), wmPaint)
                }

                var y = MARGIN
                val isFirstPageOfSection = sectionPageIdx == 0
                val bannerH = if (isFirstPageOfSection) 60f else 44f

                drawHeaderBanner(
                    canvas = canvas,
                    palette = palette,
                    left = left,
                    right = right,
                    y = y,
                    bannerH = bannerH,
                    isCompact = !isFirstPageOfSection,
                    orgName = orgName,
                    orgLocation = orgLocation,
                    orgContact = orgContact,
                    reportTitle = if (sections.size > 1) "${section.periodTag} REPORT" else reportHeaderTitle,
                    subtitle = if (sections.size > 1) "$subtitle" else subtitle,
                    brandLogo = brandLogo,
                    orgLogo = orgLogo
                )
                y += bannerH + 10f

                if (isFirstPageOfSection) {
                    // Executive 5-Card KPI Deck
                    drawKpiDeck(
                        canvas = canvas,
                        palette = palette,
                        left = left,
                        right = right,
                        y = y,
                        height = 58f,
                        totalSales = totalSales,
                        totalRecovery = totalRecovery,
                        totalDue = totalDue,
                        overallPct = overallPct,
                        totalCtns = totalCtns,
                        totalPkts = totalPkts,
                        totalBdls = totalBdls,
                        totalKgs = totalKgs
                    )
                    y += 58f + 10f

                    // Vector Sales vs Recovery Comparison Chart
                    if (showChartHere) {
                        drawSalesRecoveryChart(
                            canvas = canvas,
                            palette = palette,
                            left = left,
                            right = right,
                            y = y,
                            height = 114f,
                            rows = rows.take(10).reversed(),
                            periodTag = section.periodTag
                        )
                        y += 114f + 10f
                    }
                }

                // Section label strip
                val secPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.primaryDark
                    textSize = 9.2f
                    typeface = Typeface.DEFAULT_BOLD
                }
                canvas.drawText(section.title, left + 2f, y + 11f, secPaint)
                val secMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.inkMuted
                    textSize = 8f
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(
                    "$totalBills bill(s)  •  ${rows.size} row(s)",
                    right - 2f,
                    y + 11f,
                    secMetaPaint
                )
                y += 18f

                // Table header
                drawTableHeader(canvas, palette, left, right, y, headerH, headers, colX, rightCols)
                y += headerH

                val maxContentY = footerReserveY - rowH - 8f
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.grid; style = Paint.Style.STROKE; strokeWidth = 0.7f }
                val zebraPaint = Paint().apply { color = palette.zebraFill; style = Paint.Style.FILL }
                val whitePaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
                val cellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkDark; textSize = 7.9f }
                val boldText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkDark; textSize = 7.9f; typeface = Typeface.DEFAULT_BOLD }

                while (rowIndex < rows.size && y + rowH <= maxContentY) {
                    val r = rows[rowIndex]
                    val rowPct = if (r.salesAmount > 0.0) ((r.cashReceived / r.salesAmount) * 100.0).toInt().coerceIn(0, 999) else 0
                    val rowAccent = pctColor(palette, r.salesAmount, rowPct)

                    canvas.drawRect(left, y, right, y + rowH, if (rowIndex % 2 == 1) zebraPaint else whitePaint)
                    canvas.drawRect(left, y, right, y + rowH, borderPaint)

                    val vals = arrayOf(
                        "${rowIndex + 1}",
                        r.periodLabel,
                        "${r.billCount}",
                        "${r.totalCtns}",
                        "${r.totalPkts}",
                        "${r.totalBdls}",
                        formatNumberClean(r.totalKgs),
                        formatRs(r.salesAmount),
                        formatRs(r.cashReceived),
                        formatRs(r.dueAmount),
                        "$rowPct%"
                    )

                    for (i in vals.indices) {
                        if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + rowH, borderPaint)
                        if (i == 10) {
                            drawInlinePctBadge(canvas, colX[i], colX[i + 1], y, rowH, rowPct, rowAccent)
                        } else {
                            val paintToUse = when (i) {
                                1 -> boldText
                                7 -> TextPaint(cellText).apply { color = palette.primaryDark; typeface = Typeface.DEFAULT_BOLD }
                                8 -> TextPaint(cellText).apply { color = palette.greenOk; typeface = Typeface.DEFAULT_BOLD }
                                9 -> TextPaint(cellText).apply { color = if (r.dueAmount > 0.01) palette.redDue else palette.inkMuted }
                                else -> cellText
                            }
                            if (i in rightCols) {
                                drawTextRightClipped(canvas, vals[i], colX[i] + 3f, colX[i + 1] - 4f, y + 13.5f, paintToUse)
                            } else {
                                drawTextClipped(canvas, vals[i], colX[i] + 4f, colX[i + 1] - 3f, y + 13.5f, paintToUse)
                            }
                        }
                    }

                    y += rowH
                    rowIndex++
                }

                if (rows.isEmpty()) {
                    canvas.drawRect(left, y, right, y + 28f, borderPaint)
                    canvas.drawText("No sales or recovery entries recorded for this period.", left + 12f, y + 17.5f, cellText)
                    y += 28f
                }

                // Grand Total Footer Row on last page of this section
                if (rowIndex >= rows.size) {
                    val totFill = Paint().apply { color = palette.softFill; style = Paint.Style.FILL }
                    val totBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primaryDark; style = Paint.Style.STROKE; strokeWidth = 1.2f }
                    val totH = rowH + 3f
                    canvas.drawRect(left, y, right, y + totH, totFill)
                    canvas.drawRect(left, y, right, y + totH, totBorder)
                    val totAccent = pctColor(palette, totalSales, overallPct)
                    val totVals = arrayOf(
                        "",
                        "GRAND TOTAL",
                        "$totalBills",
                        "$totalCtns",
                        "$totalPkts",
                        "$totalBdls",
                        formatNumberClean(totalKgs),
                        formatRs(totalSales),
                        formatRs(totalRecovery),
                        formatRs(totalDue),
                        "$overallPct%"
                    )
                    for (i in totVals.indices) {
                        if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + totH, borderPaint)
                        if (i == 10) {
                            drawInlinePctBadge(canvas, colX[i], colX[i + 1], y, totH, overallPct, totAccent)
                        } else if (totVals[i].isNotBlank()) {
                            val p = when (i) {
                                8 -> TextPaint(boldText).apply { color = palette.greenOk }
                                9 -> TextPaint(boldText).apply { color = if (totalDue > 0.01) palette.redDue else palette.inkDark }
                                else -> TextPaint(boldText).apply { color = palette.primaryDark }
                            }
                            if (i in rightCols) {
                                drawTextRightClipped(canvas, totVals[i], colX[i] + 3f, colX[i + 1] - 4f, y + 15f, p)
                            } else {
                                drawTextClipped(canvas, totVals[i], colX[i] + 4f, colX[i + 1] - 3f, y + 15f, p)
                            }
                        }
                    }
                }

                // Page Footer
                drawPageFooter(canvas, palette, left, right, orgName, globalPageNum, grandTotalPages)

                doc.finishPage(page)
                globalPageNum++
                sectionPageIdx++
            } while (rowIndex < rows.size)
        }
    }

    private fun drawHeaderBanner(
        canvas: Canvas,
        palette: PdfPalette,
        left: Float,
        right: Float,
        y: Float,
        bannerH: Float,
        isCompact: Boolean,
        orgName: String,
        orgLocation: String,
        orgContact: String,
        reportTitle: String,
        subtitle: String,
        brandLogo: Bitmap?,
        orgLogo: Bitmap?
    ) {
        val bgPaint = Paint().apply { color = palette.primaryDark; style = Paint.Style.FILL }
        val goldPaint = Paint().apply { color = palette.gold; style = Paint.Style.FILL }
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        val brandGoldText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.gold; textSize = if (isCompact) 9f else 10f; typeface = Typeface.DEFAULT_BOLD }
        val titleWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = if (isCompact) 13f else 15f; typeface = Typeface.DEFAULT_BOLD }
        val subLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 232, 242); textSize = 8f }
        val badgeTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.gold; textSize = if (isCompact) 11.5f else 13.5f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT }
        val badgeSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 235, 245); textSize = 8f; textAlign = Paint.Align.RIGHT }

        canvas.drawRoundRect(RectF(left, y, right, y + bannerH), 6f, 6f, bgPaint)
        canvas.drawRect(left, y + bannerH - 3f, right, y + bannerH, goldPaint)

        var textX = left + 12f
        if (brandLogo != null) {
            val sz = if (isCompact) 28f else 40f
            val r = RectF(left + 10f, y + (bannerH - sz - 3f) / 2f, left + 10f + sz, y + (bannerH - sz - 3f) / 2f + sz)
            canvas.drawRoundRect(r, 5f, 5f, whitePaint)
            canvas.drawBitmap(brandLogo, null, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            textX = r.right + 10f
        }

        canvas.drawText("TRAVEL KHATA", textX, y + (if (isCompact) 14f else 16f), brandGoldText)

        var orgTextX = textX
        if (orgLogo != null && !orgLogo.isRecycled) {
            val cs = if (isCompact) 17f else 22f
            val ct = y + (if (isCompact) 19f else 22f)
            val cr = RectF(textX, ct, textX + cs, ct + cs)
            canvas.drawRoundRect(cr, 4f, 4f, whitePaint)
            canvas.drawBitmap(orgLogo, null, cr, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            orgTextX = cr.right + 7f
        }
        canvas.drawText(orgName, orgTextX, y + (if (isCompact) 32f else 36f), titleWhite)

        if (!isCompact) {
            val metaLine = listOf(orgLocation, if (orgContact.isNotBlank()) "Ph: $orgContact" else "")
                .filter { it.isNotBlank() }
                .joinToString("  •  ")
            if (metaLine.isNotBlank()) {
                canvas.drawText(metaLine, orgTextX, y + 49f, subLight)
            }
        }

        canvas.drawText(reportTitle, right - 12f, y + (if (isCompact) 19f else 24f), badgeTitle)
        canvas.drawText(subtitle, right - 12f, y + (if (isCompact) 33f else 41f), badgeSub)
    }

    private fun drawKpiDeck(
        canvas: Canvas,
        palette: PdfPalette,
        left: Float,
        right: Float,
        y: Float,
        height: Float,
        totalSales: Double,
        totalRecovery: Double,
        totalDue: Double,
        overallPct: Int,
        totalCtns: Int,
        totalPkts: Int,
        totalBdls: Int,
        totalKgs: Double
    ) {
        val gap = 8f
        val count = 5
        val cardW = ((right - left) - gap * (count - 1)) / count
        val pctClr = pctColor(palette, totalSales, overallPct)

        val cards = listOf(
            Triple("TOTAL SALES", formatRs(totalSales), palette.primaryDark),
            Triple("RECOVERY", formatRs(totalRecovery), palette.greenOk),
            Triple("PENDING DUE", formatRs(totalDue), if (totalDue > 0.01) palette.redDue else palette.greenOk),
            Triple("RECOVERY %", "$overallPct%", pctClr),
            Triple("DISPATCH QTY", "$totalCtns C • $totalPkts P", palette.primaryMid)
        )

        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.zebraFill; style = Paint.Style.FILL }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.grid; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val lblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkMuted; textSize = 7.2f; typeface = Typeface.DEFAULT_BOLD }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkMuted; textSize = 7.1f }

        cards.forEachIndexed { idx, (lbl, valStr, accent) ->
            val cx = left + idx * (cardW + gap)
            val rect = RectF(cx, y, cx + cardW, y + height)
            canvas.drawRoundRect(rect, 6f, 6f, cardBg)
            canvas.drawRoundRect(rect, 6f, 6f, cardBorder)
            // Left accent stripe
            val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; style = Paint.Style.FILL }
            canvas.drawRoundRect(RectF(cx, y + 6f, cx + 3.5f, y + height - 6f), 2f, 2f, stripePaint)

            drawTextClipped(canvas, lbl, cx + 10f, cx + cardW - 6f, y + 16f, lblPaint)
            val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = if (idx == 4) 10.5f else 12.2f
                typeface = Typeface.DEFAULT_BOLD
            }
            drawTextClipped(canvas, valStr, cx + 10f, cx + cardW - 6f, y + 35f, valPaint)

            when (idx) {
                3 -> {
                    // Progress bar inside Recovery % KPI card
                    val barL = cx + 10f
                    val barR = cx + cardW - 10f
                    val barT = y + 43f
                    val barH = 5.5f
                    val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.grid; style = Paint.Style.FILL }
                    canvas.drawRoundRect(RectF(barL, barT, barR, barT + barH), 3f, 3f, trackP)
                    val ratio = (overallPct / 100f).coerceIn(0f, 1f)
                    if (ratio > 0f) {
                        canvas.drawRoundRect(
                            RectF(barL, barT, barL + (barR - barL) * ratio, barT + barH),
                            3f, 3f, stripePaint
                        )
                    }
                }
                4 -> {
                    drawTextClipped(
                        canvas,
                        "$totalBdls BDL • ${formatNumberClean(totalKgs)} KG",
                        cx + 10f, cx + cardW - 6f, y + 49f, subPaint
                    )
                }
                else -> {
                    val hint = when (idx) {
                        0 -> "Gross invoiced"
                        1 -> "Collected cash"
                        else -> if (totalDue > 0.01) "Receivable" else "All settled"
                    }
                    drawTextClipped(canvas, hint, cx + 10f, cx + cardW - 6f, y + 49f, subPaint)
                }
            }
        }
    }

    private fun drawSalesRecoveryChart(
        canvas: Canvas,
        palette: PdfPalette,
        left: Float,
        right: Float,
        y: Float,
        height: Float,
        rows: List<PeriodReportRow>,
        periodTag: String
    ) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.grid; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val gridLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(232, 238, 235); style = Paint.Style.STROKE; strokeWidth = 0.6f }
        val titleP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primaryDark; textSize = 8.4f; typeface = Typeface.DEFAULT_BOLD }
        val axisLbl = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkMuted; textSize = 6.7f; textAlign = Paint.Align.CENTER }
        val valLbl = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkMuted; textSize = 6.6f; textAlign = Paint.Align.RIGHT }
        val saleBarP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.saleBar; style = Paint.Style.FILL }
        val recBarP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.greenOk; style = Paint.Style.FILL }

        canvas.drawRoundRect(RectF(left, y, right, y + height), 6f, 6f, bg)
        canvas.drawRoundRect(RectF(left, y, right, y + height), 6f, 6f, border)

        canvas.drawText("$periodTag SALES vs RECOVERY TREND", left + 12f, y + 15f, titleP)

        // Legend top-right
        val legY = y + 11.5f
        canvas.drawRoundRect(RectF(right - 134f, legY - 5f, right - 125f, legY + 3f), 2f, 2f, saleBarP)
        canvas.drawText("Sales", right - 121f, legY + 2f, TextPaint(valLbl).apply { textAlign = Paint.Align.LEFT; textSize = 7.3f })
        canvas.drawRoundRect(RectF(right - 78f, legY - 5f, right - 69f, legY + 3f), 2f, 2f, recBarP)
        canvas.drawText("Recovery", right - 65f, legY + 2f, TextPaint(valLbl).apply { textAlign = Paint.Align.LEFT; textSize = 7.3f })

        val plotL = left + 58f
        val plotR = right - 14f
        val plotT = y + 24f
        val plotB = y + height - 20f
        val plotH = plotB - plotT
        val plotW = plotR - plotL

        val maxVal = rows.maxOf { maxOf(it.salesAmount, it.cashReceived) }.coerceAtLeast(1.0)
        // 3 horizontal gridlines (0%, 50%, 100%)
        listOf(0f, 0.5f, 1f).forEach { frac ->
            val gy = plotB - frac * plotH
            canvas.drawLine(plotL, gy, plotR, gy, gridLine)
            val tickTxt = compactAmount(maxVal * frac)
            canvas.drawText(tickTxt, plotL - 6f, gy + 2.5f, valLbl)
        }

        val slotW = plotW / rows.size.coerceAtLeast(1)
        val barW = (slotW * 0.28f).coerceIn(5f, 22f)
        val innerGap = 3f

        rows.forEachIndexed { idx, r ->
            val centerX = plotL + slotW * idx + slotW / 2f
            val sH = ((r.salesAmount / maxVal) * plotH).toFloat().coerceAtLeast(if (r.salesAmount > 0.0) 2f else 0f)
            val rH = ((r.cashReceived / maxVal) * plotH).toFloat().coerceAtLeast(if (r.cashReceived > 0.0) 2f else 0f)

            if (sH > 0f) {
                canvas.drawRoundRect(
                    RectF(centerX - barW - innerGap / 2f, plotB - sH, centerX - innerGap / 2f, plotB),
                    3f, 3f, saleBarP
                )
            }
            if (rH > 0f) {
                canvas.drawRoundRect(
                    RectF(centerX + innerGap / 2f, plotB - rH, centerX + innerGap / 2f + barW, plotB),
                    3f, 3f, recBarP
                )
            }
            val shortLbl = r.periodLabel.let { if (it.length > 9) it.take(8) + "…" else it }
            canvas.drawText(shortLbl, centerX, plotB + 11f, axisLbl)
        }
    }

    private fun drawTableHeader(
        canvas: Canvas,
        palette: PdfPalette,
        left: Float,
        right: Float,
        y: Float,
        headerH: Float,
        headers: Array<String>,
        colX: FloatArray,
        rightCols: Set<Int>
    ) {
        val fill = Paint().apply { color = palette.primaryDark; style = Paint.Style.FILL }
        val goldRule = Paint().apply { color = palette.gold; style = Paint.Style.FILL }
        val divWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(65, 255, 255, 255); strokeWidth = 0.7f }
        val textP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 7.7f; typeface = Typeface.DEFAULT_BOLD }

        canvas.drawRect(left, y, right, y + headerH, fill)
        canvas.drawRect(left, y + headerH - 1.5f, right, y + headerH, goldRule)
        for (i in headers.indices) {
            if (i > 0) canvas.drawLine(colX[i], y + 3f, colX[i], y + headerH - 3f, divWhite)
            if (i in rightCols) {
                drawTextRightClipped(canvas, headers[i], colX[i] + 3f, colX[i + 1] - 4f, y + 14.5f, textP)
            } else if (i == 10) {
                val tw = textP.measureText(headers[i])
                val cx = (colX[i] + colX[i + 1] - tw) / 2f
                canvas.drawText(headers[i], cx, y + 14.5f, textP)
            } else {
                drawTextClipped(canvas, headers[i], colX[i] + 4f, colX[i + 1] - 3f, y + 14.5f, textP)
            }
        }
    }

    private fun drawInlinePctBadge(
        canvas: Canvas,
        xStart: Float,
        xEnd: Float,
        y: Float,
        rowH: Float,
        pct: Int,
        color: Int
    ) {
        val padX = 5f
        val barL = xStart + padX
        val barR = xEnd - padX
        val trackY = y + rowH - 6.5f
        val trackH = 3.5f

        val txtP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = 7.6f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("$pct%", (xStart + xEnd) / 2f, y + 11f, txtP)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(45, Color.red(color), Color.green(color), Color.blue(color))
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(barL, trackY, barR, trackY + trackH), 2f, 2f, trackPaint)
        val frac = (pct / 100f).coerceIn(0f, 1f)
        if (frac > 0f) {
            canvas.drawRoundRect(RectF(barL, trackY, barL + (barR - barL) * frac, trackY + trackH), 2f, 2f, fillPaint)
        }
    }

    private fun drawPageFooter(
        canvas: Canvas,
        palette: PdfPalette,
        left: Float,
        right: Float,
        orgName: String,
        pageNum: Int,
        totalPages: Int
    ) {
        val rulePaint = Paint().apply { color = palette.grid; strokeWidth = 0.7f }
        canvas.drawLine(left, PAGE_HEIGHT - 20f, right, PAGE_HEIGHT - 20f, rulePaint)
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkMuted; textSize = 7.6f }
        canvas.drawText("Travel Khata  •  $orgName", left, PAGE_HEIGHT - 9.5f, muted)
        val center = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.inkMuted; textSize = 7.3f; textAlign = Paint.Align.CENTER }
        canvas.drawText("Sale & Recovery Statement  •  Auto-Generated", PAGE_WIDTH / 2f, PAGE_HEIGHT - 9.5f, center)
        val rightP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primaryDark
            textSize = 8f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Page $pageNum of $totalPages", right, PAGE_HEIGHT - 9.5f, rightP)
    }

    private fun pctColor(palette: PdfPalette, sale: Double, pct: Int): Int = when {
        sale <= 0.0 -> palette.inkMuted
        pct >= 80 -> palette.greenOk
        pct >= 50 -> palette.amberWarn
        else -> palette.redDue
    }

    private fun compactAmount(value: Double): String = when {
        value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        value >= 1_000 -> String.format(Locale.US, "%.0fk", value / 1_000.0)
        else -> String.format(Locale.US, "%.0f", value)
    }

    private fun createCacheFile(context: Context, name: String): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safe = name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "sale_recovery_report" }
        return File(dir, "$safe.pdf")
    }

    private fun drawTextClipped(canvas: Canvas, text: String, xStart: Float, xEnd: Float, y: Float, paint: TextPaint) {
        val maxW = (xEnd - xStart).coerceAtLeast(10f)
        var s = text
        while (s.length > 1 && paint.measureText(s) > maxW) {
            s = s.dropLast(2) + "…"
        }
        canvas.drawText(s, xStart, y, paint)
    }

    private fun drawTextRightClipped(canvas: Canvas, text: String, xStart: Float, xEnd: Float, y: Float, paint: TextPaint) {
        val maxW = (xEnd - xStart).coerceAtLeast(10f)
        var s = text
        while (s.length > 1 && paint.measureText(s) > maxW) {
            s = s.dropLast(2) + "…"
        }
        val tw = paint.measureText(s)
        canvas.drawText(s, (xEnd - tw).coerceAtLeast(xStart), y, paint)
    }
}
