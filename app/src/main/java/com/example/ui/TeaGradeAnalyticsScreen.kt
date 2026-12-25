package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GradeChartType
import com.example.data.GradeMetricMode
import com.example.data.GradePeriodMode
import com.example.data.TeaGradeAnalyticsCalculator
import com.example.data.TeaGradeSeries
import com.example.data.TeaItem
import com.example.data.TransactionRecord
import com.example.util.formatNumberClean
import com.example.util.formatRs
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeaGradeAnalyticsScreen(
    transactions: List<TransactionRecord>,
    items: List<TeaItem>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var periodMode by remember { mutableStateOf(GradePeriodMode.WEEKLY) }
    var metricMode by remember { mutableStateOf(GradeMetricMode.REVENUE) }
    var chartType by remember { mutableStateOf(GradeChartType.TREND) }
    var selectedBucketIndex by remember { mutableStateOf<Int?>(null) }
    var highlightedDonutGradeKey by remember { mutableStateOf<String?>(null) }

    val dataset = remember(transactions, items, periodMode) {
        TeaGradeAnalyticsCalculator.buildDataset(
            transactions = transactions,
            teaItems = items,
            periodMode = periodMode
        )
    }

    var hiddenGradeKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Reset selection when switching period/dataset so tooltips never point out of bounds
    LaunchedEffect(periodMode, dataset.grades.size) {
        selectedBucketIndex = dataset.buckets.lastIndex.takeIf { it >= 0 }
        hiddenGradeKeys = hiddenGradeKeys.intersect(dataset.grades.map { it.gradeKey }.toSet())
        if (highlightedDonutGradeKey != null &&
            dataset.grades.none { it.gradeKey == highlightedDonutGradeKey }
        ) {
            highlightedDonutGradeKey = null
        }
    }

    val activeGrades = remember(dataset.grades, hiddenGradeKeys) {
        val visible = dataset.grades.filter { it.gradeKey !in hiddenGradeKeys }
        if (visible.isEmpty()) dataset.grades else visible
    }
    val activeKeys = remember(activeGrades) { activeGrades.map { it.gradeKey }.toSet() }

    val totalValue = dataset.grandTotalFor(metricMode, activeKeys)
    val topGrade = dataset.topGrade(metricMode, activeKeys)
    val growthPercent = dataset.growthPercent(metricMode, activeKeys)

    val shareAction: () -> Unit = {
        val sb = StringBuilder()
        sb.appendLine("Travel Khata — Tea Grade Analytics (${periodMode.label})")
        sb.appendLine("Total Sales: ${formatRs(dataset.grandTotalRevenue)}")
        sb.appendLine("Total Volume: ${formatNumberClean(dataset.grandTotalKgs)} KG • ${dataset.grandTotalCtns} CTN • ${dataset.grandTotalPkts} PKT")
        sb.appendLine("Bills: ${dataset.totalBills}")
        sb.appendLine()
        sb.appendLine("Top Tea Grades:")
        dataset.grades.forEachIndexed { idx, g ->
            sb.appendLine(
                "${idx + 1}. ${g.label}: ${formatRs(g.totalRevenue)} (${g.sharePercentRevenue.roundToInt()}%) | ${formatNumberClean(g.totalKgs)} KG | ${g.totalCtns} CTN"
            )
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Tea Grade Analytics (${periodMode.label})")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Grade Analytics"))
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("grade_analytics_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Home"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Tea Grade Analytics",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (periodMode == GradePeriodMode.WEEKLY) {
                                "Last 8 weeks breakdown"
                            } else {
                                "Last 6 months breakdown"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (dataset.hasAnySales) {
                        IconButton(
                            onClick = shareAction,
                            modifier = Modifier.testTag("grade_analytics_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share tea grade summary"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Weekly / Monthly Segmented Selector
            item {
                PeriodModeSelector(
                    selected = periodMode,
                    onSelect = { periodMode = it }
                )
            }

            // 2. Metric & Chart Style Row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GradeMetricMode.entries.forEach { mode ->
                            val selected = mode == metricMode
                            FilterChip(
                                selected = selected,
                                onClick = { metricMode = mode },
                                label = {
                                    Text(
                                        text = mode.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("metric_chip_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GradeChartType.entries.forEach { type ->
                            val selected = type == chartType
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
                                },
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { chartType = type }
                                    .testTag("chart_type_${type.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (type == GradeChartType.TREND) {
                                            Icons.AutoMirrored.Filled.ShowChart
                                        } else {
                                            Icons.Default.BarChart
                                        },
                                        contentDescription = null,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = type.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Empty state if no sales exist
            if (!dataset.hasAnySales) {
                item {
                    EmptyGradeAnalyticsCard(periodMode = periodMode)
                }
                return@LazyColumn
            }

            // 4. Hero KPI Summary Row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiMetricCard(
                            label = if (periodMode == GradePeriodMode.WEEKLY) "8-Week Total" else "6-Month Total",
                            value = formatMetricFull(totalValue, metricMode),
                            sublabel = "${dataset.totalBills} bills" + if (dataset.returnCount > 0) " • ${dataset.returnCount} ret." else "",
                            growthPercent = growthPercent,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1.25f)
                        )
                        KpiMetricCard(
                            label = "Top Grade",
                            value = topGrade?.shortLabel ?: "—",
                            sublabel = topGrade?.let {
                                "${it.shareFor(metricMode).roundToInt()}% of total"
                            } ?: "No volume",
                            growthPercent = null,
                            accentColor = topGrade?.let { Color(it.colorArgb) } ?: MaterialTheme.colorScheme.secondary,
                            icon = Icons.Default.EmojiEvents,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Compact volume strip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VolumeMiniStat("Cartons", "${dataset.grandTotalCtns} CTN")
                            VolumeMiniStat("Packets", "${dataset.grandTotalPkts} PKT")
                            VolumeMiniStat("Weight", "${formatNumberClean(dataset.grandTotalKgs)} KG")
                            VolumeMiniStat("Grades", "${dataset.grades.size}")
                        }
                    }
                }
            }

            // 5. Main Interactive Trend / Stacked Bar Chart Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (chartType == GradeChartType.TREND) {
                                        "${periodMode.label} Sales Trend by Grade"
                                    } else {
                                        "${periodMode.label} Stacked Grade Mix"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap grades below to filter • drag chart to inspect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.TouchApp,
                                contentDescription = "Interactive chart",
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Interactive grade filter legend pills
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            dataset.grades.forEach { grade ->
                                val isActive = grade.gradeKey !in hiddenGradeKeys
                                GradeLegendPill(
                                    grade = grade,
                                    isActive = isActive,
                                    onToggle = {
                                        val nextHidden = if (isActive) {
                                            // Keep at least one grade visible
                                            if (activeGrades.size > 1) {
                                                hiddenGradeKeys + grade.gradeKey
                                            } else {
                                                hiddenGradeKeys
                                            }
                                        } else {
                                            hiddenGradeKeys - grade.gradeKey
                                        }
                                        hiddenGradeKeys = nextHidden
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val animKey = Triple(periodMode, metricMode, chartType to activeKeys)
                        AnimatedContent(
                            targetState = chartType,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "grade_chart_type"
                        ) { type ->
                            when (type) {
                                GradeChartType.TREND -> TeaGradeMultiLineChart(
                                    buckets = dataset.buckets,
                                    activeGrades = activeGrades,
                                    metric = metricMode,
                                    selectedIndex = selectedBucketIndex,
                                    onSelectIndex = { selectedBucketIndex = it },
                                    animationKey = animKey
                                )

                                GradeChartType.STACKED_BAR -> TeaGradeStackedBarChart(
                                    buckets = dataset.buckets,
                                    activeGrades = activeGrades,
                                    metric = metricMode,
                                    selectedIndex = selectedBucketIndex,
                                    onSelectIndex = { selectedBucketIndex = it },
                                    animationKey = animKey
                                )
                            }
                        }

                        // Tooltip breakdown card for selected period
                        val activeBucket = selectedBucketIndex?.let { dataset.buckets.getOrNull(it) }
                        if (activeBucket != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            TeaGradeTooltipCard(
                                bucket = activeBucket,
                                activeGrades = activeGrades,
                                metric = metricMode
                            )
                        }
                    }
                }
            }

            // 6. Donut Share Breakdown & Ranked Grade Performance
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DonutLarge,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Grade Share Breakdown",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap a slice or grade row to highlight its share",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            TeaGradeDonutChart(
                                grades = dataset.grades,
                                metric = metricMode,
                                highlightedGradeKey = highlightedDonutGradeKey,
                                onSelectGrade = { highlightedDonutGradeKey = it },
                                animationKey = periodMode to metricMode
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Spacer(modifier = Modifier.height(8.dp))

                        dataset.grades.forEachIndexed { idx, grade ->
                            val isSelected = highlightedDonutGradeKey == grade.gradeKey
                            GradePerformanceRow(
                                rank = idx + 1,
                                grade = grade,
                                metric = metricMode,
                                isHighlighted = isSelected,
                                onClick = {
                                    highlightedDonutGradeKey =
                                        if (isSelected) null else grade.gradeKey
                                }
                            )
                            if (idx < dataset.grades.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                                )
                            }
                        }
                    }
                }
            }

            // 7. Period-by-Period Summary Table
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${periodMode.label} Summary Log",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        dataset.buckets.asReversed().forEachIndexed { idx, bucket ->
                            val periodTotal = bucket.totalFor(metricMode, activeKeys)
                            val periodBills = bucket.billCount
                            val topInPeriod = activeGrades
                                .maxByOrNull { bucket.valueFor(it.gradeKey, metricMode) }
                                ?.takeIf { bucket.valueFor(it.gradeKey, metricMode) > 0.0 }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val realIdx = dataset.buckets.lastIndex - idx
                                        selectedBucketIndex = realIdx
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bucket.fullLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (topInPeriod != null) {
                                            "Lead: ${topInPeriod.shortLabel} • $periodBills bills"
                                        } else {
                                            "$periodBills bills"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatMetricFull(periodTotal, metricMode),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (periodTotal > 0.0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (idx < dataset.buckets.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodModeSelector(
    selected: GradePeriodMode,
    onSelect: (GradePeriodMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GradePeriodMode.entries.forEach { mode ->
                val isSelected = mode == selected
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        Color.Transparent
                    },
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(mode) }
                        .testTag("period_tab_${mode.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (mode == GradePeriodMode.WEEKLY) "Weekly Trends" else "Monthly Trends",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMetricCard(
    label: String,
    value: String,
    sublabel: String,
    growthPercent: Double?,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (growthPercent != null) {
                    val isUp = growthPercent >= 0.0
                    val badgeColor = if (isUp) Color(0xFF16A34A) else Color(0xFFDC2626)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isUp) {
                                    Icons.AutoMirrored.Filled.TrendingUp
                                } else {
                                    Icons.AutoMirrored.Filled.TrendingDown
                                },
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${if (isUp) "+" else "-"}${abs(growthPercent).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }
                }
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VolumeMiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GradeLegendPill(
    grade: TeaGradeSeries,
    isActive: Boolean,
    onToggle: () -> Unit
) {
    val dotColor = Color(grade.colorArgb)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) {
            dotColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isActive) {
                dotColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onToggle)
            .testTag("grade_filter_${grade.gradeKey.take(18).replace(' ', '_')}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isActive) dotColor else MaterialTheme.colorScheme.outline)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = grade.shortLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isActive) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GradePerformanceRow(
    rank: Int,
    grade: TeaGradeSeries,
    metric: GradeMetricMode,
    isHighlighted: Boolean,
    onClick: () -> Unit
) {
    val color = Color(grade.colorArgb)
    val share = grade.shareFor(metric).coerceIn(0f, 100f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isHighlighted) color.copy(alpha = 0.10f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$rank",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = grade.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${grade.totalCtns} CTN • ${grade.totalPkts} PKT • ${formatNumberClean(grade.totalKgs)} KG",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatMetricFull(grade.valueFor(metric), metric),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${share.roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = color
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { share / 100f },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun EmptyGradeAnalyticsCard(periodMode: GradePeriodMode) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Inventory2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No ${periodMode.label} Grade Sales Yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Record sale bills with tea items to view weekly and monthly trend lines, stacked grade totals, and share breakdowns.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
