package com.example.data

import com.example.util.formatNumberClean
import com.example.util.resolvedCtns
import com.example.util.resolvedMergedKgs
import com.example.util.resolvedPkts
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DailyLedgerEntryKind {
    SALE,
    RECOVERY,
    SALE_RETURN,
    PURCHASE,
    PAYMENT_OUT,
    EXPENSE
}

data class DailyLedgerEntry(
    val transaction: TransactionRecord,
    val kind: DailyLedgerEntryKind,
    val timeLabel: String,
    val ctns: Int,
    val pkts: Int,
    val bdls: Int,
    val kgs: Double,
    val billAmount: Double,
    val cashIn: Double,
    val cashOut: Double,
    val creditAmount: Double,
    val runningBalance: Double
)

data class DailyLedgerDaySummary(
    val dayKey: Int,
    val dateMillis: Long,
    val dateLabel: String,
    val shortDateLabel: String,
    val billCount: Int,
    val recoveryCount: Int,
    val expenseCount: Int,
    val returnCount: Int,
    val purchaseCount: Int,
    val totalEntries: Int,
    val grossSales: Double,
    val salesReturns: Double,
    val totalPurchases: Double,
    val totalExpenses: Double,
    val saleCashIn: Double,
    val recoveryCashIn: Double,
    val totalCashIn: Double,
    val returnCashOut: Double,
    val purchaseCashOut: Double,
    val expenseCashOut: Double,
    val payoutCashOut: Double,
    val totalCashOut: Double,
    val netCashFlow: Double,
    val totalCreditDue: Double,
    val collectionPercent: Int,
    val totalCtns: Int,
    val totalPkts: Int,
    val totalBdls: Int,
    val totalKgs: Double,
    val returnCtns: Int,
    val returnPkts: Int,
    val returnKgs: Double,
    val entries: List<DailyLedgerEntry>
) {
    val netCtns: Int get() = (totalCtns - returnCtns).coerceAtLeast(0)
    val netPkts: Int get() = (totalPkts - returnPkts).coerceAtLeast(0)
    val netKgs: Double get() = (totalKgs - returnKgs).coerceAtLeast(0.0)
}

data class DailyLedgerDataset(
    val allDays: List<DailyLedgerDaySummary>,
    val overallCashIn: Double,
    val overallCashOut: Double,
    val overallNetCashFlow: Double,
    val overallSales: Double,
    val overallCreditDue: Double,
    val overallCtns: Int,
    val overallPkts: Int,
    val overallBdls: Int,
    val overallKgs: Double
)

object DailyLedgerHelper {

    fun dayKeyOf(millis: Long, scratch: Calendar = Calendar.getInstance()): Int {
        scratch.timeInMillis = millis
        return scratch.get(Calendar.YEAR) * 1000 + scratch.get(Calendar.DAY_OF_YEAR)
    }

    fun startOfDayMillis(millis: Long, scratch: Calendar = Calendar.getInstance()): Long {
        scratch.timeInMillis = millis
        scratch.set(Calendar.HOUR_OF_DAY, 0)
        scratch.set(Calendar.MINUTE, 0)
        scratch.set(Calendar.SECOND, 0)
        scratch.set(Calendar.MILLISECOND, 0)
        return scratch.timeInMillis
    }

    fun buildDataset(transactions: List<TransactionRecord>, locale: Locale = Locale.US): DailyLedgerDataset {
        if (transactions.isEmpty()) {
            return DailyLedgerDataset(
                allDays = emptyList(),
                overallCashIn = 0.0,
                overallCashOut = 0.0,
                overallNetCashFlow = 0.0,
                overallSales = 0.0,
                overallCreditDue = 0.0,
                overallCtns = 0,
                overallPkts = 0,
                overallBdls = 0,
                overallKgs = 0.0
            )
        }

        val scratch = Calendar.getInstance()
        val displayFmt = SimpleDateFormat("dd MMM yyyy", locale)
        val shortFmt = SimpleDateFormat("EEE, dd MMM", locale)
        val timeFmt = SimpleDateFormat("hh:mm a", locale)

        val buckets = HashMap<Int, MutableList<TransactionRecord>>()
        for (tx in transactions) {
            val key = dayKeyOf(tx.date, scratch)
            val list = buckets.getOrPut(key) { mutableListOf() }
            list.add(tx)
        }

        var ovCashIn = 0.0
        var ovCashOut = 0.0
        var ovSales = 0.0
        var ovCredit = 0.0
        var ovCtns = 0
        var ovPkts = 0
        var ovBdls = 0
        var ovKgs = 0.0

        val days = ArrayList<DailyLedgerDaySummary>(buckets.size)

        for ((key, rawList) in buckets) {
            // Sort chronologically ascending to compute accurate running cash balance
            rawList.sortBy { it.date }
            val sampleMillis = rawList[0].date
            val dateObj = Date(sampleMillis)
            val dateLabel = displayFmt.format(dateObj)
            val shortDateLabel = shortFmt.format(dateObj)

            var billCount = 0
            var recoveryCount = 0
            var expenseCount = 0
            var returnCount = 0
            var purchaseCount = 0

            var grossSales = 0.0
            var salesReturns = 0.0
            var totalPurchases = 0.0
            var totalExpenses = 0.0

            var saleCashIn = 0.0
            var recoveryCashIn = 0.0
            var returnCashOut = 0.0
            var purchaseCashOut = 0.0
            var expenseCashOut = 0.0
            var payoutCashOut = 0.0
            var totalCreditDue = 0.0

            var totalCtns = 0
            var totalPkts = 0
            var totalBdls = 0
            var totalKgs = 0.0

            var returnCtns = 0
            var returnPkts = 0
            var returnKgs = 0.0

            var runningBalance = 0.0
            val entries = ArrayList<DailyLedgerEntry>(rawList.size)

            for (tx in rawList) {
                var txCtns = 0
                var txPkts = 0
                var txBdls = 0
                var txKgs = 0.0

                for (item in tx.items) {
                    txCtns += item.resolvedCtns().toInt()
                    txPkts += item.resolvedPkts().toInt()
                    txBdls += item.bdls
                    txKgs += item.resolvedMergedKgs()
                }

                val kind: DailyLedgerEntryKind
                var billAmt = tx.totalAmount
                var cashIn = 0.0
                var cashOut = 0.0
                var creditAmt = 0.0

                when (tx.type) {
                    "SALE" -> {
                        kind = DailyLedgerEntryKind.SALE
                        billCount++
                        grossSales += tx.totalAmount
                        val paid = tx.paidAmount.coerceAtLeast(0.0)
                        val due = (tx.totalAmount - paid).coerceAtLeast(0.0)
                        cashIn = paid
                        creditAmt = due
                        saleCashIn += paid
                        totalCreditDue += due
                        totalCtns += txCtns
                        totalPkts += txPkts
                        totalBdls += txBdls
                        totalKgs += txKgs
                    }
                    "PAYMENT_IN", "RECOVERY" -> {
                        kind = DailyLedgerEntryKind.RECOVERY
                        recoveryCount++
                        val received = if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount.coerceAtLeast(0.0)
                        billAmt = received
                        cashIn = received
                        recoveryCashIn += received
                    }
                    "SALE_RETURN" -> {
                        kind = DailyLedgerEntryKind.SALE_RETURN
                        returnCount++
                        salesReturns += tx.totalAmount
                        val refund = tx.paidAmount.coerceAtLeast(0.0)
                        cashOut = refund
                        returnCashOut += refund
                        returnCtns += txCtns
                        returnPkts += txPkts
                        returnKgs += txKgs
                    }
                    "PURCHASE" -> {
                        kind = DailyLedgerEntryKind.PURCHASE
                        purchaseCount++
                        totalPurchases += tx.totalAmount
                        val paid = tx.paidAmount.coerceAtLeast(0.0)
                        cashOut = paid
                        purchaseCashOut += paid
                    }
                    "PAYMENT_OUT" -> {
                        kind = DailyLedgerEntryKind.PAYMENT_OUT
                        val payout = if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount.coerceAtLeast(0.0)
                        billAmt = payout
                        cashOut = payout
                        payoutCashOut += payout
                    }
                    "EXPENSE" -> {
                        kind = DailyLedgerEntryKind.EXPENSE
                        expenseCount++
                        val exp = if (tx.totalAmount > 0.0) tx.totalAmount else tx.paidAmount.coerceAtLeast(0.0)
                        billAmt = exp
                        totalExpenses += exp
                        cashOut = exp
                        expenseCashOut += exp
                    }
                    else -> {
                        // Treat unknown positive inflows conservatively as recovery/other
                        kind = DailyLedgerEntryKind.RECOVERY
                        val amt = tx.paidAmount.coerceAtLeast(0.0)
                        cashIn = amt
                        recoveryCashIn += amt
                    }
                }

                runningBalance += (cashIn - cashOut)
                entries.add(
                    DailyLedgerEntry(
                        transaction = tx,
                        kind = kind,
                        timeLabel = runCatching { timeFmt.format(Date(tx.date)) }.getOrDefault(""),
                        ctns = txCtns,
                        pkts = txPkts,
                        bdls = txBdls,
                        kgs = txKgs,
                        billAmount = billAmt,
                        cashIn = cashIn,
                        cashOut = cashOut,
                        creditAmount = creditAmt,
                        runningBalance = runningBalance
                    )
                )
            }

            val totalCashIn = saleCashIn + recoveryCashIn
            val totalCashOut = returnCashOut + purchaseCashOut + expenseCashOut + payoutCashOut
            val netCashFlow = totalCashIn - totalCashOut
            val pct = if (grossSales > 0.0) {
                ((totalCashIn / grossSales) * 100.0).toInt().coerceIn(0, 999)
            } else if (totalCashIn > 0.0) {
                100
            } else {
                0
            }

            ovCashIn += totalCashIn
            ovCashOut += totalCashOut
            ovSales += grossSales
            ovCredit += totalCreditDue
            ovCtns += totalCtns
            ovPkts += totalPkts
            ovBdls += totalBdls
            ovKgs += totalKgs

            days.add(
                DailyLedgerDaySummary(
                    dayKey = key,
                    dateMillis = startOfDayMillis(sampleMillis, scratch),
                    dateLabel = dateLabel,
                    shortDateLabel = shortDateLabel,
                    billCount = billCount,
                    recoveryCount = recoveryCount,
                    expenseCount = expenseCount,
                    returnCount = returnCount,
                    purchaseCount = purchaseCount,
                    totalEntries = rawList.size,
                    grossSales = grossSales,
                    salesReturns = salesReturns,
                    totalPurchases = totalPurchases,
                    totalExpenses = totalExpenses,
                    saleCashIn = saleCashIn,
                    recoveryCashIn = recoveryCashIn,
                    totalCashIn = totalCashIn,
                    returnCashOut = returnCashOut,
                    purchaseCashOut = purchaseCashOut,
                    expenseCashOut = expenseCashOut,
                    payoutCashOut = payoutCashOut,
                    totalCashOut = totalCashOut,
                    netCashFlow = netCashFlow,
                    totalCreditDue = totalCreditDue,
                    collectionPercent = pct,
                    totalCtns = totalCtns,
                    totalPkts = totalPkts,
                    totalBdls = totalBdls,
                    totalKgs = totalKgs,
                    returnCtns = returnCtns,
                    returnPkts = returnPkts,
                    returnKgs = returnKgs,
                    entries = entries.asReversed() // Display newest first while preserving chronological running balance
                )
            )
        }

        days.sortByDescending { it.dayKey }

        return DailyLedgerDataset(
            allDays = days,
            overallCashIn = ovCashIn,
            overallCashOut = ovCashOut,
            overallNetCashFlow = ovCashIn - ovCashOut,
            overallSales = ovSales,
            overallCreditDue = ovCredit,
            overallCtns = ovCtns,
            overallPkts = ovPkts,
            overallBdls = ovBdls,
            overallKgs = ovKgs
        )
    }

    fun buildEmptyDaySummary(dateMillis: Long, locale: Locale = Locale.US): DailyLedgerDaySummary {
        val scratch = Calendar.getInstance()
        val start = startOfDayMillis(dateMillis, scratch)
        val displayFmt = SimpleDateFormat("dd MMM yyyy", locale)
        val shortFmt = SimpleDateFormat("EEE, dd MMM", locale)
        val dateObj = Date(start)
        return DailyLedgerDaySummary(
            dayKey = dayKeyOf(start, scratch),
            dateMillis = start,
            dateLabel = displayFmt.format(dateObj),
            shortDateLabel = shortFmt.format(dateObj),
            billCount = 0,
            recoveryCount = 0,
            expenseCount = 0,
            returnCount = 0,
            purchaseCount = 0,
            totalEntries = 0,
            grossSales = 0.0,
            salesReturns = 0.0,
            totalPurchases = 0.0,
            totalExpenses = 0.0,
            saleCashIn = 0.0,
            recoveryCashIn = 0.0,
            totalCashIn = 0.0,
            returnCashOut = 0.0,
            purchaseCashOut = 0.0,
            expenseCashOut = 0.0,
            payoutCashOut = 0.0,
            totalCashOut = 0.0,
            netCashFlow = 0.0,
            totalCreditDue = 0.0,
            collectionPercent = 0,
            totalCtns = 0,
            totalPkts = 0,
            totalBdls = 0,
            totalKgs = 0.0,
            returnCtns = 0,
            returnPkts = 0,
            returnKgs = 0.0,
            entries = emptyList()
        )
    }

    fun formatShareText(
        orgName: String,
        day: DailyLedgerDaySummary,
        formatCurrency: (Double) -> String
    ): String {
        val sb = StringBuilder()
        sb.append("*").append(orgName.ifBlank { "Travel Khata" }).append(" — DAILY LEDGER*\n")
        sb.append("Date: ${day.dateLabel}\n")
        sb.append("──────────────────\n")
        sb.append("CASH FLOW SUMMARY\n")
        sb.append("• Gross Sales: ${formatCurrency(day.grossSales)} (${day.billCount} bills)\n")
        sb.append("• Cash In: ${formatCurrency(day.totalCashIn)}\n")
        sb.append("  - Bill Cash: ${formatCurrency(day.saleCashIn)}\n")
        sb.append("  - Recoveries: ${formatCurrency(day.recoveryCashIn)} (${day.recoveryCount})\n")
        sb.append("• Cash Out: ${formatCurrency(day.totalCashOut)}\n")
        if (day.expenseCashOut > 0.0) sb.append("  - Expenses: ${formatCurrency(day.expenseCashOut)}\n")
        if (day.purchaseCashOut > 0.0) sb.append("  - Purchases: ${formatCurrency(day.purchaseCashOut)}\n")
        if (day.returnCashOut > 0.0) sb.append("  - Refunds: ${formatCurrency(day.returnCashOut)}\n")
        if (day.payoutCashOut > 0.0) sb.append("  - Payouts: ${formatCurrency(day.payoutCashOut)}\n")
        sb.append("• Net Cash Flow: ${formatCurrency(day.netCashFlow)}\n")
        sb.append("• Credit Due: ${formatCurrency(day.totalCreditDue)} (${day.collectionPercent}% collected)\n\n")
        sb.append("TEA DISTRIBUTION TOTALS\n")
        sb.append("• Cartons: ${day.totalCtns} CTN")
        if (day.returnCtns > 0) sb.append(" (Net: ${day.netCtns})")
        sb.append("\n")
        sb.append("• Packets: ${day.totalPkts} PKT")
        if (day.returnPkts > 0) sb.append(" (Net: ${day.netPkts})")
        sb.append("\n")
        sb.append("• Weight: ${formatNumberClean(day.totalKgs)} KG")
        if (day.returnKgs > 0.0) sb.append(" (Net: ${formatNumberClean(day.netKgs)} KG)")
        sb.append("\n")
        if (day.totalBdls > 0) {
            sb.append("• Bundles: ${day.totalBdls} BDL\n")
        }
        return sb.toString()
    }
}
