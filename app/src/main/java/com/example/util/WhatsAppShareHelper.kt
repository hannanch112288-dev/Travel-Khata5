package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.DistributionProfile
import com.example.data.Party
import com.example.data.TransactionRecord
import java.io.File

object WhatsAppShareHelper {

    private fun resolveWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in candidates) {
            val installed = try {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
                true
            } catch (_: Exception) {
                false
            }
            if (installed) return pkg
        }
        return null
    }

    private fun normalizeWhatsAppDigits(phone: String): String? {
        var digits = phone.filter { it.isDigit() }
        if (digits.isBlank()) return null
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        if (digits.length == 11 && digits.startsWith("03")) {
            digits = "92" + digits.drop(1)
        }
        return if (digits.length >= 10) digits else null
    }

    private fun buildInvoiceCaption(
        tx: TransactionRecord,
        profile: DistributionProfile
    ): String {
        val docTitle = when (tx.type) {
            "SALE_RETURN" -> "SALE RETURN"
            "PURCHASE" -> "PURCHASE BILL"
            else -> "INVOICE"
        }
        val billBalance = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
        val totalCtns = tx.items.sumOf { it.resolvedCtns() }
        val totalPkts = tx.items.sumOf { it.resolvedPkts() }
        val totalKgs = tx.items.sumOf { it.resolvedMergedKgs() }

        return buildString {
            append("*${profile.name.ifBlank { "Travel Khata" }}*\n")
            append("*$docTitle #${tx.invoiceNo}*\n")
            append("Date: ${formatInvoiceDate(tx.date)}\n")
            append("Party: ${tx.partyName.ifBlank { "Walk-in Customer" }}\n")
            append("--------------------------------\n")
            tx.items.forEachIndexed { idx, item ->
                val c = formatNumberClean(item.resolvedCtns())
                val p = formatNumberClean(item.resolvedPkts())
                val kg = formatNumberClean(item.resolvedMergedKgs())
                append("${idx + 1}. ${item.itemName} ($c CTN, $p PKT, $kg KG) = ${formatRs(item.amount)}\n")
            }
            append("--------------------------------\n")
            append("Total Qty: ${formatNumberClean(totalCtns)} CTN | ${formatNumberClean(totalPkts)} PKT | ${formatNumberClean(totalKgs)} KG\n")
            append("*Net Total: ${formatRs(tx.totalAmount)}*\n")
            append("Wasool / Paid: ${formatRs(tx.paidAmount)}\n")
            append("Bill Balance: ${formatRs(billBalance)}\n")
            append("Current Khata Balance: ${formatRs(tx.currentBalance)}")
        }
    }

    fun buildPartyLedgerCaption(
        profile: DistributionProfile,
        party: Party?,
        partyTransactions: List<TransactionRecord>
    ): String {
        return buildString {
            append("*${profile.name.ifBlank { "Travel Khata" }} - PARTY LEDGER*\n")
            if (party != null) {
                append("Party: *${party.name}*\n")
                if (party.phone.isNotBlank()) append("Mobile: ${party.phone}\n")
                if (party.town.isNotBlank()) append("Town: ${party.town}\n")
                val sales = partyTransactions.filter { it.type == "SALE" }.sumOf { it.totalAmount }
                val returns = partyTransactions.filter { it.type == "SALE_RETURN" }.sumOf { it.totalAmount }
                val recovered = partyTransactions.filter { it.type == "PAYMENT_IN" }.sumOf { it.paidAmount } +
                    partyTransactions.filter { it.type == "SALE" }.sumOf { it.paidAmount }
                append("--------------------------------\n")
                append("Opening Balance: ${formatRs(party.openingBalance)}\n")
                append("Total Sales: ${formatRs(sales)}\n")
                if (returns > 0.0) append("Sale Return: ${formatRs(returns)}\n")
                append("Total Recovery: ${formatRs(recovered)}\n")
                append("*Current Balance: ${formatRs(party.currentBalance)}*\n")
            } else {
                append("Complete Parties Ledger Summary\n")
            }
            append("Total Entries: ${partyTransactions.size}")
        }
    }

    fun shareInvoiceToWhatsApp(
        context: Context,
        tx: TransactionRecord,
        profile: DistributionProfile,
        partyPhone: String = "",
        partyAddress: String = ""
    ) {
        val pdfFile = InvoicePdfGenerator.generateInvoicePdf(context, tx, profile, partyPhone, partyAddress)
        val caption = buildInvoiceCaption(tx, profile)
        val subject = when (tx.type) {
            "SALE_RETURN" -> "Sale Return #${tx.invoiceNo} - ${profile.name}"
            else -> "Invoice #${tx.invoiceNo} - ${profile.name}"
        }
        sharePdfToWhatsApp(
            context = context,
            pdfFile = pdfFile,
            caption = caption,
            subject = subject,
            phoneNumber = partyPhone
        )
    }

    fun sharePartyLedgerToWhatsApp(
        context: Context,
        profile: DistributionProfile,
        party: Party?,
        allParties: List<Party>,
        transactions: List<TransactionRecord>
    ) {
        val pdfFile = ReportPdfGenerator.generatePartyLedgerPdf(
            context = context,
            profile = profile,
            party = party,
            allParties = allParties,
            transactions = transactions
        )
        val caption = buildPartyLedgerCaption(profile, party, transactions)
        val subject = if (party != null) {
            "Party Ledger - ${party.name}"
        } else {
            "Parties Ledger - ${profile.name}"
        }
        sharePdfToWhatsApp(
            context = context,
            pdfFile = pdfFile,
            caption = caption,
            subject = subject,
            phoneNumber = party?.phone ?: ""
        )
    }

    fun sharePdfToWhatsApp(
        context: Context,
        pdfFile: File,
        caption: String,
        subject: String = "Travel Khata Document",
        phoneNumber: String = ""
    ) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val waPkg = resolveWhatsAppPackage(context)
        val digits = normalizeWhatsAppDigits(phoneNumber)

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (waPkg != null) {
            val waIntent = Intent(baseIntent).apply {
                setPackage(waPkg)
                if (digits != null) {
                    putExtra("jid", "$digits@s.whatsapp.net")
                }
            }
            try {
                context.startActivity(waIntent)
                return
            } catch (_: Exception) {
                // Fallback to chooser below
            }
        } else {
            Toast.makeText(
                context,
                "WhatsApp not found — select an app to send PDF",
                Toast.LENGTH_SHORT
            ).show()
        }

        try {
            context.startActivity(Intent.createChooser(baseIntent, "Send on WhatsApp"))
        } catch (_: Exception) {
            Toast.makeText(context, "No sharing app available on this device.", Toast.LENGTH_SHORT).show()
        }
    }
}
