package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.DistributionProfile
import com.example.data.DistributionProfileManager
import com.example.data.TransactionRecord
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object InvoicePdfGenerator {
    // A4 Landscape dimensions in PostScript points (1/72 inch) — fits all 8 wholesale invoice columns cleanly
    private const val PAGE_WIDTH = 842
    private const val PAGE_HEIGHT = 595
    private const val MARGIN = 22f

    private val EMERALD_DARK = Color.rgb(27, 67, 50)     // #1B4332
    private val EMERALD_PRIMARY = Color.rgb(45, 106, 79) // #2D6A4F
    private val GOLD = Color.rgb(212, 175, 55)           // #D4AF37
    private val SOFT_HEADER = Color.rgb(235, 242, 238)   // #EBF2EE
    private val ZEBRA_BG = Color.rgb(246, 250, 247)      // #F6FAF7
    private val GRID_COLOR = Color.rgb(203, 216, 208)    // #CBD8D0
    private val INK_DARK = Color.rgb(23, 33, 27)         // #17211B
    private val INK_MUTED = Color.rgb(79, 94, 85)        // #4F5E55
    private val STATUS_PAID = Color.rgb(22, 130, 68)
    private val STATUS_PARTIAL = Color.rgb(217, 119, 6)
    private val STATUS_UNPAID = Color.rgb(185, 28, 28)

    fun generateInvoicePdf(
        context: Context,
        tx: TransactionRecord,
        profile: DistributionProfile,
        partyPhone: String = "",
        partyAddress: String = ""
    ): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        drawInvoicePage(context, page.canvas, tx, profile, partyPhone, partyAddress)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safeNo = tx.invoiceNo.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "bill" }
        val file = File(dir, "Invoice_${safeNo}.pdf")
        FileOutputStream(file).use { out ->
            doc.writeTo(out)
        }
        doc.close()
        return file
    }

    fun shareInvoicePdf(
        context: Context,
        tx: TransactionRecord,
        profile: DistributionProfile,
        partyPhone: String = "",
        partyAddress: String = ""
    ) {
        val pdfFile = generateInvoicePdf(context, tx, profile, partyPhone, partyAddress)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Invoice #${tx.invoiceNo} - ${profile.name}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Invoice PDF"))
    }

    fun downloadInvoicePdf(
        context: Context,
        tx: TransactionRecord,
        profile: DistributionProfile,
        partyPhone: String = "",
        partyAddress: String = ""
    ): String {
        val pdfFile = generateInvoicePdf(context, tx, profile, partyPhone, partyAddress)
        val safeNo = tx.invoiceNo.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "bill" }
        return ReportPdfGenerator.savePdfToDownloads(context, pdfFile, "Invoice_${safeNo}.pdf")
    }

    fun printInvoicePdf(
        context: Context,
        tx: TransactionRecord,
        profile: DistributionProfile,
        partyPhone: String = "",
        partyAddress: String = ""
    ) {
        val pdfFile = generateInvoicePdf(context, tx, profile, partyPhone, partyAddress)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Invoice_${tx.invoiceNo.ifBlank { "Bill" }}"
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
                    .setPageCount(1)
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

    private fun drawInvoicePage(
        context: Context,
        canvas: Canvas,
        tx: TransactionRecord,
        profile: DistributionProfile,
        partyPhone: String,
        partyAddress: String
    ) {
        canvas.drawColor(Color.WHITE)

        val tableLeft = MARGIN
        val tableRight = PAGE_WIDTH - MARGIN
        val totalWidth = tableRight - tableLeft

        val docTitle = when (tx.type) {
            "SALE_RETURN" -> "SALE RETURN"
            "PURCHASE" -> "PURCHASE BILL"
            else -> "INVOICE"
        }
        val billBalance = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
        val statusText = when {
            tx.type == "SALE_RETURN" -> "RETURN"
            billBalance <= 0.01 && tx.totalAmount > 0.0 -> "PAID"
            tx.paidAmount > 0.0 && billBalance > 0.01 -> "PARTIAL"
            else -> "UNPAID"
        }
        val statusColor = when (statusText) {
            "PAID" -> STATUS_PAID
            "PARTIAL" -> STATUS_PARTIAL
            else -> STATUS_UNPAID
        }

        // Subtle centered watermark behind invoice sheet
        runCatching {
            val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo)
            if (bmp != null) {
                val wmSize = 290f
                val left = (PAGE_WIDTH - wmSize) / 2f
                val top = (PAGE_HEIGHT - wmSize) / 2f + 24f
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = 18
                }
                canvas.drawBitmap(bmp, null, RectF(left, top, left + wmSize, top + wmSize), wmPaint)
                bmp.recycle()
            }
        }

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GRID_COLOR
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = EMERALD_DARK
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val emeraldFill = Paint().apply {
            color = EMERALD_DARK
            style = Paint.Style.FILL
        }
        val goldFill = Paint().apply {
            color = GOLD
            style = Paint.Style.FILL
        }
        val softFill = Paint().apply {
            color = SOFT_HEADER
            style = Paint.Style.FILL
        }
        val zebraFill = Paint().apply {
            color = ZEBRA_BG
            style = Paint.Style.FILL
        }
        val whiteFill = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_DARK
            textSize = 9.5f
            typeface = Typeface.DEFAULT
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_DARK
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val headerWhiteBold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
        }
        val smallMuted = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_MUTED
            textSize = 8f
            typeface = Typeface.DEFAULT
        }

        var y = MARGIN

        // 1. EXECUTIVE EMERALD LETTERHEAD BANNER + GOLD ACCENT RULE
        val bannerH = 66f
        canvas.drawRect(tableLeft, y, tableRight, y + bannerH, emeraldFill)
        canvas.drawRect(tableLeft, y + bannerH, tableRight, y + bannerH + 3.5f, goldFill)

        val customLogoBmp = DistributionProfileManager.loadLogoBitmap(profile.logoPath)
            ?: runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.bg_bill_logo) }.getOrNull()
        var textStartX = tableLeft + 14f
        if (customLogoBmp != null) {
            val logoSize = 46f
            val logoRect = RectF(tableLeft + 12f, y + 10f, tableLeft + 12f + logoSize, y + 10f + logoSize)
            canvas.drawRoundRect(logoRect, 6f, 6f, whiteFill)
            canvas.drawBitmap(customLogoBmp, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            customLogoBmp.recycle()
            textStartX = tableLeft + 68f
        }

        val titleWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 238, 230)
            textSize = 9.5f
            typeface = Typeface.DEFAULT
        }
        canvas.drawText(profile.name.ifBlank { "Travel Khata" }, textStartX, y + 26f, titleWhite)
        val addressLine = listOf(profile.address, profile.city).filter { it.isNotBlank() }.joinToString(", ")
        if (addressLine.isNotBlank()) {
            canvas.drawText(addressLine, textStartX, y + 41f, subWhite)
        }
        val phoneLine = listOf(profile.mobile1, profile.mobile2).filter { it.isNotBlank() }.joinToString("  |  ")
        if (phoneLine.isNotBlank()) {
            canvas.drawText("Ph: $phoneLine", textStartX, y + 54f, subWhite)
        }

        // Right-aligned INVOICE title & status badge
        val invTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(docTitle, tableRight - 14f, y + 32f, invTitlePaint)

        val badgeW = 74f
        val badgeH = 18f
        val badgeRect = RectF(tableRight - 14f - badgeW, y + 39f, tableRight - 14f, y + 39f + badgeH)
        canvas.drawRoundRect(badgeRect, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusColor })
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(statusText, badgeRect.centerX(), badgeRect.centerY() + 3f, badgeTextPaint)

        y += bannerH + 12f

        // 2. INVOICE TO | INVOICE DETAILS CARD
        val metaH = 54f
        val midX = tableLeft + totalWidth * 0.58f
        canvas.drawRect(tableLeft, y, tableRight, y + metaH, whiteFill)
        canvas.drawRect(midX, y, tableRight, y + metaH, softFill)
        canvas.drawRect(tableLeft, y, tableRight, y + metaH, gridPaint)
        canvas.drawLine(midX, y, midX, y + metaH, gridPaint)

        val sectionLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = EMERALD_PRIMARY
            textSize = 8f
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(if (tx.type == "SALE_RETURN") "RETURN FROM" else "INVOICE TO", tableLeft + 10f, y + 14f, sectionLabel)
        val partyBold = TextPaint(boldPaint).apply { textSize = 12f }
        canvas.drawText(tx.partyName.ifBlank { "Walk-in Customer" }, tableLeft + 10f, y + 30f, partyBold)
        val partySub = listOf(if (partyPhone.isNotBlank()) "Ph: $partyPhone" else "", partyAddress)
            .filter { it.isNotBlank() }.joinToString("  •  ")
        if (partySub.isNotBlank()) {
            canvas.drawText(partySub, tableLeft + 10f, y + 44f, smallMuted)
        }

        // Right metadata grid
        val mx = midX + 12f
        val mvx = tableRight - 12f
        canvas.drawText("Invoice #:", mx, y + 16f, smallMuted)
        drawRightText(canvas, tx.invoiceNo, mvx, y + 16f, boldPaint)
        canvas.drawText("Date:", mx, y + 31f, smallMuted)
        drawRightText(canvas, formatInvoiceDate(tx.date), mvx, y + 31f, boldPaint)
        canvas.drawText("Items / Status:", mx, y + 46f, smallMuted)
        drawRightText(canvas, "${tx.items.size} items  •  $statusText", mvx, y + 46f, TextPaint(boldPaint).apply { color = statusColor })

        y += metaH + 10f

        // 3. 8-COLUMN EXECUTIVE INVOICE TABLE
        val colWeights = floatArrayOf(0.045f, 0.255f, 0.068f, 0.068f, 0.084f, 0.155f, 0.16f, 0.165f)
        val colX = FloatArray(colWeights.size + 1)
        colX[0] = tableLeft
        for (i in colWeights.indices) {
            colX[i + 1] = colX[i] + colWeights[i] * totalWidth
        }

        val headerH = 30f
        canvas.drawRect(tableLeft, y, tableRight, y + headerH, emeraldFill)
        val colDividerWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 255, 255, 255)
            strokeWidth = 0.8f
        }
        val headers = arrayOf(
            "#", "DESCRIPTION", "CTN", "PKT", "KGS",
            "UNIT PRICE (Rs)\n(CTN + PKT)", "DISCOUNT (Rs)", "AMOUNT (Rs)"
        )
        for (i in headers.indices) {
            if (i > 0) canvas.drawLine(colX[i], y, colX[i], y + headerH, colDividerWhite)
            val align = when (i) {
                0 -> Layout.Alignment.ALIGN_CENTER
                1 -> Layout.Alignment.ALIGN_NORMAL
                else -> Layout.Alignment.ALIGN_OPPOSITE
            }
            val topOffset = if (headers[i].contains("\n")) y + 4.5f else y + 10f
            drawCellText(canvas, headers[i], colX[i] + 4f, topOffset, colX[i + 1] - colX[i] - 8f, headerWhiteBold, align)
        }
        y += headerH

        var totalCtns = 0.0
        var totalPkts = 0.0
        var totalMergedKgs = 0.0
        var totalMergedPrice = 0.0
        var totalItemDiscount = 0.0
        var totalItemAmount = 0.0

        tx.items.forEachIndexed { index, item ->
            val ctns = item.resolvedCtns()
            val pkts = item.resolvedPkts()
            val mergedKgs = item.resolvedMergedKgs()
            val mergedUnitPrice = item.resolvedMergedUnitPrice()
            val discRs = item.itemDiscountRs
            val discPct = item.resolvedDiscountPercent()

            totalCtns += ctns
            totalPkts += pkts
            totalMergedKgs += mergedKgs
            totalMergedPrice += mergedUnitPrice
            totalItemDiscount += discRs
            totalItemAmount += item.amount

            val rowH = if (discRs > 0.0) 28f else 22f
            canvas.drawRect(tableLeft, y, tableRight, y + rowH, if (index % 2 == 1) zebraFill else whiteFill)
            canvas.drawRect(tableLeft, y, tableRight, y + rowH, gridPaint)
            for (i in 1 until colWeights.size) {
                canvas.drawLine(colX[i], y, colX[i], y + rowH, gridPaint)
            }

            val midTextY = y + 15f
            canvas.drawText("${index + 1}", colX[0] + 10f, midTextY, smallMuted)
            canvas.drawText(item.itemName, colX[1] + 5f, midTextY, boldPaint)
            drawRightText(canvas, formatNumberClean(ctns), colX[3] - 5f, midTextY, textPaint)
            drawRightText(canvas, formatNumberClean(pkts), colX[4] - 5f, midTextY, textPaint)
            drawRightText(canvas, formatNumberClean(mergedKgs), colX[5] - 5f, midTextY, TextPaint(boldPaint).apply { color = EMERALD_PRIMARY })
            drawRightText(canvas, formatRs(mergedUnitPrice), colX[6] - 5f, midTextY, textPaint)
            if (discRs > 0.0) {
                drawRightText(canvas, formatRs(discRs), colX[7] - 5f, y + 12f, TextPaint(boldPaint).apply { color = STATUS_UNPAID })
                drawRightText(canvas, "(${formatDiscountPercent(discPct)})", colX[7] - 5f, y + 23f, smallMuted)
            } else {
                drawRightText(canvas, "-", colX[7] - 5f, midTextY, smallMuted)
            }
            drawRightText(canvas, formatRs(item.amount), colX[8] - 5f, midTextY, TextPaint(boldPaint).apply { color = EMERALD_DARK })

            y += rowH
        }

        // Totals Row
        val totalRowH = 24f
        canvas.drawRect(tableLeft, y, tableRight, y + totalRowH, softFill)
        canvas.drawRect(tableLeft, y, tableRight, y + totalRowH, outerBorderPaint)
        for (i in 1 until colWeights.size) {
            canvas.drawLine(colX[i], y, colX[i], y + totalRowH, gridPaint)
        }
        canvas.drawText("TOTAL", colX[1] + 5f, y + 15.5f, boldPaint)
        drawRightText(canvas, formatNumberClean(totalCtns), colX[3] - 5f, y + 15.5f, boldPaint)
        drawRightText(canvas, formatNumberClean(totalPkts), colX[4] - 5f, y + 15.5f, boldPaint)
        drawRightText(canvas, formatNumberClean(totalMergedKgs), colX[5] - 5f, y + 15.5f, TextPaint(boldPaint).apply { color = EMERALD_PRIMARY })
        drawRightText(canvas, formatRs(totalMergedPrice), colX[6] - 5f, y + 15.5f, boldPaint)
        drawRightText(canvas, formatRs(totalItemDiscount), colX[7] - 5f, y + 15.5f, boldPaint)
        drawRightText(canvas, formatRs(totalItemAmount), colX[8] - 5f, y + 15.5f, TextPaint(boldPaint).apply { color = EMERALD_DARK })
        y += totalRowH + 8f

        // 4. BOTTOM SPLIT: Notes / Terms / Signatures | Invoice Totals Ledger
        val rightBoxLeft = colX[5] + 24f
        val rightWidth = tableRight - rightBoxLeft
        val subTotal = if (tx.subtotal > 0.0) tx.subtotal else totalItemAmount
        val netTotal = tx.totalAmount
        val totalSavings = totalItemDiscount + tx.discountAmount
        val wordsText = amountInWords(netTotal)
        val wordsLayout = StaticLayout.Builder.obtain(
            wordsText, 0, wordsText.length, TextPaint(textPaint).apply { textSize = 9f }, (rightWidth - 16f).toInt()
        ).build()
        val wordsBoxH = (wordsLayout.height + 22f).coerceAtLeast(36f)

        val rowH = 18f
        val extraRows = (if (tx.discountAmount > 0.0) 1 else 0) + (if (tx.taxAmount > 0.0) 1 else 0)
        val totalHighlightH = 26f
        val bottomH = ((1 + extraRows) * rowH) + totalHighlightH + wordsBoxH + (5 * rowH) + 8f

        // Right Totals Box
        canvas.drawRect(rightBoxLeft, y, tableRight, y + bottomH, whiteFill)
        canvas.drawRect(rightBoxLeft, y, tableRight, y + bottomH, gridPaint)

        var ry = y + 4f
        fun drawLedgerRow(label: String, value: String, valueColor: Int = INK_DARK, bold: Boolean = false) {
            val lp = if (bold) boldPaint else textPaint
            val vp = TextPaint(if (bold) boldPaint else textPaint).apply { color = valueColor }
            canvas.drawText(label, rightBoxLeft + 10f, ry + 13f, lp)
            drawRightText(canvas, value, tableRight - 10f, ry + 13f, vp)
            ry += rowH
        }

        drawLedgerRow("Sub Total", formatRs(subTotal))
        if (tx.discountAmount > 0.0) drawLedgerRow("Discount (-)", formatRs(tx.discountAmount), STATUS_UNPAID)
        if (tx.taxAmount > 0.0) drawLedgerRow("Tax (+)", formatRs(tx.taxAmount))

        // Highlighted INVOICE TOTAL Band
        canvas.drawRect(rightBoxLeft, ry, tableRight, ry + totalHighlightH, emeraldFill)
        canvas.drawText("INVOICE TOTAL", rightBoxLeft + 10f, ry + 17f, TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GOLD
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
        })
        drawRightText(canvas, formatRs(netTotal), tableRight - 10f, ry + 17.5f, TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        ry += totalHighlightH

        // Amount In Words Strip
        canvas.drawRect(rightBoxLeft, ry, tableRight, ry + wordsBoxH, zebraFill)
        canvas.drawLine(rightBoxLeft, ry + wordsBoxH, tableRight, ry + wordsBoxH, gridPaint)
        canvas.drawText("AMOUNT IN WORDS", rightBoxLeft + 10f, ry + 11f, sectionLabel)
        canvas.save()
        canvas.translate(rightBoxLeft + 10f, ry + 16f)
        wordsLayout.draw(canvas)
        canvas.restore()
        ry += wordsBoxH + 2f

        drawLedgerRow("Received", formatRs(tx.paidAmount), STATUS_PAID)
        drawLedgerRow("Balance Due", formatRs(billBalance), if (billBalance > 0.01) STATUS_UNPAID else STATUS_PAID, bold = true)
        drawLedgerRow("Previous Balance", formatRs(tx.previousBalance), INK_MUTED)
        drawLedgerRow("Current Balance", formatRs(tx.currentBalance), INK_DARK, bold = true)
        drawLedgerRow("Total Savings", formatRs(totalSavings), EMERALD_PRIMARY, bold = totalSavings > 0.0)

        // Left Area: Notes, Terms & Dual Signatures
        val leftW = rightBoxLeft - tableLeft - 18f
        if (tx.notes.isNotBlank()) {
            canvas.drawText("NOTES", tableLeft + 6f, y + 14f, sectionLabel)
            drawCellText(canvas, tx.notes, tableLeft + 6f, y + 19f, leftW, textPaint, Layout.Alignment.ALIGN_NORMAL)
        }
        canvas.drawText("TERMS & CONDITIONS", tableLeft + 6f, y + bottomH - 68f, sectionLabel)
        canvas.drawText("Please check goods upon delivery. Thank you for your business!", tableLeft + 6f, y + bottomH - 55f, smallMuted)

        val sigY = y + bottomH - 18f
        val lineW = 148f
        canvas.drawLine(tableLeft + 8f, sigY, tableLeft + 8f + lineW, sigY, outerBorderPaint)
        canvas.drawText("Receiver Signature", tableLeft + 38f, sigY + 11f, smallMuted)

        val authSigLeft = tableLeft + leftW - lineW + 6f
        canvas.drawLine(authSigLeft, sigY, authSigLeft + lineW, sigY, outerBorderPaint)
        canvas.drawText("Authorized Signature", authSigLeft + 28f, sigY + 11f, smallMuted)

        // Subtle Footer Line
        val footerY = PAGE_HEIGHT - 12f
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = EMERALD_PRIMARY
            textSize = 8f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Travel Khata  •  Official Wholesale Invoice", PAGE_WIDTH / 2f, footerY, footerPaint)
    }

    private fun drawRightText(canvas: Canvas, text: String, rightX: Float, y: Float, paint: TextPaint) {
        val width = paint.measureText(text)
        canvas.drawText(text, rightX - width, y, paint)
    }

    private fun drawCellText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        paint: TextPaint,
        alignment: Layout.Alignment
    ) {
        val layout = StaticLayout.Builder.obtain(
            text, 0, text.length, paint, width.toInt().coerceAtLeast(10)
        )
            .setAlignment(alignment)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
