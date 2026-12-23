package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import com.example.data.DistributionProfile
import com.example.data.Party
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

    // 1. Party Ledger PDF (Single Party or All Parties Summary)
    fun generatePartyLedgerPdf(
        context: Context,
        profile: DistributionProfile,
        party: Party?,
        allParties: List<Party>,
        transactions: List<TransactionRecord>
    ): File {
        val doc = PdfDocument()
        val paints = createPaints()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        if (party != null) {
            val headers = arrayOf("Date", "Bill #", "Type", "Details", "Bill Amt", "Paid / Rec.", "Balance")
            val weights = floatArrayOf(0.12f, 0.09f, 0.11f, 0.28f, 0.13f, 0.13f, 0.14f)
            val rows = mutableListOf<Array<String>>()
            var running = party.openingBalance
            val sortedTx = transactions.sortedBy { it.date }
            sortedTx.forEach { tx ->
                when (tx.type) {
                    "SALE" -> running += (tx.totalAmount - tx.paidAmount)
                    "PURCHASE" -> running -= (tx.totalAmount - tx.paidAmount)
                    "PAYMENT_IN" -> running -= tx.paidAmount
                    "PAYMENT_OUT" -> running += tx.paidAmount
                }
                val details = tx.items.joinToString(", ") {
                    "${it.itemName} (${it.ctns}C/${it.pkts}P/${it.bdls}B)"
                }.ifBlank { tx.notes.ifBlank { "-" } }
                rows.add(
                    arrayOf(
                        formatInvoiceDate(tx.date),
                        tx.invoiceNo.ifBlank { "-" },
                        tx.type,
                        details.take(36),
                        formatRs(tx.totalAmount),
                        formatRs(tx.paidAmount),
                        formatRs(running)
                    )
                )
            }
            val totalSales = sortedTx.filter { it.type == "SALE" }.sumOf { it.totalAmount }
            val totalPaid = sortedTx.filter { it.type == "SALE" || it.type == "PAYMENT_IN" }.sumOf { it.paidAmount }
            val subtitle = "Party: ${party.name}  |  Phone: ${party.phone.ifBlank { "-" }}  |  Opening: ${formatRs(party.openingBalance)}"
            val footer = arrayOf("TOTAL", "", "${sortedTx.size} entries", "", formatRs(totalSales), formatRs(totalPaid), formatRs(party.currentBalance))
            drawPagedTable(doc, paints, profile, "PARTY LEDGER STATEMENT", subtitle, left, right, width, headers, weights, rows, footer)
        } else {
            val headers = arrayOf("#", "Party Name", "Type", "Phone", "Opening Bal", "Current Balance", "Status")
            val weights = floatArrayOf(0.05f, 0.25f, 0.13f, 0.16f, 0.14f, 0.15f, 0.12f)
            val rows = allParties.mapIndexed { idx, p ->
                val status = when {
                    p.currentBalance > 0.01 -> "Receivable"
                    p.currentBalance < -0.01 -> "Payable"
                    else -> "Settled"
                }
                arrayOf(
                    "${idx + 1}",
                    p.name,
                    p.partyType,
                    p.phone.ifBlank { "-" },
                    formatRs(p.openingBalance),
                    formatRs(p.currentBalance),
                    status
                )
            }
            val net = allParties.sumOf { it.currentBalance }
            val footer = arrayOf("", "TOTAL (${allParties.size})", "", "", "", formatRs(net), "")
            drawPagedTable(doc, paints, profile, "ALL PARTIES LEDGER SUMMARY", "Generated: ${formatInvoiceDate(System.currentTimeMillis())}", left, right, width, headers, weights, rows, footer)
        }

        val fileName = if (party != null) "Party_Ledger_${party.name}" else "All_Parties_Ledger"
        val file = createCacheFile(context, fileName)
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

    // 4. Daily / Weekly / Monthly Summary Report PDF
    fun generatePeriodSummaryPdf(
        context: Context,
        profile: DistributionProfile,
        rows: List<PeriodReportRow>,
        periodLabel: String
    ): File {
        val doc = PdfDocument()
        val paints = createPaints()
        val left = MARGIN
        val right = PAGE_WIDTH - MARGIN
        val width = right - left

        val headers = arrayOf("Period", "Bills", "CTN", "PKT", "BDL", "Total KG", "Sales (Rs)", "Purchase (Rs)", "Received (Rs)", "Due (Rs)")
        val weights = floatArrayOf(0.14f, 0.06f, 0.06f, 0.06f, 0.06f, 0.09f, 0.14f, 0.13f, 0.13f, 0.13f)

        val tableRows = rows.map { r ->
            arrayOf(
                r.periodLabel,
                "${r.billCount}",
                "${r.totalCtns}",
                "${r.totalPkts}",
                "${r.totalBdls}",
                formatNumberClean(r.totalKgs),
                formatRs(r.salesAmount),
                formatRs(r.purchaseAmount),
                formatRs(r.cashReceived),
                formatRs(r.dueAmount)
            )
        }
        val footer = arrayOf(
            "TOTAL",
            "${rows.sumOf { it.billCount }}",
            "${rows.sumOf { it.totalCtns }}",
            "${rows.sumOf { it.totalPkts }}",
            "${rows.sumOf { it.totalBdls }}",
            formatNumberClean(rows.sumOf { it.totalKgs }),
            formatRs(rows.sumOf { it.salesAmount }),
            formatRs(rows.sumOf { it.purchaseAmount }),
            formatRs(rows.sumOf { it.cashReceived }),
            formatRs(rows.sumOf { it.dueAmount })
        )
        drawPagedTable(doc, paints, profile, "$periodLabel SUMMARY REPORT", "Generated: ${formatInvoiceDate(System.currentTimeMillis())}", left, right, width, headers, weights, tableRows, footer)

        val file = createCacheFile(context, "${periodLabel}_Summary_${formatInvoiceDate(System.currentTimeMillis())}")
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
        footer: Array<String>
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
            // Distribution Header
            canvas.drawText(profile.name.ifBlank { "Travel Khata" }, PAGE_WIDTH / 2f, y + 13f, paints.title)
            y += 17f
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
}
