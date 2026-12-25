package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.DistributionProfile
import com.example.data.DistributionProfileManager
import com.example.data.DistributionSummaryData
import com.example.data.DistributorCompanyManager
import com.example.data.DistributorCompanyProfile
import com.example.data.Party
import com.example.data.ProfitAndLossReport
import com.example.data.TeaItem
import com.example.data.TransactionRecord
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PeriodReportRow(
    val periodLabel: String,
    val sortKey: Long,
    val billCount: Int,
    val totalCtns: Int,
    val totalPkts: Int,
    val totalBdls: Int,
    val totalKgs: Double,
    val salesAmount: Double,
    val purchaseAmount: Double,
    val cashReceived: Double,
    val discountAmount: Double,
    val taxAmount: Double,
    val dueAmount: Double
)

object ReportPdfGenerator {
    private const val PAGE_WIDTH = 842
    private const val PAGE_HEIGHT = 595
    private const val MARGIN = 24f

    /**
     * Saves a generated PDF directly to the user's Downloads/TravelKhata folder
     * without requiring legacy storage permissions.
     */
    fun savePdfToDownloads(context: Context, sourceFile: File, displayFileName: String): String {
        val cleanName = if (displayFileName.endsWith(".pdf", ignoreCase = true)) {
            displayFileName
        } else {
            "$displayFileName.pdf"
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/TravelKhata")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Downloads/TravelKhata/$cleanName"
            } else {
                sourceFile.name
            }
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "TravelKhata"
            ).apply { mkdirs() }
            val dest = File(dir, cleanName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { out ->
                    input.copyTo(out)
                }
            }
            "Downloads/TravelKhata/$cleanName"
        }
    }

    fun sharePdfFile(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF"))
    }

    fun openPdfPreview(context: Context, pdfFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "View PDF"))
        } catch (_: Exception) {
            sharePdfFile(context, pdfFile, pdfFile.nameWithoutExtension)
        }
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
            .build()
        printManager.print(jobName, adapter, attrs)
    }

    private fun createCacheFile(context: Context, name: String): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safe = name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "report" }
        return File(dir, "$safe.pdf")
    }

    // 1. Executive Shops / Party Ledger PDF Report (Single Shop or All Shops Summary)
    fun generatePartyLedgerPdf(
        context: Context,
        profile: DistributionProfile,
        party: Party?,
        allParties: List<Party>,
        transactions: List<TransactionRecord>,
        periodLabel: String = "All Time",
        openingBalanceOverride: Double? = null
    ): File {
        val doc = PdfDocument()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val emeraldDark = Color.rgb(27, 67, 50)
        val emeraldPrimary = Color.rgb(45, 106, 79)
        val goldColor = Color.rgb(212, 175, 55)
        val softFill = Color.rgb(235, 242, 238)
        val zebraFill = Color.rgb(246, 250, 247)
        val gridColor = Color.rgb(203, 216, 208)
        val inkDark = Color.rgb(23, 33, 27)
        val inkMuted = Color.rgb(79, 94, 85)
        val redDue = Color.rgb(185, 28, 28)
        val greenOk = Color.rgb(22, 130, 68)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gridColor
            style = Paint.Style.STROKE
            strokeWidth = 0.85f
        }
        val boldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emeraldDark
            style = Paint.Style.STROKE
            strokeWidth = 1.25f
        }
        val emeraldFillPaint = Paint().apply { color = emeraldDark; style = Paint.Style.FILL }
        val goldFillPaint = Paint().apply { color = goldColor; style = Paint.Style.FILL }
        val softFillPaint = Paint().apply { color = softFill; style = Paint.Style.FILL }
        val zebraFillPaint = Paint().apply { color = zebraFill; style = Paint.Style.FILL }
        val whiteFillPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }

        val bannerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val bannerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 238, 230)
            textSize = 8.8f
        }
        val docBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val docMetaRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(230, 240, 234)
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }
        val sectionLblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emeraldPrimary
            textSize = 7.8f
            typeface = Typeface.DEFAULT_BOLD
        }
        val headerWhiteText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.2f
            typeface = Typeface.DEFAULT_BOLD
        }
        val cellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 8.1f
        }
        val boldCellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 8.2f
            typeface = Typeface.DEFAULT_BOLD
        }
        val mutedCellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 7.8f
        }

        val logoBmp = DistributionProfileManager.loadLogoBitmapUncached(profile.logoPath)
            ?: runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo) }.getOrNull()
        val watermarkBmp = runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo) }.getOrNull()

        val sortedTx = transactions.sortedBy { it.date }
        val startBalance = openingBalanceOverride ?: (party?.openingBalance ?: 0.0)

        val headers: Array<String>
        val weights: FloatArray
        val rightAlignedCols: Set<Int>
        val colColors: Map<Int, Int>
        val rows = mutableListOf<Array<String>>()
        val footer: Array<String>

        data class KpiBox(val label: String, val value: String, val color: Int)
        val kpis: List<KpiBox>
        val accountHeading: String
        val accountName: String
        val accountMetaLine1: String
        val accountMetaLine2: String

        if (party != null) {
            headers = arrayOf("#", "DATE", "REF #", "TYPE", "ITEMS / PARTICULARS", "DEBIT (Rs)", "CREDIT (Rs)", "BALANCE (Rs)")
            weights = floatArrayOf(0.045f, 0.11f, 0.095f, 0.105f, 0.275f, 0.12f, 0.12f, 0.13f)
            rightAlignedCols = setOf(5, 6, 7)
            colColors = mapOf(5 to emeraldDark, 6 to greenOk)

            var running = startBalance
            var totalDebit = 0.0
            var totalCredit = 0.0

            sortedTx.forEachIndexed { idx, tx ->
                val debit = when (tx.type) {
                    "SALE" -> tx.totalAmount
                    "PAYMENT_OUT" -> tx.paidAmount
                    else -> 0.0
                }
                val credit = when (tx.type) {
                    "SALE" -> tx.paidAmount
                    "SALE_RETURN" -> (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                    "PAYMENT_IN", "RECOVERY" -> if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
                    "PURCHASE" -> (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                    else -> 0.0
                }
                totalDebit += debit
                totalCredit += credit
                running += (debit - credit)

                val typeLabel = when (tx.type) {
                    "SALE" -> "Sale Bill"
                    "SALE_RETURN" -> "Sale Return"
                    "PAYMENT_IN", "RECOVERY" -> "Recovery"
                    "PURCHASE" -> "Purchase"
                    "PAYMENT_OUT" -> "Cash Out"
                    else -> tx.type
                }
                val details = tx.items.joinToString(", ") { item ->
                    val qtyParts = listOfNotNull(
                        item.ctns.takeIf { it > 0 }?.let { "${it}C" },
                        item.pkts.takeIf { it > 0 }?.let { "${it}P" },
                        item.bdls.takeIf { it > 0 }?.let { "${it}B" },
                        item.kgs.takeIf { it > 0.0 }?.let { "${formatNumberClean(it)}KG" }
                    ).joinToString("/")
                    if (qtyParts.isNotBlank()) "${item.itemName} ($qtyParts)" else item.itemName
                }.ifBlank { tx.notes.ifBlank { "-" } }

                rows.add(
                    arrayOf(
                        "${idx + 1}",
                        formatInvoiceDate(tx.date),
                        tx.invoiceNo.ifBlank { "-" },
                        typeLabel,
                        details,
                        if (debit > 0.0) formatRs(debit) else "-",
                        if (credit > 0.0) formatRs(credit) else "-",
                        formatRs(running)
                    )
                )
            }

            val totalSales = sortedTx.filter { it.type == "SALE" }.sumOf { it.totalAmount }
            val closingBal = if (periodLabel.equals("All Time", ignoreCase = true) && sortedTx.isNotEmpty()) {
                party.currentBalance
            } else {
                running
            }
            footer = arrayOf(
                "",
                "TOTAL",
                "",
                "${sortedTx.size} entries",
                if (startBalance != 0.0) "Opening / B/F: ${formatRs(startBalance)}" else "",
                formatRs(totalDebit),
                formatRs(totalCredit),
                formatRs(closingBal)
            )
            kpis = listOf(
                KpiBox(if (periodLabel.equals("All Time", true)) "Opening" else "Opening / B/F", formatRs(startBalance), inkDark),
                KpiBox("Total Sales", formatRs(totalSales), emeraldDark),
                KpiBox("Recovered", formatRs(totalCredit), greenOk),
                KpiBox(
                    if (closingBal < -0.01) "Payable / Adv." else "Balance Due",
                    formatRs(kotlin.math.abs(closingBal)),
                    if (closingBal > 0.01) redDue else greenOk
                )
            )
            accountHeading = "SHOP / PARTY ACCOUNT"
            accountName = party.name
            accountMetaLine1 = listOf(
                party.phone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
                party.town.takeIf { it.isNotBlank() }?.let { "Town: $it" }
            ).filterNotNull().joinToString("   •   ").ifBlank { "Phone: -" }
            accountMetaLine2 = party.address.ifBlank { "Customer Khata Statement" }
        } else {
            headers = arrayOf("#", "SHOP NAME", "TYPE", "PHONE", "TOWN / AREA", "OPENING (Rs)", "CURRENT BAL", "STATUS")
            weights = floatArrayOf(0.05f, 0.25f, 0.11f, 0.15f, 0.16f, 0.11f, 0.11f, 0.06f)
            rightAlignedCols = setOf(5, 6)
            colColors = emptyMap()

            allParties.forEachIndexed { idx, p ->
                val status = when {
                    p.currentBalance > 0.01 -> "Due"
                    p.currentBalance < -0.01 -> "Adv."
                    else -> "Clear"
                }
                rows.add(
                    arrayOf(
                        "${idx + 1}",
                        p.name,
                        p.partyType.ifBlank { "Shop" },
                        p.phone.ifBlank { "-" },
                        p.town.ifBlank { p.address.ifBlank { "-" } },
                        formatRs(p.openingBalance),
                        formatRs(p.currentBalance),
                        status
                    )
                )
            }
            val totalOpen = allParties.sumOf { it.openingBalance }
            val totalReceivable = allParties.filter { it.currentBalance > 0 }.sumOf { it.currentBalance }
            val totalPayable = allParties.filter { it.currentBalance < 0 }.sumOf { -it.currentBalance }
            val net = allParties.sumOf { it.currentBalance }
            footer = arrayOf("", "TOTAL (${allParties.size} Shops)", "", "", "", formatRs(totalOpen), formatRs(net), "")
            kpis = listOf(
                KpiBox("Total Shops", "${allParties.size}", emeraldDark),
                KpiBox("Receivable", formatRs(totalReceivable), redDue),
                KpiBox("Payable", formatRs(totalPayable), greenOk),
                KpiBox("Net Balance", formatRs(net), if (net > 0.01) redDue else greenOk)
            )
            accountHeading = "SHOPS LEDGER SUMMARY"
            accountName = "All Registered Shops (${allParties.size})"
            accountMetaLine1 = "Period: $periodLabel"
            accountMetaLine2 = "Generated: ${formatInvoiceDate(System.currentTimeMillis())}"
        }

        val colX = FloatArray(weights.size + 1)
        colX[0] = left
        for (i in weights.indices) {
            colX[i + 1] = colX[i] + weights[i] * width
        }

        val headerH = 24f
        val rowH = 21f
        val maxContentY = PAGE_HEIGHT - MARGIN - rowH - 22f

        // Compute total pages first for "Page X of Y"
        val firstPageStartY = MARGIN + 56f + 8f + 54f + 10f + headerH
        val nextPageStartY = MARGIN + 44f + 8f + headerH
        val firstPageCapacity = ((maxContentY - firstPageStartY) / rowH).toInt().coerceAtLeast(1)
        val nextPageCapacity = ((maxContentY - nextPageStartY) / rowH).toInt().coerceAtLeast(1)
        val totalPages = if (rows.size <= firstPageCapacity) {
            1
        } else {
            1 + kotlin.math.ceil((rows.size - firstPageCapacity).toDouble() / nextPageCapacity).toInt()
        }

        var pageNum = 1
        var rowIndex = 0
        val reportHeading = if (party != null) "SHOPS LEDGER REPORT" else "ALL SHOPS LEDGER"

        do {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            if (watermarkBmp != null) {
                val wmSize = 270f
                val wmLeft = (PAGE_WIDTH - wmSize) / 2f
                val wmTop = (PAGE_HEIGHT - wmSize) / 2f + 20f
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 14 }
                canvas.drawBitmap(watermarkBmp, null, RectF(wmLeft, wmTop, wmLeft + wmSize, wmTop + wmSize), wmPaint)
            }

            var y = MARGIN
            val bannerH = if (pageNum == 1) 56f else 42f
            canvas.drawRect(left, y, right, y + bannerH, emeraldFillPaint)
            canvas.drawRect(left, y + bannerH, right, y + bannerH + 3f, goldFillPaint)

            var textStartX = left + 12f
            if (logoBmp != null) {
                val lSize = if (pageNum == 1) 38f else 28f
                val lTop = y + (bannerH - lSize) / 2f
                val logoRect = RectF(left + 10f, lTop, left + 10f + lSize, lTop + lSize)
                canvas.drawRoundRect(logoRect, 6f, 6f, whiteFillPaint)
                canvas.drawBitmap(logoBmp, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                textStartX = left + 18f + lSize
            }
            val bizName = profile.name.ifBlank { "Travel Khata" }
            if (pageNum == 1) {
                canvas.drawText(bizName, textStartX, y + 23f, bannerTitlePaint)
                val addr = listOf(profile.address, profile.city).filter { it.isNotBlank() }.joinToString(", ")
                val phones = listOf(profile.mobile1, profile.mobile2).filter { it.isNotBlank() }.joinToString(" | ")
                val infoLine = listOf(addr, if (phones.isNotBlank()) "Ph: $phones" else "").filter { it.isNotBlank() }.joinToString("  •  ")
                if (infoLine.isNotBlank()) {
                    canvas.drawText(infoLine, textStartX, y + 39f, bannerSubPaint)
                }
                canvas.drawText(reportHeading, right - 12f, y + 23f, docBadgePaint)
                canvas.drawText("Period: $periodLabel  •  ${formatInvoiceDate(System.currentTimeMillis())}", right - 12f, y + 40f, docMetaRightPaint)
            } else {
                canvas.drawText("$bizName  —  $reportHeading", textStartX, y + 26f, bannerTitlePaint)
                canvas.drawText(party?.name ?: "All Shops", right - 12f, y + 26f, docMetaRightPaint)
            }
            y += bannerH + 10f

            if (pageNum == 1) {
                val metaH = 54f
                val splitX = left + width * 0.42f
                canvas.drawRect(left, y, splitX, y + metaH, whiteFillPaint)
                canvas.drawRect(splitX, y, right, y + metaH, softFillPaint)
                canvas.drawRect(left, y, right, y + metaH, borderPaint)
                canvas.drawLine(splitX, y, splitX, y + metaH, borderPaint)

                canvas.drawText(accountHeading, left + 10f, y + 13f, sectionLblPaint)
                drawTextClipped(canvas, accountName, left + 10f, splitX - 8f, y + 28f, TextPaint(boldCellText).apply { textSize = 11.5f })
                drawTextClipped(canvas, accountMetaLine1, left + 10f, splitX - 8f, y + 40f, mutedCellText)
                drawTextClipped(canvas, accountMetaLine2, left + 10f, splitX - 8f, y + 50f, mutedCellText)

                val kpiWidth = (right - splitX) / kpis.size
                kpis.forEachIndexed { idx, kpi ->
                    val kx = splitX + idx * kpiWidth
                    if (idx > 0) canvas.drawLine(kx, y, kx, y + metaH, borderPaint)
                    drawTextClipped(canvas, kpi.label.uppercase(), kx + 8f, kx + kpiWidth - 6f, y + 16f, sectionLblPaint)
                    drawTextClipped(
                        canvas,
                        kpi.value,
                        kx + 8f,
                        kx + kpiWidth - 6f,
                        y + 37f,
                        TextPaint(boldCellText).apply { textSize = 11f; color = kpi.color }
                    )
                }
                y += metaH + 10f
            }

            // Table Header
            canvas.drawRect(left, y, right, y + headerH, emeraldFillPaint)
            val dividerWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255); strokeWidth = 0.8f }
            for (i in headers.indices) {
                if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + headerH, dividerWhite)
                if (i in rightAlignedCols) {
                    drawTextRightClipped(canvas, headers[i], colX[i] + 4f, colX[i + 1] - 5f, y + 15.5f, headerWhiteText)
                } else {
                    drawTextClipped(canvas, headers[i], colX[i] + 5f, colX[i + 1] - 4f, y + 15.5f, headerWhiteText)
                }
            }
            y += headerH

            while (rowIndex < rows.size && y + rowH <= maxContentY) {
                val r = rows[rowIndex]
                canvas.drawRect(left, y, right, y + rowH, if (rowIndex % 2 == 1) zebraFillPaint else whiteFillPaint)
                canvas.drawRect(left, y, right, y + rowH, borderPaint)
                for (i in r.indices) {
                    if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + rowH, borderPaint)
                    val p = colColors[i]?.let { c -> TextPaint(if (i == r.lastIndex) boldCellText else cellText).apply { color = c } }
                        ?: if (i == r.lastIndex || i == 1) boldCellText else cellText
                    if (i in rightAlignedCols) {
                        drawTextRightClipped(canvas, r[i], colX[i] + 4f, colX[i + 1] - 5f, y + 13.5f, p)
                    } else {
                        drawTextClipped(canvas, r[i], colX[i] + 5f, colX[i + 1] - 4f, y + 13.5f, p)
                    }
                }
                y += rowH
                rowIndex++
            }

            if (rows.isEmpty()) {
                canvas.drawRect(left, y, right, y + 28f, borderPaint)
                canvas.drawText("No transactions recorded for this period.", left + 12f, y + 17.5f, mutedCellText)
                y += 28f
            }

            if (rowIndex >= rows.size) {
                canvas.drawRect(left, y, right, y + rowH + 3f, softFillPaint)
                canvas.drawRect(left, y, right, y + rowH + 3f, boldBorderPaint)
                for (i in footer.indices) {
                    if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + rowH + 3f, borderPaint)
                    if (footer[i].isNotBlank()) {
                        if (i in rightAlignedCols) {
                            drawTextRightClipped(canvas, footer[i], colX[i] + 4f, colX[i + 1] - 5f, y + 15f, boldCellText)
                        } else {
                            drawTextClipped(canvas, footer[i], colX[i] + 5f, colX[i + 1] - 4f, y + 15f, boldCellText)
                        }
                    }
                }
            }

            val footerTxtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMuted; textSize = 8f }
            canvas.drawText("Travel Khata  •  Official Shops Ledger Report", left, PAGE_HEIGHT - 10f, footerTxtPaint)
            val rightFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = emeraldPrimary
                textSize = 8.2f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Page $pageNum of $totalPages", right, PAGE_HEIGHT - 10f, rightFooterPaint)

            doc.finishPage(page)
            pageNum++
        } while (rowIndex < rows.size)

        logoBmp?.recycle()
        watermarkBmp?.recycle()

        val fileName = if (party != null) "Shops_Ledger_${party.name}" else "All_Shops_Ledger"
        val file = createCacheFile(context, fileName)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    // 1b. Executive Distributor Ledger PDF with Travel Khata + Logo on Top above Company Name & Logo
    fun generateDistributorLedgerPdf(
        context: Context,
        companyProfile: DistributorCompanyProfile,
        distributor: Party?,
        transactions: List<TransactionRecord>,
        periodLabel: String = "All Time",
        openingBalanceOverride: Double? = null
    ): File {
        val doc = PdfDocument()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val emeraldDark = Color.rgb(27, 67, 50)
        val emeraldPrimary = Color.rgb(45, 106, 79)
        val goldColor = Color.rgb(212, 175, 55)
        val softFill = Color.rgb(235, 242, 238)
        val zebraFill = Color.rgb(246, 250, 247)
        val gridColor = Color.rgb(203, 216, 208)
        val inkDark = Color.rgb(23, 33, 27)
        val inkMuted = Color.rgb(79, 94, 85)
        val redDue = Color.rgb(185, 28, 28)
        val greenOk = Color.rgb(22, 130, 68)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gridColor; style = Paint.Style.STROKE; strokeWidth = 0.85f }
        val boldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = emeraldDark; style = Paint.Style.STROKE; strokeWidth = 1.25f }
        val emeraldFillPaint = Paint().apply { color = emeraldDark; style = Paint.Style.FILL }
        val goldFillPaint = Paint().apply { color = goldColor; style = Paint.Style.FILL }
        val softFillPaint = Paint().apply { color = softFill; style = Paint.Style.FILL }
        val zebraFillPaint = Paint().apply { color = zebraFill; style = Paint.Style.FILL }
        val whiteFillPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }

        val brandGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldColor; textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD }
        val companyTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 15f; typeface = Typeface.DEFAULT_BOLD }
        val bannerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(225, 238, 230); textSize = 8.6f }
        val docBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldColor; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT }
        val docMetaRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 240, 234); textSize = 8.5f; textAlign = Paint.Align.RIGHT }
        val sectionLblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = emeraldPrimary; textSize = 7.8f; typeface = Typeface.DEFAULT_BOLD }
        val headerWhiteText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8.2f; typeface = Typeface.DEFAULT_BOLD }
        val cellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkDark; textSize = 8.1f }
        val boldCellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkDark; textSize = 8.2f; typeface = Typeface.DEFAULT_BOLD }
        val mutedCellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMuted; textSize = 7.8f }

        val brandLogoBmp = runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo) }.getOrNull()
        val companyLogoBmp = DistributorCompanyManager.loadLogoBitmapUncached(companyProfile.logoPath)
        val companyName = companyProfile.companyName.trim().ifBlank { "Distributor Company" }
        val companyLocation = listOf(companyProfile.address, companyProfile.city).filter { it.isNotBlank() }.joinToString(", ")

        val headers = arrayOf("#", "DATE", "REF #", "DISTRIBUTOR", "TYPE", "DETAILS / NOTES", "DEBIT (Rs)", "CREDIT (Rs)", "BALANCE (Rs)")
        val weights = floatArrayOf(0.04f, 0.105f, 0.085f, 0.16f, 0.105f, 0.175f, 0.11f, 0.11f, 0.11f)
        val rightCols = setOf(6, 7, 8)
        val rows = mutableListOf<Array<String>>()

        var running = openingBalanceOverride ?: (distributor?.openingBalance ?: 0.0)
        val sortedTx = transactions.sortedBy { it.date }
        var totalSale = 0.0
        var totalCredit = 0.0
        var totalRecovery = 0.0
        var totalClaims = 0.0

        sortedTx.forEachIndexed { idx, tx ->
            val debit = when (tx.type) {
                "SALE" -> tx.totalAmount
                "PAYMENT_OUT" -> tx.paidAmount
                else -> 0.0
            }
            val credit = when (tx.type) {
                "SALE" -> tx.paidAmount
                "SALE_RETURN" -> (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                "PAYMENT_IN", "RECOVERY" -> if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
                "CLAIM" -> tx.totalAmount
                else -> 0.0
            }
            if (tx.type == "SALE") totalSale += tx.totalAmount
            if (tx.type == "PAYMENT_IN" || tx.type == "RECOVERY") {
                totalRecovery += if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
            } else if (tx.type == "SALE") {
                totalRecovery += tx.paidAmount
            }
            if (tx.type == "CLAIM") totalClaims += tx.totalAmount

            totalCredit += credit
            running += (debit - credit)

            val typeLabel = when (tx.type) {
                "SALE" -> "Sale"
                "PAYMENT_IN", "RECOVERY" -> "Recovery"
                "CLAIM" -> "Claim"
                "GIFT_SCHEME" -> "Gift"
                "SPECIAL_SCHEME" -> "T.O / Scheme"
                "SALE_RETURN" -> "Return"
                else -> tx.type
            }
            val qtyStr = tx.items.firstOrNull()?.let { item ->
                val parts = listOfNotNull(
                    item.ctns.takeIf { it > 0 }?.let { "$it CTN" },
                    item.kgs.takeIf { it > 0.0 }?.let { "${formatNumberClean(it)} KG" }
                ).joinToString(" • ")
                parts
            }.orEmpty()
            val detailStr = listOf(qtyStr, tx.notes).filter { it.isNotBlank() }.joinToString(" | ").ifBlank { "-" }

            rows.add(
                arrayOf(
                    "${idx + 1}",
                    formatInvoiceDate(tx.date),
                    tx.invoiceNo.ifBlank { "-" },
                    tx.partyName.ifBlank { "Distributor" },
                    typeLabel,
                    detailStr,
                    if (debit > 0.0) formatRs(debit) else "-",
                    if (credit > 0.0) formatRs(credit) else "-",
                    formatRs(running)
                )
            )
        }

        val distLabel = distributor?.name ?: "All Distributors"
        val startOpen = openingBalanceOverride ?: (distributor?.openingBalance ?: 0.0)
        val footer = arrayOf(
            "",
            "TOTAL",
            "",
            "${sortedTx.size} entries",
            "",
            if (startOpen != 0.0) "Opening: ${formatRs(startOpen)}" else "",
            formatRs(totalSale),
            formatRs(totalCredit),
            formatRs(running)
        )

        val colX = FloatArray(weights.size + 1)
        colX[0] = left
        for (i in weights.indices) {
            colX[i + 1] = colX[i] + weights[i] * width
        }

        val headerH = 24f
        val rowH = 21f
        val maxContentY = PAGE_HEIGHT - MARGIN - rowH - 22f
        val firstPageStartY = MARGIN + 62f + 10f + 54f + 10f + headerH
        val nextPageStartY = MARGIN + 46f + 10f + headerH
        val firstCap = ((maxContentY - firstPageStartY) / rowH).toInt().coerceAtLeast(1)
        val nextCap = ((maxContentY - nextPageStartY) / rowH).toInt().coerceAtLeast(1)
        val totalPages = if (rows.size <= firstCap) 1 else 1 + kotlin.math.ceil((rows.size - firstCap).toDouble() / nextCap).toInt()

        var pageNum = 1
        var rowIndex = 0
        do {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            if (brandLogoBmp != null) {
                val wmSize = 260f
                val wmLeft = (PAGE_WIDTH - wmSize) / 2f
                val wmTop = (PAGE_HEIGHT - wmSize) / 2f + 22f
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 14 }
                canvas.drawBitmap(brandLogoBmp, null, RectF(wmLeft, wmTop, wmLeft + wmSize, wmTop + wmSize), wmPaint)
            }

            var y = MARGIN
            val bannerH = if (pageNum == 1) 62f else 46f
            canvas.drawRect(left, y, right, y + bannerH, emeraldFillPaint)
            canvas.drawRect(left, y + bannerH, right, y + bannerH + 3f, goldFillPaint)

            var textX = left + 12f
            if (brandLogoBmp != null) {
                val bSize = if (pageNum == 1) 42f else 30f
                val bTop = y + (bannerH - bSize) / 2f
                val bRect = RectF(left + 10f, bTop, left + 10f + bSize, bTop + bSize)
                canvas.drawRoundRect(bRect, 6f, 6f, whiteFillPaint)
                canvas.drawBitmap(brandLogoBmp, null, bRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                textX = left + 18f + bSize
            }

            // Travel Khata on top, Company Logo + Company Name directly underneath
            canvas.drawText("Travel Khata", textX, y + 17f, brandGoldPaint)
            var compTextX = textX
            if (companyLogoBmp != null) {
                val cSize = if (pageNum == 1) 24f else 18f
                val cTop = y + 23f
                val cRect = RectF(textX, cTop, textX + cSize, cTop + cSize)
                canvas.drawRoundRect(cRect, 4f, 4f, whiteFillPaint)
                canvas.drawBitmap(companyLogoBmp, null, cRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                compTextX = textX + cSize + 7f
            }
            canvas.drawText(companyName, compTextX, y + (if (pageNum == 1) 38f else 35f), companyTitlePaint)
            if (pageNum == 1 && companyLocation.isNotBlank()) {
                canvas.drawText(companyLocation, compTextX, y + 53f, bannerSubPaint)
            }

            canvas.drawText("DISTRIBUTOR LEDGER", right - 12f, y + 24f, docBadgePaint)
            canvas.drawText(
                "Period: $periodLabel  •  ${formatInvoiceDate(System.currentTimeMillis())}",
                right - 12f,
                y + (if (pageNum == 1) 43f else 38f),
                docMetaRightPaint
            )
            y += bannerH + 10f

            if (pageNum == 1) {
                val metaH = 54f
                val splitX = left + width * 0.36f
                canvas.drawRect(left, y, splitX, y + metaH, whiteFillPaint)
                canvas.drawRect(splitX, y, right, y + metaH, softFillPaint)
                canvas.drawRect(left, y, right, y + metaH, borderPaint)
                canvas.drawLine(splitX, y, splitX, y + metaH, borderPaint)

                canvas.drawText("DISTRIBUTOR ACCOUNT", left + 10f, y + 13f, sectionLblPaint)
                drawTextClipped(canvas, distLabel, left + 10f, splitX - 8f, y + 29f, TextPaint(boldCellText).apply { textSize = 11.5f })
                val distMeta = listOfNotNull(
                    distributor?.phone?.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
                    distributor?.town?.takeIf { it.isNotBlank() } ?: distributor?.address?.takeIf { it.isNotBlank() }
                ).joinToString("  •  ").ifBlank { "Entries: ${sortedTx.size}" }
                drawTextClipped(canvas, distMeta, left + 10f, splitX - 8f, y + 44f, mutedCellText)

                val recPct = if (totalSale > 0.0) ((totalRecovery / totalSale) * 100.0).toInt().coerceIn(0, 999) else 0
                val recColor = when {
                    totalSale <= 0.0 -> inkMuted
                    recPct >= 80 -> greenOk
                    recPct >= 50 -> Color.rgb(194, 108, 12)
                    else -> redDue
                }
                val kpiList = listOf(
                    Triple("Total Sale", formatRs(totalSale), emeraldDark),
                    Triple("Recovery", formatRs(totalRecovery), greenOk),
                    Triple("Claims", formatRs(totalClaims), Color.rgb(194, 65, 12)),
                    Triple("Rec Rate", "$recPct%", recColor),
                    Triple(
                        if (running < -0.01) "Credit Bal" else "Net Due",
                        formatRs(kotlin.math.abs(running)),
                        if (running > 0.01) redDue else greenOk
                    )
                )
                val kw = (right - splitX) / kpiList.size
                kpiList.forEachIndexed { idx, (lbl, valStr, clr) ->
                    val kx = splitX + idx * kw
                    if (idx > 0) canvas.drawLine(kx, y, kx, y + metaH, borderPaint)
                    drawTextClipped(canvas, lbl.uppercase(), kx + 6f, kx + kw - 4f, y + 16f, sectionLblPaint)
                    drawTextClipped(canvas, valStr, kx + 6f, kx + kw - 4f, y + 36f, TextPaint(boldCellText).apply { textSize = 10.2f; color = clr })
                    if (idx == 3) {
                        val bL = kx + 6f
                        val bR = kx + kw - 6f
                        val bT = y + 43f
                        val bH = 4f
                        canvas.drawRoundRect(
                            RectF(bL, bT, bR, bT + bH), 2f, 2f,
                            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gridColor }
                        )
                        val frac = (recPct / 100f).coerceIn(0f, 1f)
                        if (frac > 0f) {
                            canvas.drawRoundRect(
                                RectF(bL, bT, bL + (bR - bL) * frac, bT + bH), 2f, 2f,
                                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = clr }
                            )
                        }
                    }
                }
                y += metaH + 10f
            }

            // Table Header
            canvas.drawRect(left, y, right, y + headerH, emeraldFillPaint)
            val dividerWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255); strokeWidth = 0.8f }
            for (i in headers.indices) {
                if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + headerH, dividerWhite)
                if (i in rightCols) {
                    drawTextRightClipped(canvas, headers[i], colX[i] + 4f, colX[i + 1] - 5f, y + 15.5f, headerWhiteText)
                } else {
                    drawTextClipped(canvas, headers[i], colX[i] + 5f, colX[i + 1] - 4f, y + 15.5f, headerWhiteText)
                }
            }
            y += headerH

            while (rowIndex < rows.size && y + rowH <= maxContentY) {
                val r = rows[rowIndex]
                canvas.drawRect(left, y, right, y + rowH, if (rowIndex % 2 == 1) zebraFillPaint else whiteFillPaint)
                canvas.drawRect(left, y, right, y + rowH, borderPaint)
                for (i in r.indices) {
                    if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + rowH, borderPaint)
                    val p = when (i) {
                        6 -> TextPaint(cellText).apply { color = emeraldDark }
                        7 -> TextPaint(cellText).apply { color = greenOk }
                        8, 3 -> boldCellText
                        else -> cellText
                    }
                    if (i == 4) {
                        val badgeColor = when (r[i]) {
                            "Sale" -> emeraldDark
                            "Recovery" -> greenOk
                            "Claim" -> Color.rgb(194, 65, 12)
                            "Gift" -> Color.rgb(109, 40, 217)
                            "T.O / Scheme" -> Color.rgb(13, 148, 136)
                            "Return" -> redDue
                            else -> inkMuted
                        }
                        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(28, Color.red(badgeColor), Color.green(badgeColor), Color.blue(badgeColor))
                            style = Paint.Style.FILL
                        }
                        val pillRect = RectF(colX[i] + 4f, y + 3.5f, colX[i + 1] - 4f, y + rowH - 3.5f)
                        canvas.drawRoundRect(pillRect, 3f, 3f, pillBg)
                        val pillText = TextPaint(boldCellText).apply { color = badgeColor; textSize = 7.4f }
                        drawTextClipped(canvas, r[i], colX[i] + 8f, colX[i + 1] - 6f, y + 13.5f, pillText)
                    } else if (i in rightCols) {
                        drawTextRightClipped(canvas, r[i], colX[i] + 4f, colX[i + 1] - 5f, y + 13.5f, p)
                    } else {
                        drawTextClipped(canvas, r[i], colX[i] + 5f, colX[i + 1] - 4f, y + 13.5f, p)
                    }
                }
                y += rowH
                rowIndex++
            }

            if (rows.isEmpty()) {
                canvas.drawRect(left, y, right, y + 28f, borderPaint)
                canvas.drawText("No distributor transactions recorded for this filter.", left + 12f, y + 17.5f, mutedCellText)
                y += 28f
            }

            if (rowIndex >= rows.size) {
                canvas.drawRect(left, y, right, y + rowH + 3f, softFillPaint)
                canvas.drawRect(left, y, right, y + rowH + 3f, boldBorderPaint)
                for (i in footer.indices) {
                    if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + rowH + 3f, borderPaint)
                    if (footer[i].isNotBlank()) {
                        if (i in rightCols) {
                            drawTextRightClipped(canvas, footer[i], colX[i] + 4f, colX[i + 1] - 5f, y + 15f, boldCellText)
                        } else {
                            drawTextClipped(canvas, footer[i], colX[i] + 5f, colX[i + 1] - 4f, y + 15f, boldCellText)
                        }
                    }
                }
                y += rowH + 3f

                // Executive Signature Block when space allows on final page
                if (y + 52f <= PAGE_HEIGHT - 24f) {
                    val sigY = y + 36f
                    val sigPaint = Paint().apply { color = gridColor; strokeWidth = 0.9f }
                    val sigLblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMuted; textSize = 7.6f; textAlign = Paint.Align.CENTER }
                    val sigSlots = listOf("Prepared By", "Accounts / Manager", "Distributor Signature")
                    val slotW = width / 3f
                    sigSlots.forEachIndexed { idx, lbl ->
                        val sx = left + idx * slotW + 38f
                        val ex = left + (idx + 1) * slotW - 38f
                        canvas.drawLine(sx, sigY, ex, sigY, sigPaint)
                        canvas.drawText(lbl, (sx + ex) / 2f, sigY + 11f, sigLblPaint)
                    }
                }
            }

            val footerTxtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkMuted; textSize = 8f }
            canvas.drawText("Travel Khata  •  $companyName", left, PAGE_HEIGHT - 10f, footerTxtPaint)
            val rightFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = emeraldPrimary
                textSize = 8.2f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Page $pageNum of $totalPages", right, PAGE_HEIGHT - 10f, rightFooterPaint)

            doc.finishPage(page)
            pageNum++
        } while (rowIndex < rows.size)

        brandLogoBmp?.recycle()
        companyLogoBmp?.recycle()

        val safeName = distLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = createCacheFile(context, "Distributor_Ledger_$safeName")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    // 2. Stock / Warehouse Report PDF
    fun generateStockReportPdf(
        context: Context,
        profile: DistributionProfile,
        items: List<TeaItem>
    ): File {
        val doc = PdfDocument()
        val paints = createPaints()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val headers = arrayOf("S.No", "Item Name", "Unit", "CTN (kg)", "PKT (kg)", "BDL (kg)", "Total KG", "Sale/CTN", "Stock Value")
        val weights = floatArrayOf(0.05f, 0.22f, 0.06f, 0.11f, 0.11f, 0.10f, 0.09f, 0.12f, 0.14f)
        var sumCtns = 0
        var sumPkts = 0
        var sumBdls = 0
        var sumKgs = 0.0
        var sumValue = 0.0

        val sortedItems = items.sortedWith(
            compareBy<TeaItem> { if (it.serialNo > 0) 0 else 1 }
                .thenBy { it.serialNo }
                .thenBy { it.name.lowercase() }
        )

        val rows = sortedItems.mapIndexed { idx, item ->
            val ctnKg = if (item.ctnStockKgs > 0 || item.stockCtns == 0) item.ctnStockKgs else item.stockCtns * item.ctnWeightKg
            val pktKg = if (item.pktStockKgs > 0 || item.stockPkts == 0) item.pktStockKgs else item.stockPkts * item.pktWeightKg
            val bdlKg = if (item.bdlStockKgs > 0 || item.stockBdls == 0) item.bdlStockKgs else item.stockBdls * item.bdlWeightKg
            val estValue = (item.stockKgs * item.pricePerKg).coerceAtLeast(0.0)
            sumCtns += item.stockCtns
            sumPkts += item.stockPkts
            sumBdls += item.stockBdls
            sumKgs += item.stockKgs
            sumValue += estValue

            val sNo = if (item.serialNo > 0) item.serialNo else idx + 1
            arrayOf(
                "$sNo",
                item.name,
                item.category,
                "${item.stockCtns} (${formatNumberClean(ctnKg)})",
                "${item.stockPkts} (${formatNumberClean(pktKg)})",
                "${item.stockBdls} (${formatNumberClean(bdlKg)})",
                formatNumberClean(item.stockKgs),
                formatRs(item.saleCtnRate),
                formatRs(estValue)
            )
        }
        val footer = arrayOf("", "TOTAL (${items.size})", "", "$sumCtns CTN", "$sumPkts PKT", "$sumBdls BDL", "${formatNumberClean(sumKgs)} KG", "", formatRs(sumValue))
        drawPagedTable(doc, paints, profile, "WAREHOUSE STOCK REPORT", "Date: ${formatInvoiceDate(System.currentTimeMillis())}", left, right, width, headers, weights, rows, footer)

        val file = createCacheFile(context, "Stock_Report_${formatInvoiceDate(System.currentTimeMillis())}")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    // 3. Purchase Report PDF
    fun generatePurchaseReportPdf(
        context: Context,
        profile: DistributionProfile,
        purchases: List<TransactionRecord>,
        periodLabel: String
    ): File {
        val doc = PdfDocument()
        val paints = createPaints()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val headers = arrayOf("Date", "Bill #", "Party", "Items (C/P/B/KG)", "Sub Total", "Discount", "Tax", "Net Total", "Paid", "Due")
        val weights = floatArrayOf(0.10f, 0.07f, 0.16f, 0.19f, 0.09f, 0.08f, 0.07f, 0.09f, 0.08f, 0.07f)

        var sumSub = 0.0
        var sumDisc = 0.0
        var sumTax = 0.0
        var sumNet = 0.0
        var sumPaid = 0.0
        var sumDue = 0.0

        val rows = purchases.sortedByDescending { it.date }.map { tx ->
            val sub = if (tx.subtotal > 0.0) tx.subtotal else tx.totalAmount
            val itemDisc = tx.items.sumOf { it.itemDiscountRs } + tx.discountAmount
            val due = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
            val c = tx.items.sumOf { it.ctns }
            val p = tx.items.sumOf { it.pkts }
            val b = tx.items.sumOf { it.bdls }
            val kg = tx.items.sumOf { it.kgs }

            sumSub += sub
            sumDisc += itemDisc
            sumTax += tx.taxAmount
            sumNet += tx.totalAmount
            sumPaid += tx.paidAmount
            sumDue += due

            arrayOf(
                formatInvoiceDate(tx.date),
                tx.invoiceNo.ifBlank { "-" },
                tx.partyName.take(20),
                "${c}C / ${p}P / ${b}B / ${formatNumberClean(kg)}kg",
                formatRs(sub),
                formatRs(itemDisc),
                formatRs(tx.taxAmount),
                formatRs(tx.totalAmount),
                formatRs(tx.paidAmount),
                formatRs(due)
            )
        }
        val footer = arrayOf("TOTAL", "${purchases.size}", "", "", formatRs(sumSub), formatRs(sumDisc), formatRs(sumTax), formatRs(sumNet), formatRs(sumPaid), formatRs(sumDue))
        drawPagedTable(doc, paints, profile, "PURCHASE REPORT ($periodLabel)", "Generated: ${formatInvoiceDate(System.currentTimeMillis())}", left, right, width, headers, weights, rows, footer)

        val file = createCacheFile(context, "Purchase_Report_${periodLabel}_${formatInvoiceDate(System.currentTimeMillis())}")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    // 4. Daily / Weekly / Monthly Sale & Recovery Summary Report PDF (Executive Styled)
    fun generatePeriodSummaryPdf(
        context: Context,
        profile: DistributionProfile,
        rows: List<PeriodReportRow>,
        periodLabel: String
    ): File = StyledSaleRecoveryPdfGenerator.generateSaleRecoveryPdf(
        context = context,
        profile = profile,
        rows = rows,
        periodLabel = periodLabel,
        theme = SaleRecoveryPdfTheme.EMERALD_DISTRIBUTION,
        includeChart = true
    )

    // 5. Daily Sales & Distribution Summary Report PDF
    fun generateDailyDistributionPdf(
        context: Context,
        profile: DistributionProfile,
        distData: DistributionSummaryData
    ): File {
        val doc = PdfDocument()
        val paints = createPaints()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val headers = arrayOf("#", "Shop / Customer", "Invoice #", "Time", "CTN", "PKT", "BDL", "Delivered (KG)", "Bill Amount", "Balance Due")
        val weights = floatArrayOf(0.04f, 0.22f, 0.10f, 0.08f, 0.07f, 0.07f, 0.07f, 0.12f, 0.11f, 0.12f)

        val rows = distData.shopDeliveries.mapIndexed { idx, del ->
            arrayOf(
                "${idx + 1}",
                del.shopName,
                del.invoiceNo,
                del.timeFormatted,
                "${del.ctns}",
                "${del.pkts}",
                "${del.bdls}",
                formatNumberClean(del.kgs),
                formatRs(del.totalAmount),
                formatRs(del.balanceDue)
            )
        }

        val footer = arrayOf(
            "",
            "TOTAL (${distData.dropCount} Drops)",
            "",
            "",
            "${distData.totalCtns} CTN",
            "${distData.totalPkts} PKT",
            "${distData.totalBdls} BDL",
            "${formatNumberClean(distData.totalKgs)} KG",
            formatRs(distData.totalRevenue),
            formatRs(distData.totalBalance)
        )

        drawPagedTable(
            doc = doc,
            paints = paints,
            profile = profile,
            reportTitle = "DAILY SALES & DISTRIBUTION SUMMARY",
            subtitle = "Date: ${distData.dateLabel}  •  Delivered: ${distData.totalCtns} CTN | ${distData.totalPkts} PKT | ${formatNumberClean(distData.totalKgs)} KG",
            left = left,
            right = right,
            width = width,
            headers = headers,
            weights = weights,
            rows = rows,
            footer = footer
        )

        val safeDate = distData.dateLabel.replace(" ", "_").replace(",", "")
        val file = createCacheFile(context, "Daily_Distribution_${safeDate}")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    // 6. Profit & Loss Report PDF
    fun generateProfitAndLossPdf(
        context: Context,
        profile: DistributionProfile,
        pnl: ProfitAndLossReport
    ): File {
        val doc = PdfDocument()
        val paints = createPaints()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val headers = arrayOf("#", "Item / Particulars", "Profit (Rs)", "Loss (Rs)")
        val weights = floatArrayOf(0.08f, 0.52f, 0.20f, 0.20f)

        val rows = buildList {
            pnl.productBreakdowns.forEach { p ->
                val idx = size + 1
                add(
                    arrayOf(
                        "$idx",
                        p.itemName,
                        if (p.grossProfit >= 0.0) formatRs(p.grossProfit) else "-",
                        if (p.grossProfit < 0.0) formatRs(-p.grossProfit) else "-"
                    )
                )
            }
            if (pnl.invoiceDiscounts > 0.0) {
                add(arrayOf("${size + 1}", "Bill Discounts", "-", formatRs(pnl.invoiceDiscounts)))
            }
            if (pnl.operatingExpenses > 0.0) {
                add(arrayOf("${size + 1}", "Expenses", "-", formatRs(pnl.operatingExpenses)))
            }
        }

        val netLabel = if (pnl.netProfit >= 0.0) "NET PROFIT (NAFA)" else "NET LOSS (NUQSAN)"
        val netAbs = kotlin.math.abs(pnl.netProfit)
        val footer = arrayOf(
            "",
            "$netLabel: ${formatRs(netAbs)}",
            formatRs(pnl.totalProfit),
            formatRs(pnl.totalLoss)
        )

        drawPagedTable(
            doc = doc,
            paints = paints,
            profile = profile,
            reportTitle = "PROFIT & LOSS REPORT (NAFA / NUQSAN)",
            subtitle = "Period: ${pnl.periodLabel}  •  Profit: ${formatRs(pnl.totalProfit)}  •  Loss: ${formatRs(pnl.totalLoss)}  •  $netLabel: ${formatRs(netAbs)}",
            left = left,
            right = right,
            width = width,
            headers = headers,
            weights = weights,
            rows = rows,
            footer = footer
        )

        val safePeriod = pnl.periodLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = createCacheFile(context, "Profit_Loss_${safePeriod}")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private data class ReportPaints(
        val border: Paint,
        val boldBorder: Paint,
        val headerFill: Paint,
        val totalFill: Paint,
        val title: Paint,
        val subtitle: Paint,
        val headerText: TextPaint,
        val cellText: TextPaint,
        val boldText: TextPaint
    )

    private fun createPaints() = ReportPaints(
        border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 0.9f },
        boldBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 1.4f },
        headerFill = Paint().apply { color = Color.rgb(238, 242, 238); style = Paint.Style.FILL },
        totalFill = Paint().apply { color = Color.rgb(245, 245, 245); style = Paint.Style.FILL },
        title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER },
        subtitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 9.5f; textAlign = Paint.Align.CENTER },
        headerText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD },
        cellText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 8f; typeface = Typeface.DEFAULT },
        boldText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD }
    )

    private fun drawPagedTable(
        doc: PdfDocument,
        paints: ReportPaints,
        profile: DistributionProfile,
        reportTitle: String,
        subtitle: String,
        left: Float,
        right: Float,
        width: Float,
        headers: Array<String>,
        weights: FloatArray,
        rows: List<Array<String>>,
        footer: Array<String>,
        brandLogo: Bitmap? = null,
        companyHeaderLine: String = "",
        companyLogo: Bitmap? = null
    ) {
        val colX = FloatArray(weights.size + 1)
        colX[0] = left
        for (i in weights.indices) {
            colX[i + 1] = colX[i] + weights[i] * width
        }

        val headerH = 24f
        val rowH = 20f
        var pageNum = 1
        var rowIndex = 0

        do {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            var y = MARGIN
            if (brandLogo != null) {
                val logoSize = 28f
                val titleText = profile.name.ifBlank { "Travel Khata" }
                val textWidth = paints.title.measureText(titleText)
                val totalHeaderW = logoSize + 8f + textWidth
                val startX = (PAGE_WIDTH - totalHeaderW) / 2f
                val logoRect = RectF(startX, y, startX + logoSize, y + logoSize)
                canvas.drawBitmap(brandLogo, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                val oldAlign = paints.title.textAlign
                paints.title.textAlign = Paint.Align.LEFT
                canvas.drawText(titleText, startX + logoSize + 8f, y + 19f, paints.title)
                paints.title.textAlign = oldAlign
                y += 32f
            } else {
                // Distribution Header
                canvas.drawText(profile.name.ifBlank { "Travel Khata" }, PAGE_WIDTH / 2f, y + 13f, paints.title)
                y += 17f
            }

            if (companyHeaderLine.isNotBlank() || companyLogo != null) {
                paints.title.textSize = 12.5f
                if (companyLogo != null && companyHeaderLine.isNotBlank()) {
                    val compLogoSize = 22f
                    val compWidth = paints.title.measureText(companyHeaderLine)
                    val totalCompW = compLogoSize + 6f + compWidth
                    val compStartX = (PAGE_WIDTH - totalCompW) / 2f
                    val compLogoRect = RectF(compStartX, y, compStartX + compLogoSize, y + compLogoSize)
                    canvas.drawBitmap(companyLogo, null, compLogoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    val oldAlign = paints.title.textAlign
                    paints.title.textAlign = Paint.Align.LEFT
                    canvas.drawText(companyHeaderLine, compStartX + compLogoSize + 6f, y + 15f, paints.title)
                    paints.title.textAlign = oldAlign
                    y += 26f
                } else if (companyLogo != null) {
                    val compLogoSize = 24f
                    val compStartX = (PAGE_WIDTH - compLogoSize) / 2f
                    val compLogoRect = RectF(compStartX, y, compStartX + compLogoSize, y + compLogoSize)
                    canvas.drawBitmap(companyLogo, null, compLogoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    y += 28f
                } else {
                    canvas.drawText(companyHeaderLine, PAGE_WIDTH / 2f, y + 11f, paints.title)
                    y += 15f
                }
                paints.title.textSize = 14f
            }

            val addr = listOf(profile.address, profile.city).filter { it.isNotBlank() }.joinToString(", ")
            val phone = listOf(profile.mobile1, profile.mobile2).filter { it.isNotBlank() }.joinToString(" | ")
            val distLine = listOf(addr, if (phone.isNotBlank()) "Ph: $phone" else "").filter { it.isNotBlank() }.joinToString("   •   ")
            if (distLine.isNotBlank()) {
                canvas.drawText(distLine, PAGE_WIDTH / 2f, y + 9f, paints.subtitle)
                y += 13f
            }
            canvas.drawText(reportTitle, PAGE_WIDTH / 2f, y + 11f, paints.title.apply { textSize = 11.5f })
            paints.title.textSize = 14f
            y += 14f
            canvas.drawText(subtitle, PAGE_WIDTH / 2f, y + 9f, paints.subtitle)
            y += 15f

            // Table Header
            canvas.drawRect(left, y, right, y + headerH, paints.headerFill)
            canvas.drawRect(left, y, right, y + headerH, paints.boldBorder)
            for (i in headers.indices) {
                if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + headerH, paints.border)
                drawTextClipped(canvas, headers[i], colX[i] + 4f, colX[i + 1] - 4f, y + 15f, paints.headerText)
            }
            y += headerH

            // Rows
            val maxContentY = PAGE_HEIGHT - MARGIN - rowH - 18f
            while (rowIndex < rows.size && y + rowH <= maxContentY) {
                val r = rows[rowIndex]
                canvas.drawRect(left, y, right, y + rowH, paints.border)
                for (i in r.indices) {
                    if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + rowH, paints.border)
                    drawTextClipped(canvas, r[i], colX[i] + 4f, colX[i + 1] - 4f, y + 13f, paints.cellText)
                }
                y += rowH
                rowIndex++
            }

            if (rows.isEmpty()) {
                canvas.drawRect(left, y, right, y + 26f, paints.border)
                canvas.drawText("No records available for this report.", left + 12f, y + 16f, paints.cellText)
                y += 26f
            }

            // Draw Total row on final page
            if (rowIndex >= rows.size) {
                canvas.drawRect(left, y, right, y + rowH + 2f, paints.totalFill)
                canvas.drawRect(left, y, right, y + rowH + 2f, paints.boldBorder)
                for (i in footer.indices) {
                    if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + rowH + 2f, paints.border)
                    drawTextClipped(canvas, footer[i], colX[i] + 4f, colX[i + 1] - 4f, y + 14f, paints.boldText)
                }
            }

            // Page number footer
            canvas.drawText("Page $pageNum", PAGE_WIDTH / 2f, PAGE_HEIGHT - 10f, paints.subtitle)

            doc.finishPage(page)
            pageNum++
        } while (rowIndex < rows.size)
    }

    private fun drawTextClipped(canvas: Canvas, text: String, xStart: Float, xEnd: Float, y: Float, paint: TextPaint) {
        val maxW = (xEnd - xStart).coerceAtLeast(10f)
        var drawStr = text
        while (drawStr.length > 1 && paint.measureText(drawStr) > maxW) {
            drawStr = drawStr.dropLast(2) + "…"
        }
        canvas.drawText(drawStr, xStart, y, paint)
    }

    private fun drawTextRightClipped(canvas: Canvas, text: String, xStart: Float, xEnd: Float, y: Float, paint: TextPaint) {
        val maxW = (xEnd - xStart).coerceAtLeast(10f)
        var drawStr = text
        while (drawStr.length > 1 && paint.measureText(drawStr) > maxW) {
            drawStr = drawStr.dropLast(2) + "…"
        }
        val tw = paint.measureText(drawStr)
        canvas.drawText(drawStr, (xEnd - tw).coerceAtLeast(xStart), y, paint)
    }
}
