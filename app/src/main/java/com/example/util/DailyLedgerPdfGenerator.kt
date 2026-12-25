package com.example.util

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import com.example.R
import com.example.data.DailyLedgerDaySummary
import com.example.data.DailyLedgerEntryKind
import com.example.data.DistributionProfile
import com.example.data.DistributionProfileManager
import java.io.File
import java.io.FileOutputStream

object DailyLedgerPdfGenerator {

    private const val PAGE_WIDTH = 842
    private const val PAGE_HEIGHT = 595
    private const val MARGIN = 24f

    fun generateDailyLedgerPdf(
        context: Context,
        profile: DistributionProfile,
        day: DailyLedgerDaySummary
    ): File {
        val doc = PdfDocument()

        val emerald = Color.rgb(15, 46, 36)
        val emeraldMid = Color.rgb(27, 77, 62)
        val gold = Color.rgb(212, 175, 55)
        val softBg = Color.rgb(245, 249, 247)
        val zebra = Color.rgb(248, 250, 249)
        val borderCol = Color.rgb(210, 222, 216)
        val inkDark = Color.rgb(22, 34, 30)
        val inkMuted = Color.rgb(92, 110, 102)
        val greenCash = Color.rgb(21, 128, 61)
        val redCash = Color.rgb(185, 28, 28)
        val amberCredit = Color.rgb(180, 83, 9)

        val bannerPaint = Paint().apply { color = emerald; style = Paint.Style.FILL }
        val goldPaint = Paint().apply { color = gold; style = Paint.Style.FILL }
        val headerBarPaint = Paint().apply { color = emeraldMid; style = Paint.Style.FILL }
        val softBoxPaint = Paint().apply { color = softBg; style = Paint.Style.FILL }
        val zebraPaint = Paint().apply { color = zebra; style = Paint.Style.FILL }
        val whitePaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
        val borderPaint = Paint().apply { color = borderCol; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val totalFillPaint = Paint().apply { color = Color.rgb(232, 242, 237); style = Paint.Style.FILL }

        val titleWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 236, 228)
            textSize = 8.6f
        }
        val badgeGold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val metaRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(230, 242, 236)
            textSize = 8.4f
            textAlign = Paint.Align.RIGHT
        }
        val kpiLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 7.2f
            typeface = Typeface.DEFAULT_BOLD
        }
        val kpiValue = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 11.2f
            typeface = Typeface.DEFAULT_BOLD
        }
        val headText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 7.9f
            typeface = Typeface.DEFAULT_BOLD
        }
        val cellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 7.8f
        }
        val cellBold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 7.8f
            typeface = Typeface.DEFAULT_BOLD
        }
        val cellMuted = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 7.2f
        }

        val logoBmp = DistributionProfileManager.loadLogoBitmapUncached(profile.logoPath)
            ?: runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo) }.getOrNull()

        val tableLeft = MARGIN
        val tableRight = PAGE_WIDTH - MARGIN
        val tableW = tableRight - tableLeft

        val headers = arrayOf("TIME", "TYPE", "REF #", "PARTY / DETAILS", "CTN", "PKT", "KGS", "CASH IN", "CASH OUT", "CREDIT", "BALANCE")
        val weights = floatArrayOf(0.075f, 0.085f, 0.07f, 0.21f, 0.05f, 0.05f, 0.065f, 0.10f, 0.10f, 0.095f, 0.10f)
        val colX = FloatArray(weights.size + 1)
        colX[0] = tableLeft
        for (i in weights.indices) {
            colX[i + 1] = colX[i] + tableW * weights[i]
        }

        val entriesAsc = day.entries.asReversed()
        val rowH = 19f
        var rowIndex = 0
        var pageNum = 1

        do {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            var y = MARGIN

            // Banner
            val bannerH = if (pageNum == 1) 58f else 42f
            canvas.drawRect(tableLeft, y, tableRight, y + bannerH, bannerPaint)
            canvas.drawRect(tableLeft, y + bannerH, tableRight, y + bannerH + 2.8f, goldPaint)

            var txStart = tableLeft + 12f
            if (logoBmp != null && pageNum == 1) {
                val sz = 40f
                val lr = RectF(tableLeft + 10f, y + 9f, tableLeft + 10f + sz, y + 9f + sz)
                canvas.drawRoundRect(lr, 5f, 5f, whitePaint)
                canvas.drawBitmap(logoBmp, null, lr, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                txStart = tableLeft + 58f
            }

            val orgName = profile.name.trim().ifBlank { "Travel Khata Distribution" }
            canvas.drawText(orgName, txStart, y + (if (pageNum == 1) 24f else 20f), titleWhite)
            val subLine = listOf(profile.address, profile.city, profile.mobile1).filter { it.isNotBlank() }.joinToString(" • ")
            if (pageNum == 1 && subLine.isNotBlank()) {
                canvas.drawText(subLine, txStart, y + 39f, subWhite)
            }
            canvas.drawText("DAILY LEDGER REPORT", tableRight - 12f, y + (if (pageNum == 1) 24f else 20f), badgeGold)
            canvas.drawText("Date: ${day.dateLabel}  •  ${day.totalEntries} entries", tableRight - 12f, y + (if (pageNum == 1) 39f else 33f), metaRight)
            y += bannerH + 10f

            // Page 1 KPI strips: Cash Flow + Tea Quantities
            if (pageNum == 1) {
                val kpiGap = 7f
                val kpiCount = 6
                val kpiW = (tableW - kpiGap * (kpiCount - 1)) / kpiCount
                val kpiH = 40f
                val kpis = listOf(
                    Triple("CASH IN", formatRs(day.totalCashIn), greenCash),
                    Triple("CASH OUT", formatRs(day.totalCashOut), redCash),
                    Triple("NET CASH FLOW", formatRs(day.netCashFlow), if (day.netCashFlow >= 0.0) emeraldMid else redCash),
                    Triple("CREDIT DUE", formatRs(day.totalCreditDue), amberCredit),
                    Triple("CARTONS / PKTS", "${day.totalCtns} CTN • ${day.totalPkts} PKT", emerald),
                    Triple("TOTAL WEIGHT", "${formatNumberClean(day.totalKgs)} KG", emeraldMid)
                )
                for (i in kpis.indices) {
                    val kx = tableLeft + i * (kpiW + kpiGap)
                    val rect = RectF(kx, y, kx + kpiW, y + kpiH)
                    canvas.drawRoundRect(rect, 5f, 5f, softBoxPaint)
                    canvas.drawRoundRect(rect, 5f, 5f, borderPaint)
                    canvas.drawRect(kx, y, kx + kpiW, y + 2.5f, Paint().apply { color = kpis[i].third; style = Paint.Style.FILL })
                    canvas.drawText(kpis[i].first, kx + 7f, y + 14f, kpiLabel)
                    val valPaint = TextPaint(kpiValue).apply { color = kpis[i].third }
                    drawTextClipped(canvas, kpis[i].second, kx + 7f, kx + kpiW - 6f, y + 31f, valPaint)
                }
                y += kpiH + 10f
            }

            // Table header
            canvas.drawRect(tableLeft, y, tableRight, y + 20f, headerBarPaint)
            for (i in headers.indices) {
                val isRight = i >= 4
                if (isRight) {
                    drawTextRightClipped(canvas, headers[i], colX[i] + 3f, colX[i + 1] - 4f, y + 13.5f, headText)
                } else {
                    drawTextClipped(canvas, headers[i], colX[i] + 4f, colX[i + 1] - 3f, y + 13.5f, headText)
                }
            }
            y += 20f

            val maxY = PAGE_HEIGHT - 40f
            if (entriesAsc.isEmpty()) {
                canvas.drawRect(tableLeft, y, tableRight, y + 26f, borderPaint)
                canvas.drawText("No ledger transactions recorded on ${day.dateLabel}.", tableLeft + 10f, y + 16f, cellText)
                y += 26f
            } else {
                while (rowIndex < entriesAsc.size && y + rowH <= maxY) {
                    val e = entriesAsc[rowIndex]
                    if (rowIndex % 2 == 1) {
                        canvas.drawRect(tableLeft, y, tableRight, y + rowH, zebraPaint)
                    }
                    canvas.drawLine(tableLeft, y + rowH, tableRight, y + rowH, borderPaint)

                    val typeLabel = when (e.kind) {
                        DailyLedgerEntryKind.SALE -> "SALE"
                        DailyLedgerEntryKind.RECOVERY -> "RECOVERY"
                        DailyLedgerEntryKind.SALE_RETURN -> "RETURN"
                        DailyLedgerEntryKind.PURCHASE -> "PURCHASE"
                        DailyLedgerEntryKind.PAYMENT_OUT -> "PAY OUT"
                        DailyLedgerEntryKind.EXPENSE -> "EXPENSE"
                    }
                    val partyText = e.transaction.partyName.ifBlank { typeLabel }
                    val vals = arrayOf(
                        e.timeLabel,
                        typeLabel,
                        e.transaction.invoiceNo.ifBlank { "-" },
                        partyText,
                        if (e.ctns > 0) "${e.ctns}" else "-",
                        if (e.pkts > 0) "${e.pkts}" else "-",
                        if (e.kgs > 0.0) formatNumberClean(e.kgs) else "-",
                        if (e.cashIn > 0.0) formatRs(e.cashIn) else "-",
                        if (e.cashOut > 0.0) formatRs(e.cashOut) else "-",
                        if (e.creditAmount > 0.0) formatRs(e.creditAmount) else "-",
                        formatRs(e.runningBalance)
                    )
                    for (i in vals.indices) {
                        val p = when {
                            i == 7 && e.cashIn > 0.0 -> TextPaint(cellBold).apply { color = greenCash }
                            i == 8 && e.cashOut > 0.0 -> TextPaint(cellBold).apply { color = redCash }
                            i == 9 && e.creditAmount > 0.0 -> TextPaint(cellBold).apply { color = amberCredit }
                            i == 10 -> cellBold
                            i == 0 -> cellMuted
                            else -> cellText
                        }
                        if (i >= 4) {
                            drawTextRightClipped(canvas, vals[i], colX[i] + 3f, colX[i + 1] - 4f, y + 12.8f, p)
                        } else {
                            drawTextClipped(canvas, vals[i], colX[i] + 4f, colX[i + 1] - 3f, y + 12.8f, p)
                        }
                    }
                    y += rowH
                    rowIndex++
                }
            }

            // Totals row on final page
            if (rowIndex >= entriesAsc.size && y + 22f <= maxY + 12f) {
                canvas.drawRect(tableLeft, y, tableRight, y + 22f, totalFillPaint)
                canvas.drawRect(tableLeft, y, tableRight, y + 22f, borderPaint)
                drawTextClipped(canvas, "TOTALS (${day.totalEntries} entries)", colX[0] + 4f, colX[4] - 4f, y + 14.5f, cellBold)
                drawTextRightClipped(canvas, "${day.totalCtns}", colX[4] + 2f, colX[5] - 4f, y + 14.5f, cellBold)
                drawTextRightClipped(canvas, "${day.totalPkts}", colX[5] + 2f, colX[6] - 4f, y + 14.5f, cellBold)
                drawTextRightClipped(canvas, formatNumberClean(day.totalKgs), colX[6] + 2f, colX[7] - 4f, y + 14.5f, cellBold)
                drawTextRightClipped(canvas, formatRs(day.totalCashIn), colX[7] + 2f, colX[8] - 4f, y + 14.5f, TextPaint(cellBold).apply { color = greenCash })
                drawTextRightClipped(canvas, formatRs(day.totalCashOut), colX[8] + 2f, colX[9] - 4f, y + 14.5f, TextPaint(cellBold).apply { color = redCash })
                drawTextRightClipped(canvas, formatRs(day.totalCreditDue), colX[9] + 2f, colX[10] - 4f, y + 14.5f, TextPaint(cellBold).apply { color = amberCredit })
                drawTextRightClipped(canvas, formatRs(day.netCashFlow), colX[10] + 2f, colX[11] - 4f, y + 14.5f, cellBold)
            }

            // Footer
            val footerText = "Generated by Travel Khata  •  Daily Tea Distribution Ledger  •  Page $pageNum"
            canvas.drawText(footerText, tableLeft, PAGE_HEIGHT - 12f, cellMuted)

            doc.finishPage(page)
            pageNum++
        } while (rowIndex < entriesAsc.size)

        logoBmp?.recycle()

        val safeDate = day.dateLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(context.cacheDir, "Daily_Ledger_${safeDate}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun drawTextClipped(canvas: Canvas, text: String, xStart: Float, xEnd: Float, y: Float, paint: TextPaint) {
        val maxW = (xEnd - xStart).coerceAtLeast(8f)
        var s = text
        while (s.length > 1 && paint.measureText(s) > maxW) {
            s = s.dropLast(2) + "…"
        }
        canvas.drawText(s, xStart, y, paint)
    }

    private fun drawTextRightClipped(canvas: Canvas, text: String, xStart: Float, xEnd: Float, y: Float, paint: TextPaint) {
        val maxW = (xEnd - xStart).coerceAtLeast(8f)
        var s = text
        while (s.length > 1 && paint.measureText(s) > maxW) {
            s = s.dropLast(2) + "…"
        }
        val tw = paint.measureText(s)
        canvas.drawText(s, (xEnd - tw).coerceAtLeast(xStart), y, paint)
    }
}
