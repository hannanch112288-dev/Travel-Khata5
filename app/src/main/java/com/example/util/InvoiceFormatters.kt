package com.example.util

import com.example.data.TransactionItem
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val rsFormatSymbols = DecimalFormatSymbols(Locale.US)
private val rsDecimalFormat = DecimalFormat("#,##0.00", rsFormatSymbols)
private val invoiceDateFormat = SimpleDateFormat("dd-MM-yyyy", Locale.US)

fun formatRs(amount: Double): String {
    val safe = if (abs(amount) < 0.005) 0.0 else amount
    return if (safe < 0) "-Rs ${rsDecimalFormat.format(abs(safe))}"
    else "Rs ${rsDecimalFormat.format(safe)}"
}

fun createRsNumberFormat(): NumberFormat {
    return DecimalFormat("Rs #,##0.00;-Rs #,##0.00", rsFormatSymbols)
}

fun formatNumberClean(value: Double): String {
    return if (value % 1.0 == 0.0) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

fun formatDiscountPercent(percent: Double): String {
    return String.format(Locale.US, "%.3f%%", percent)
}

fun formatInvoiceDate(epochMillis: Long): String {
    return invoiceDateFormat.format(Date(epochMillis))
}

/**
 * Resolves display columns cleanly for both new wholesale items and legacy records.
 */
fun TransactionItem.resolvedQuantity(): Double {
    if (quantity > 0.0) return quantity
    return when {
        ctns > 0 && pkts == 0 && bdls == 0 -> ctns.toDouble()
        pkts > 0 && ctns == 0 && bdls == 0 -> pkts.toDouble()
        bdls > 0 && ctns == 0 && pkts == 0 -> bdls.toDouble()
        kgs > 0.0 -> kgs
        else -> (ctns + pkts + bdls).toDouble().coerceAtLeast(1.0)
    }
}

fun TransactionItem.resolvedUnit(): String {
    if (unit.isNotBlank() && quantity > 0.0) return unit
    return when {
        ctns > 0 && pkts == 0 && bdls == 0 -> "Ctn"
        pkts > 0 && ctns == 0 && bdls == 0 -> "Pkt"
        bdls > 0 && ctns == 0 && pkts == 0 -> "Bdl"
        kgs > 0.0 -> "Kg"
        else -> unit.ifBlank { "Ctn" }
    }
}

fun TransactionItem.resolvedUnitPrice(): Double {
    if (unitPrice > 0.0) return unitPrice
    val qty = resolvedQuantity()
    return if (qty > 0.0) (amount + itemDiscountRs) / qty else 0.0
}

fun TransactionItem.resolvedDiscountPercent(): Double {
    if (itemDiscountPercent > 0.0) return itemDiscountPercent
    val qty = resolvedQuantity()
    val gross = resolvedUnitPrice() * qty
    return if (gross > 0.0 && itemDiscountRs > 0.0) (itemDiscountRs / gross) * 100.0 else 0.0
}

fun TransactionItem.resolvedFinalRate(): Double {
    if (finalRate > 0.0) return finalRate
    val qty = resolvedQuantity()
    return if (qty > 0.0) amount / qty else resolvedUnitPrice()
}

fun TransactionItem.resolvedCtns(): Double {
    if (ctns > 0) return ctns.toDouble()
    if (unit.equals("Ctn", ignoreCase = true) && quantity > 0.0) return quantity
    return 0.0
}

fun TransactionItem.resolvedPkts(): Double {
    if (pkts > 0) return pkts.toDouble()
    if (unit.equals("Pkt", ignoreCase = true) && quantity > 0.0) return quantity
    return 0.0
}

fun TransactionItem.resolvedMergedKgs(): Double {
    if (kgs > 0.0) return kgs
    val combined = ctnKgs + pktKgs + bdlKgs
    if (combined > 0.0) return combined
    if (unit.equals("Kg", ignoreCase = true) && quantity > 0.0) return quantity
    return 0.0
}

fun TransactionItem.resolvedMergedUnitPrice(): Double {
    val gross = amount + itemDiscountRs
    if (gross > 0.0) return gross
    return resolvedUnitPrice() * resolvedQuantity()
}

private val ones = arrayOf(
    "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
    "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
    "Seventeen", "Eighteen", "Nineteen"
)

private val tens = arrayOf(
    "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
)

private fun convertBelowThousand(n: Int): String {
    if (n == 0) return ""
    val sb = StringBuilder()
    val hundred = n / 100
    val rem = n % 100
    if (hundred > 0) {
        sb.append(ones[hundred]).append(" Hundred")
        if (rem > 0) sb.append(" ")
    }
    if (rem > 0) {
        if (rem < 20) {
            sb.append(ones[rem])
        } else {
            sb.append(tens[rem / 10])
            if (rem % 10 > 0) {
                sb.append(" ").append(ones[rem % 10])
            }
        }
    }
    return sb.toString()
}

/**
 * Formats an amount into words matching wholesale invoice style:
 * e.g. 16400.0 -> "Sixteen Thousand Four Hundred Rupees only"
 */
fun amountInWords(amount: Double): String {
    val safe = amount.coerceAtLeast(0.0)
    val totalPaisa = (safe * 100.0).roundToLong()
    val rupees = totalPaisa / 100
    val paisa = (totalPaisa % 100).toInt()

    if (rupees == 0L && paisa == 0) return "Zero Rupees only"

    val parts = mutableListOf<String>()
    var n = rupees
    val billions = (n / 1_000_000_000L).toInt()
    n %= 1_000_000_000L
    val millions = (n / 1_000_000L).toInt()
    n %= 1_000_000L
    val thousands = (n / 1_000L).toInt()
    val rest = (n % 1_000L).toInt()

    if (billions > 0) parts.add("${convertBelowThousand(billions)} Billion")
    if (millions > 0) parts.add("${convertBelowThousand(millions)} Million")
    if (thousands > 0) parts.add("${convertBelowThousand(thousands)} Thousand")
    if (rest > 0) parts.add(convertBelowThousand(rest))

    val rupeesWords = if (parts.isNotEmpty()) "${parts.joinToString(" ")} Rupees" else ""
    return when {
        rupeesWords.isNotEmpty() && paisa > 0 -> "$rupeesWords and ${convertBelowThousand(paisa)} Paisa only"
        rupeesWords.isNotEmpty() -> "$rupeesWords only"
        else -> "${convertBelowThousand(paisa)} Paisa only"
    }
}
