package com.example.data

import com.example.util.resolvedCtns
import com.example.util.resolvedMergedKgs
import com.example.util.resolvedPkts
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DistributionSummaryData(
    val dateLabel: String,
    val selectedDateMillis: Long,
    val totalCtns: Int,
    val totalPkts: Int,
    val totalBdls: Int,
    val totalKgs: Double,
    val totalRevenue: Double,
    val totalReceived: Double,
    val totalBalance: Double,
    val dropCount: Int,
    val itemBreakdowns: List<DistributionItemBreakdown>,
    val shopDeliveries: List<DistributionShopDelivery>
)

data class DistributionItemBreakdown(
    val itemName: String,
    val ctns: Int,
    val pkts: Int,
    val bdls: Int,
    val kgs: Double,
    val totalAmount: Double
)

data class DistributionShopDelivery(
    val transactionId: String,
    val shopName: String,
    val invoiceNo: String,
    val timeFormatted: String,
    val ctns: Int,
    val pkts: Int,
    val bdls: Int,
    val kgs: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val balanceDue: Double
)

data class ProfitAndLossReport(
    val periodLabel: String,
    val grossSales: Double,
    val salesReturns: Double,
    val discounts: Double,
    val invoiceDiscounts: Double,
    val netSalesRevenue: Double,
    val costOfGoodsSold: Double,
    val grossProfit: Double,
    val grossMarginPercent: Double,
    val operatingExpenses: Double,
    val totalProfit: Double,
    val totalLoss: Double,
    val netProfit: Double,
    val netMarginPercent: Double,
    val productBreakdowns: List<ProductProfitRow>
)

data class ProductProfitRow(
    val itemName: String,
    val quantitySoldCtns: Int,
    val quantitySoldPkts: Int,
    val quantitySoldKgs: Double,
    val saleRevenue: Double,
    val purchaseCost: Double,
    val grossProfit: Double,
    val marginPercent: Double
)

object BusinessReportsHelper {

    fun calculateDailyDistribution(
        transactions: List<TransactionRecord>,
        targetDateMillis: Long = System.currentTimeMillis()
    ): DistributionSummaryData {
        val targetCal = Calendar.getInstance().apply { timeInMillis = targetDateMillis }
        val targetYear = targetCal.get(Calendar.YEAR)
        val targetDay = targetCal.get(Calendar.DAY_OF_YEAR)

        val dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.US).format(targetCal.time)
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.US)

        val deliveredTxs = transactions.filter { tx ->
            if (tx.type != "SALE") return@filter false
            val txCal = Calendar.getInstance().apply { timeInMillis = tx.date }
            txCal.get(Calendar.YEAR) == targetYear && txCal.get(Calendar.DAY_OF_YEAR) == targetDay
        }.sortedByDescending { it.date }

        var totalCtns = 0
        var totalPkts = 0
        var totalBdls = 0
        var totalKgs = 0.0
        var totalRevenue = 0.0
        var totalReceived = 0.0

        class TempItem(var ctns: Int = 0, var pkts: Int = 0, var bdls: Int = 0, var kgs: Double = 0.0, var amt: Double = 0.0)
        val itemMap = mutableMapOf<String, TempItem>()
        val shopDeliveries = mutableListOf<DistributionShopDelivery>()

        deliveredTxs.forEach { tx ->
            totalRevenue += tx.totalAmount
            totalReceived += tx.paidAmount

            var shopCtns = 0
            var shopPkts = 0
            var shopBdls = 0
            var shopKgs = 0.0

            tx.items.forEach { item ->
                val c = item.resolvedCtns().toInt()
                val p = item.resolvedPkts().toInt()
                val b = item.bdls
                val kg = item.resolvedMergedKgs()

                totalCtns += c
                totalPkts += p
                totalBdls += b
                totalKgs += kg

                shopCtns += c
                shopPkts += p
                shopBdls += b
                shopKgs += kg

                val t = itemMap.getOrPut(item.itemName.trim()) { TempItem() }
                t.ctns += c
                t.pkts += p
                t.bdls += b
                t.kgs += kg
                t.amt += item.amount
            }

            shopDeliveries.add(
                DistributionShopDelivery(
                    transactionId = tx.id,
                    shopName = tx.partyName.ifBlank { "Walk-in Customer" },
                    invoiceNo = tx.invoiceNo,
                    timeFormatted = runCatching { timeFmt.format(Date(tx.date)) }.getOrDefault(""),
                    ctns = shopCtns,
                    pkts = shopPkts,
                    bdls = shopBdls,
                    kgs = shopKgs,
                    totalAmount = tx.totalAmount,
                    paidAmount = tx.paidAmount,
                    balanceDue = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                )
            )
        }

        val itemBreakdowns = itemMap.entries.map { (name, temp) ->
            DistributionItemBreakdown(
                itemName = name,
                ctns = temp.ctns,
                pkts = temp.pkts,
                bdls = temp.bdls,
                kgs = temp.kgs,
                totalAmount = temp.amt
            )
        }.sortedByDescending { it.kgs }

        return DistributionSummaryData(
            dateLabel = dateLabel,
            selectedDateMillis = targetDateMillis,
            totalCtns = totalCtns,
            totalPkts = totalPkts,
            totalBdls = totalBdls,
            totalKgs = totalKgs,
            totalRevenue = totalRevenue,
            totalReceived = totalReceived,
            totalBalance = (totalRevenue - totalReceived).coerceAtLeast(0.0),
            dropCount = deliveredTxs.size,
            itemBreakdowns = itemBreakdowns,
            shopDeliveries = shopDeliveries
        )
    }

    fun calculateProfitAndLoss(
        transactions: List<TransactionRecord>,
        items: List<TeaItem>,
        periodFilter: String = "ALL" // ALL, TODAY, WEEK, MONTH
    ): ProfitAndLossReport {
        val now = Calendar.getInstance()
        val filteredTxs = transactions.filter { tx ->
            when (periodFilter) {
                "TODAY" -> {
                    val cal = Calendar.getInstance().apply { timeInMillis = tx.date }
                    cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                        cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
                }
                "WEEK" -> {
                    val cal = Calendar.getInstance().apply { timeInMillis = tx.date }
                    cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                        cal.get(Calendar.WEEK_OF_YEAR) == now.get(Calendar.WEEK_OF_YEAR)
                }
                "MONTH" -> {
                    val cal = Calendar.getInstance().apply { timeInMillis = tx.date }
                    cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                        cal.get(Calendar.MONTH) == now.get(Calendar.MONTH)
                }
                else -> true
            }
        }

        val periodLabel = when (periodFilter) {
            "TODAY" -> "Today (${SimpleDateFormat("dd MMM yyyy", Locale.US).format(now.time)})"
            "WEEK" -> "This Week"
            "MONTH" -> "This Month (${SimpleDateFormat("MMMM yyyy", Locale.US).format(now.time)})"
            else -> "All Time"
        }

        val saleTxs = filteredTxs.filter { it.type == "SALE" }
        val returnTxs = filteredTxs.filter { it.type == "SALE_RETURN" }
        val expenseTxs = filteredTxs.filter { it.type == "EXPENSE" }

        val grossSales = saleTxs.sumOf { it.totalAmount }
        val salesReturns = returnTxs.sumOf { it.totalAmount }
        val invoiceDiscounts = saleTxs.sumOf { it.discountAmount }
        val itemDiscounts = saleTxs.sumOf { tx -> tx.items.sumOf { it.itemDiscountRs } }
        val totalDiscounts = invoiceDiscounts + itemDiscounts

        val netSalesRevenue = (grossSales - salesReturns).coerceAtLeast(0.0)

        val itemById = items.associateBy { it.id }
        val itemByName = items.associateBy { it.name.trim().lowercase() }

        class ProductStat(
            val name: String,
            var ctns: Int = 0,
            var pkts: Int = 0,
            var kgs: Double = 0.0,
            var revenue: Double = 0.0,
            var cost: Double = 0.0
        )

        val statsMap = mutableMapOf<String, ProductStat>()

        saleTxs.forEach { tx ->
            tx.items.forEach { item ->
                val cleanName = item.itemName.trim()
                val stat = statsMap.getOrPut(cleanName) { ProductStat(cleanName) }
                val ctns = item.resolvedCtns().toInt()
                val pkts = item.resolvedPkts().toInt()
                val kgs = item.resolvedMergedKgs()

                stat.ctns += ctns
                stat.pkts += pkts
                stat.kgs += kgs
                stat.revenue += item.amount

                val matched = itemById[item.itemId] ?: itemByName[cleanName.lowercase()]
                val itemCost = when {
                    matched != null && matched.purchaseCtnRate > 0.0 && ctns > 0 -> {
                        (ctns * matched.purchaseCtnRate) + (pkts * matched.purchasePktRate)
                    }
                    matched != null && matched.purchasePktRate > 0.0 && pkts > 0 -> {
                        (pkts * matched.purchasePktRate) + (ctns * matched.pktsPerCtn * matched.purchasePktRate)
                    }
                    matched != null && matched.pricePerKg > 0.0 && kgs > 0.0 -> {
                        kgs * (matched.pricePerKg * 0.88)
                    }
                    else -> item.amount * 0.85
                }
                stat.cost += itemCost
            }
        }

        // Subtract sales returns from stats
        returnTxs.forEach { tx ->
            tx.items.forEach { item ->
                val cleanName = item.itemName.trim()
                val stat = statsMap.getOrPut(cleanName) { ProductStat(cleanName) }
                val ctns = item.resolvedCtns().toInt()
                val pkts = item.resolvedPkts().toInt()
                val kgs = item.resolvedMergedKgs()

                stat.ctns -= ctns
                stat.pkts -= pkts
                stat.kgs -= kgs
                stat.revenue -= item.amount

                val matched = itemById[item.itemId] ?: itemByName[cleanName.lowercase()]
                val itemCost = when {
                    matched != null && matched.purchaseCtnRate > 0.0 && ctns > 0 -> {
                        (ctns * matched.purchaseCtnRate) + (pkts * matched.purchasePktRate)
                    }
                    matched != null && matched.purchasePktRate > 0.0 && pkts > 0 -> {
                        (pkts * matched.purchasePktRate) + (ctns * matched.pktsPerCtn * matched.purchasePktRate)
                    }
                    matched != null && matched.pricePerKg > 0.0 && kgs > 0.0 -> {
                        kgs * (matched.pricePerKg * 0.88)
                    }
                    else -> item.amount * 0.85
                }
                stat.cost -= itemCost
            }
        }

        val productRows = statsMap.values.map { stat ->
            val grossProfit = stat.revenue - stat.cost
            val margin = if (stat.revenue > 0.0) (grossProfit / stat.revenue) * 100.0 else 0.0
            ProductProfitRow(
                itemName = stat.name,
                quantitySoldCtns = stat.ctns.coerceAtLeast(0),
                quantitySoldPkts = stat.pkts.coerceAtLeast(0),
                quantitySoldKgs = stat.kgs.coerceAtLeast(0.0),
                saleRevenue = stat.revenue.coerceAtLeast(0.0),
                purchaseCost = stat.cost.coerceAtLeast(0.0),
                grossProfit = grossProfit,
                marginPercent = margin
            )
        }.sortedByDescending { it.grossProfit }

        val totalCOGS = productRows.sumOf { it.purchaseCost }
        val grossProfit = netSalesRevenue - totalCOGS
        val grossMargin = if (netSalesRevenue > 0.0) (grossProfit / netSalesRevenue) * 100.0 else 0.0
        val operatingExpenses = expenseTxs.sumOf { it.totalAmount }
        val netProfit = grossProfit - operatingExpenses
        val netMargin = if (netSalesRevenue > 0.0) (netProfit / netSalesRevenue) * 100.0 else 0.0

        val itemProfits = productRows.filter { it.grossProfit >= 0.0 }.sumOf { it.grossProfit }
        val itemLosses = productRows.filter { it.grossProfit < 0.0 }.sumOf { -it.grossProfit }
        val totalProfit = itemProfits
        val totalLoss = itemLosses + operatingExpenses + invoiceDiscounts

        return ProfitAndLossReport(
            periodLabel = periodLabel,
            grossSales = grossSales,
            salesReturns = salesReturns,
            discounts = totalDiscounts,
            invoiceDiscounts = invoiceDiscounts,
            netSalesRevenue = netSalesRevenue,
            costOfGoodsSold = totalCOGS,
            grossProfit = grossProfit,
            grossMarginPercent = grossMargin,
            operatingExpenses = operatingExpenses,
            totalProfit = totalProfit,
            totalLoss = totalLoss,
            netProfit = netProfit,
            netMarginPercent = netMargin,
            productBreakdowns = productRows
        )
    }
}
