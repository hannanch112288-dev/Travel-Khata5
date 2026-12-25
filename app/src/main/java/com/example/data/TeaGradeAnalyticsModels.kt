package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class GradePeriodMode(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class GradeMetricMode(val label: String, val unitSuffix: String) {
    REVENUE("Sales (Rs)", "Rs"),
    VOLUME_KG("Volume (KG)", "kg"),
    CARTONS("Cartons (CTN)", "ctn")
}

enum class GradeChartType(val label: String) {
    TREND("Area / Line"),
    STACKED_BAR("Stacked Bar")
}

data class TeaGradeSeries(
    val gradeKey: String,
    val label: String,
    val shortLabel: String,
    val colorArgb: Long,
    val totalRevenue: Double,
    val totalKgs: Double,
    val totalCtns: Int,
    val totalPkts: Int,
    val sharePercentRevenue: Float,
    val sharePercentKgs: Float,
    val sharePercentCtns: Float
) {
    fun valueFor(metric: GradeMetricMode): Double = when (metric) {
        GradeMetricMode.REVENUE -> totalRevenue
        GradeMetricMode.VOLUME_KG -> totalKgs
        GradeMetricMode.CARTONS -> totalCtns.toDouble()
    }

    fun shareFor(metric: GradeMetricMode): Float = when (metric) {
        GradeMetricMode.REVENUE -> sharePercentRevenue
        GradeMetricMode.VOLUME_KG -> sharePercentKgs
        GradeMetricMode.CARTONS -> sharePercentCtns
    }
}

data class GradePeriodBucket(
    val label: String,
    val fullLabel: String,
    val startMillis: Long,
    val endMillis: Long,
    val revenueByGrade: Map<String, Double>,
    val kgsByGrade: Map<String, Double>,
    val ctnsByGrade: Map<String, Int>,
    val pktsByGrade: Map<String, Int>,
    val billCount: Int
) {
    fun valueFor(gradeKey: String, metric: GradeMetricMode): Double = when (metric) {
        GradeMetricMode.REVENUE -> (revenueByGrade[gradeKey] ?: 0.0).coerceAtLeast(0.0)
        GradeMetricMode.VOLUME_KG -> (kgsByGrade[gradeKey] ?: 0.0).coerceAtLeast(0.0)
        GradeMetricMode.CARTONS -> (ctnsByGrade[gradeKey] ?: 0).coerceAtLeast(0).toDouble()
    }

    fun totalFor(metric: GradeMetricMode, activeGradeKeys: Set<String>): Double =
        activeGradeKeys.sumOf { valueFor(it, metric) }
}

data class TeaGradeAnalyticsDataset(
    val periodMode: GradePeriodMode,
    val grades: List<TeaGradeSeries>,
    val buckets: List<GradePeriodBucket>,
    val grandTotalRevenue: Double,
    val grandTotalKgs: Double,
    val grandTotalCtns: Int,
    val grandTotalPkts: Int,
    val totalBills: Int,
    val returnCount: Int,
    val hasAnySales: Boolean
) {
    fun grandTotalFor(metric: GradeMetricMode, activeGradeKeys: Set<String>): Double {
        if (activeGradeKeys.isEmpty()) return 0.0
        return grades.filter { it.gradeKey in activeGradeKeys }.sumOf { it.valueFor(metric) }
    }

    fun topGrade(metric: GradeMetricMode, activeGradeKeys: Set<String>): TeaGradeSeries? {
        return grades
            .filter { it.gradeKey in activeGradeKeys && it.valueFor(metric) > 0.0 }
            .maxByOrNull { it.valueFor(metric) }
    }

    fun growthPercent(metric: GradeMetricMode, activeGradeKeys: Set<String>): Double? {
        if (buckets.size < 2 || activeGradeKeys.isEmpty()) return null
        val latest = buckets.last().totalFor(metric, activeGradeKeys)
        val previous = buckets[buckets.lastIndex - 1].totalFor(metric, activeGradeKeys)
        if (previous <= 0.0) return null
        return ((latest - previous) / previous) * 100.0
    }
}

object TeaGradeAnalyticsCalculator {

    private const val MAX_DIRECT_GRADES = 5
    private const val OTHER_KEY = "__other_grades__"
    private const val OTHER_LABEL = "Other Grades"

    // High-contrast, color-blind-friendly tea palette readable on both light and dark cards
    private val GRADE_COLORS = listOf(
        0xFF16A34AL, // Emerald Tea
        0xFFD97706L, // Amber Gold
        0xFF0284C7L, // Sky Blue
        0xFFC2410CL, // Terracotta
        0xFF7C3AEDL, // Royal Violet
        0xFF64748BL  // Slate (Other)
    )

    private data class NormalizedLine(
        val dateMillis: Long,
        val gradeKey: String,
        val gradeLabel: String,
        val revenue: Double,
        val kgs: Double,
        val ctns: Int,
        val pkts: Int
    )

    fun buildDataset(
        transactions: List<TransactionRecord>,
        teaItems: List<TeaItem>,
        periodMode: GradePeriodMode,
        bucketCount: Int = if (periodMode == GradePeriodMode.WEEKLY) 8 else 6,
        nowMillis: Long = System.currentTimeMillis(),
        locale: Locale = Locale.ENGLISH
    ): TeaGradeAnalyticsDataset {
        val itemsById = teaItems.associateBy { it.id }
        val bucketsSpec = buildBucketSpecs(periodMode, bucketCount, nowMillis, locale)
        val minStart = bucketsSpec.first().startMillis
        val maxEnd = bucketsSpec.last().endMillis

        val lines = mutableListOf<NormalizedLine>()
        val billIdsInRange = mutableSetOf<String>()
        var returnCount = 0

        for (tx in transactions) {
            if (tx.date < minStart || tx.date > maxEnd) continue
            val sign = when (tx.type) {
                "SALE" -> 1.0
                "SALE_RETURN" -> -1.0
                else -> continue
            }
            if (tx.type == "SALE") {
                billIdsInRange.add(tx.id.ifBlank { "${tx.invoiceNo}_${tx.date}" })
            } else {
                returnCount++
            }

            if (tx.items.isEmpty()) {
                val amount = tx.totalAmount.coerceAtLeast(0.0) * sign
                if (abs(amount) > 0.001) {
                    val key = "general_tea"
                    lines.add(
                        NormalizedLine(
                            dateMillis = tx.date,
                            gradeKey = key,
                            gradeLabel = "General Tea",
                            revenue = amount,
                            kgs = 0.0,
                            ctns = 0,
                            pkts = 0
                        )
                    )
                }
                continue
            }

            // Compute proportional fallback weight if line amounts are missing
            val rawLineAmounts = tx.items.map { item ->
                when {
                    item.amount > 0.0 -> item.amount
                    item.finalRate > 0.0 && item.quantity > 0.0 -> item.finalRate * item.quantity
                    item.unitPrice > 0.0 && item.quantity > 0.0 -> item.unitPrice * item.quantity
                    else -> 0.0
                }
            }
            val sumRawAmounts = rawLineAmounts.sum()
            val equalShare = if (tx.items.isNotEmpty() && tx.totalAmount > 0.0) {
                tx.totalAmount / tx.items.size
            } else 0.0

            tx.items.forEachIndexed { idx, item ->
                val matched = itemsById[item.itemId]
                val resolvedName = sequenceOf(
                    matched?.name,
                    item.itemName
                ).mapNotNull { it?.trim() }.firstOrNull { it.isNotEmpty() } ?: "General Tea"
                val gradeKey = normalizeGradeKey(resolvedName)

                val lineRevenueAbs = when {
                    rawLineAmounts[idx] > 0.0 && sumRawAmounts > 0.0 && tx.totalAmount > 0.0 && tx.discountAmount > 0.0 ->
                        (rawLineAmounts[idx] / sumRawAmounts) * tx.totalAmount
                    rawLineAmounts[idx] > 0.0 -> rawLineAmounts[idx]
                    else -> equalShare
                }

                val computedKgs = when {
                    item.kgs > 0.0 -> item.kgs
                    else -> {
                        val ctnW = matched?.ctnWeightKg ?: 0.0
                        val pktW = matched?.pktWeightKg ?: 0.0
                        val bdlW = matched?.bdlWeightKg ?: 0.0
                        (item.ctns * ctnW) + (item.pkts * pktW) + (item.bdls * bdlW)
                    }
                }

                lines.add(
                    NormalizedLine(
                        dateMillis = tx.date,
                        gradeKey = gradeKey,
                        gradeLabel = resolvedName,
                        revenue = lineRevenueAbs * sign,
                        kgs = computedKgs * sign,
                        ctns = (item.ctns * sign.toInt()),
                        pkts = (item.pkts * sign.toInt())
                    )
                )
            }
        }

        // Accumulate totals by grade key
        val labelByKey = mutableMapOf<String, String>()
        val revTotalByKey = mutableMapOf<String, Double>()
        val kgTotalByKey = mutableMapOf<String, Double>()
        val ctnTotalByKey = mutableMapOf<String, Int>()
        val pktTotalByKey = mutableMapOf<String, Int>()

        for (line in lines) {
            labelByKey.putIfAbsent(line.gradeKey, line.gradeLabel)
            revTotalByKey[line.gradeKey] = (revTotalByKey[line.gradeKey] ?: 0.0) + line.revenue
            kgTotalByKey[line.gradeKey] = (kgTotalByKey[line.gradeKey] ?: 0.0) + line.kgs
            ctnTotalByKey[line.gradeKey] = (ctnTotalByKey[line.gradeKey] ?: 0) + line.ctns
            pktTotalByKey[line.gradeKey] = (pktTotalByKey[line.gradeKey] ?: 0) + line.pkts
        }

        // Keep top 5 grades by revenue (or kg if revenue tied at 0), collapse rest into "Other Grades"
        val sortedKeys = revTotalByKey.keys
            .filter {
                (revTotalByKey[it] ?: 0.0) > 0.0 ||
                    (kgTotalByKey[it] ?: 0.0) > 0.0 ||
                    (ctnTotalByKey[it] ?: 0) > 0
            }
            .sortedWith(
                compareByDescending<String> { (revTotalByKey[it] ?: 0.0).coerceAtLeast(0.0) }
                    .thenByDescending { (kgTotalByKey[it] ?: 0.0).coerceAtLeast(0.0) }
            )

        val directKeys = sortedKeys.take(MAX_DIRECT_GRADES)
        val hasOther = sortedKeys.size > MAX_DIRECT_GRADES
        val directKeySet = directKeys.toSet()

        fun remapKey(rawKey: String): String =
            if (rawKey in directKeySet) rawKey else OTHER_KEY

        // Group lines into period buckets
        val revBuckets = Array(bucketsSpec.size) { mutableMapOf<String, Double>() }
        val kgBuckets = Array(bucketsSpec.size) { mutableMapOf<String, Double>() }
        val ctnBuckets = Array(bucketsSpec.size) { mutableMapOf<String, Int>() }
        val pktBuckets = Array(bucketsSpec.size) { mutableMapOf<String, Int>() }
        val billCountBuckets = IntArray(bucketsSpec.size)

        for (tx in transactions) {
            if (tx.type != "SALE") continue
            val bIdx = bucketsSpec.indexOfFirst { tx.date in it.startMillis..it.endMillis }
            if (bIdx >= 0) billCountBuckets[bIdx]++
        }

        for (line in lines) {
            val bIdx = bucketsSpec.indexOfFirst { line.dateMillis in it.startMillis..it.endMillis }
            if (bIdx < 0) continue
            val mappedKey = remapKey(line.gradeKey)
            revBuckets[bIdx][mappedKey] = (revBuckets[bIdx][mappedKey] ?: 0.0) + line.revenue
            kgBuckets[bIdx][mappedKey] = (kgBuckets[bIdx][mappedKey] ?: 0.0) + line.kgs
            ctnBuckets[bIdx][mappedKey] = (ctnBuckets[bIdx][mappedKey] ?: 0) + line.ctns
            pktBuckets[bIdx][mappedKey] = (pktBuckets[bIdx][mappedKey] ?: 0) + line.pkts
        }

        val finalBuckets = bucketsSpec.mapIndexed { idx, spec ->
            GradePeriodBucket(
                label = spec.label,
                fullLabel = spec.fullLabel,
                startMillis = spec.startMillis,
                endMillis = spec.endMillis,
                revenueByGrade = revBuckets[idx].mapValues { it.value.coerceAtLeast(0.0) },
                kgsByGrade = kgBuckets[idx].mapValues { it.value.coerceAtLeast(0.0) },
                ctnsByGrade = ctnBuckets[idx].mapValues { it.value.coerceAtLeast(0) },
                pktsByGrade = pktBuckets[idx].mapValues { it.value.coerceAtLeast(0) },
                billCount = billCountBuckets[idx]
            )
        }

        // Build grade series totals from clamped non-negative buckets so shares match charts exactly
        val orderedKeys = buildList {
            addAll(directKeys)
            if (hasOther) add(OTHER_KEY)
        }

        val seriesTotals = orderedKeys.map { key ->
            val rev = finalBuckets.sumOf { it.revenueByGrade[key] ?: 0.0 }
            val kgs = finalBuckets.sumOf { it.kgsByGrade[key] ?: 0.0 }
            val ctns = finalBuckets.sumOf { it.ctnsByGrade[key] ?: 0 }
            val pkts = finalBuckets.sumOf { it.pktsByGrade[key] ?: 0 }
            Quad(key, rev, kgs, ctns to pkts)
        }

        val grandRev = seriesTotals.sumOf { it.rev }
        val grandKgs = seriesTotals.sumOf { it.kgs }
        val grandCtns = seriesTotals.sumOf { it.counts.first }
        val grandPkts = seriesTotals.sumOf { it.counts.second }

        val grades = seriesTotals.mapIndexed { idx, row ->
            val fullLabel = if (row.key == OTHER_KEY) OTHER_LABEL else (labelByKey[row.key] ?: "General Tea")
            val colorArgb = if (row.key == OTHER_KEY) {
                GRADE_COLORS.last()
            } else {
                GRADE_COLORS[idx % (GRADE_COLORS.size - 1)]
            }
            TeaGradeSeries(
                gradeKey = row.key,
                label = fullLabel,
                shortLabel = shortenGradeLabel(fullLabel),
                colorArgb = colorArgb,
                totalRevenue = row.rev,
                totalKgs = row.kgs,
                totalCtns = row.counts.first,
                totalPkts = row.counts.second,
                sharePercentRevenue = if (grandRev > 0.0) ((row.rev / grandRev) * 100.0).toFloat() else 0f,
                sharePercentKgs = if (grandKgs > 0.0) ((row.kgs / grandKgs) * 100.0).toFloat() else 0f,
                sharePercentCtns = if (grandCtns > 0) ((row.counts.first.toDouble() / grandCtns) * 100.0).toFloat() else 0f
            )
        }.filter { it.totalRevenue > 0.0 || it.totalKgs > 0.0 || it.totalCtns > 0 }

        return TeaGradeAnalyticsDataset(
            periodMode = periodMode,
            grades = grades,
            buckets = finalBuckets,
            grandTotalRevenue = grandRev,
            grandTotalKgs = grandKgs,
            grandTotalCtns = grandCtns,
            grandTotalPkts = grandPkts,
            totalBills = billIdsInRange.size,
            returnCount = returnCount,
            hasAnySales = grades.isNotEmpty()
        )
    }

    private data class BucketSpec(
        val label: String,
        val fullLabel: String,
        val startMillis: Long,
        val endMillis: Long
    )

    private data class Quad(
        val key: String,
        val rev: Double,
        val kgs: Double,
        val counts: Pair<Int, Int>
    )

    private fun buildBucketSpecs(
        periodMode: GradePeriodMode,
        count: Int,
        nowMillis: Long,
        locale: Locale
    ): List<BucketSpec> {
        val result = mutableListOf<BucketSpec>()
        when (periodMode) {
            GradePeriodMode.WEEKLY -> {
                val shortFmt = SimpleDateFormat("d MMM", locale)
                val cal = Calendar.getInstance(locale).apply {
                    timeInMillis = nowMillis
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.WEEK_OF_YEAR, -(count - 1))
                }
                for (i in 0 until count) {
                    val start = cal.timeInMillis
                    val endCal = (cal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, 6)
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }
                    val end = endCal.timeInMillis
                    val shortStart = shortFmt.format(Date(start))
                    val shortEnd = shortFmt.format(Date(end))
                    val label = if (i == count - 1) "This Wk" else shortStart
                    result.add(
                        BucketSpec(
                            label = label,
                            fullLabel = "$shortStart – $shortEnd",
                            startMillis = start,
                            endMillis = end
                        )
                    )
                    cal.add(Calendar.WEEK_OF_YEAR, 1)
                }
            }

            GradePeriodMode.MONTHLY -> {
                val shortFmt = SimpleDateFormat("MMM", locale)
                val fullFmt = SimpleDateFormat("MMMM yyyy", locale)
                val cal = Calendar.getInstance(locale).apply {
                    timeInMillis = nowMillis
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.MONTH, -(count - 1))
                }
                for (i in 0 until count) {
                    val start = cal.timeInMillis
                    val endCal = (cal.clone() as Calendar).apply {
                        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }
                    val end = endCal.timeInMillis
                    result.add(
                        BucketSpec(
                            label = shortFmt.format(Date(start)),
                            fullLabel = fullFmt.format(Date(start)),
                            startMillis = start,
                            endMillis = end
                        )
                    )
                    cal.add(Calendar.MONTH, 1)
                }
            }
        }
        return result
    }

    private fun normalizeGradeKey(name: String): String =
        name.trim().lowercase(Locale.ENGLISH).replace(Regex("\\s+"), " ")

    fun shortenGradeLabel(fullName: String): String {
        val cleaned = fullName
            .replace(Regex("^travel\\s+chai\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^tea\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val base = cleaned.ifEmpty { fullName.trim() }
        return if (base.length > 16) base.take(15).trimEnd() + "…" else base
    }
}
