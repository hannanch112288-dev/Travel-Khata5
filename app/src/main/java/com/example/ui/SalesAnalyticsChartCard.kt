package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.util.formatNumberClean
import com.example.util.formatRs
import com.example.util.resolvedCtns
import com.example.util.resolvedMergedKgs
import com.example.util.resolvedPkts
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class AnalyticsPeriodMode(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class AnalyticsChartStyle(val label: String) {
    TREND("Trend"),
    BARS("Bars")
}

enum class AnalyticsMetricMode(val label: String) {
    SALES_RECOVERY("Sales + Recovery"),
    DISTRIBUTION_QTY("CTN • PKT • KGS")
}

data class ChartTrendPoint(
    val label: String,
    val fullLabel: String,
    val netSale: Double,
    val recovery: Double,
    val claimsOrReturns: Double,
    val totalCtns: Int = 0,
    val totalPkts: Int = 0,
    val totalKgs: Double = 0.0
)

private val ChartSaleColor = TeaGreenPrimary
private val ChartRecoveryColor = TeaGold
private val ChartClaimColor = Color(0xFFC2410C)
private val ChartCtnColor = TeaGreenDark
private val ChartPktColor = Color(0xFFD97706)
private val ChartKgColor = Color(0xFF0284C7)
private val ChartGridColor = Color(0xFFD5E1DA)
private val ChartAxisTextColor = Color(0xFF566B62)

@Composable
fun SalesAnalyticsChartCard(
    dailyData: List<ChartTrendPoint> = emptyList(),
    weeklyData: List<ChartTrendPoint>,
    monthlyData: List<ChartTrendPoint>,
    modifier: Modifier = Modifier,
    defaultMode: AnalyticsPeriodMode = AnalyticsPeriodMode.DAILY,
    defaultMetricMode: AnalyticsMetricMode = AnalyticsMetricMode.SALES_RECOVERY,
    defaultChartStyle: AnalyticsChartStyle = AnalyticsChartStyle.TREND,
    externalPeriodMode: AnalyticsPeriodMode? = null,
    onPeriodModeChange: ((AnalyticsPeriodMode) -> Unit)? = null,
    onClose: (() -> Unit)? = null
) {
    var internalPeriodMode by remember { mutableStateOf(defaultMode) }
    val periodMode = externalPeriodMode ?: internalPeriodMode
    var metricMode by remember { mutableStateOf(defaultMetricMode) }
    var chartStyle by remember { mutableStateOf(defaultChartStyle) }
    var selectedIndex by remember { mutableIntStateOf(-1) }

    // Interactive distribution series toggles
    var showCtns by remember { mutableStateOf(true) }
    var showPkts by remember { mutableStateOf(true) }
    var showKgs by remember { mutableStateOf(true) }

    LaunchedEffect(defaultMode) {
        if (externalPeriodMode == null) {
            internalPeriodMode = defaultMode
        }
        selectedIndex = -1
    }

    LaunchedEffect(defaultMetricMode) {
        metricMode = defaultMetricMode
    }

    val activeData = remember(periodMode, dailyData, weeklyData, monthlyData) {
        when (periodMode) {
            AnalyticsPeriodMode.DAILY -> dailyData
            AnalyticsPeriodMode.WEEKLY -> weeklyData
            AnalyticsPeriodMode.MONTHLY -> monthlyData
        }
    }

    LaunchedEffect(activeData.size, periodMode, metricMode) {
        if (selectedIndex >= activeData.size) {
            selectedIndex = -1
        }
    }

    val totalSale = remember(activeData) { activeData.sumOf { it.netSale } }
    val totalRecovery = remember(activeData) { activeData.sumOf { it.recovery } }
    val totalClaims = remember(activeData) { activeData.sumOf { it.claimsOrReturns } }
    val totalCtns = remember(activeData) { activeData.sumOf { it.totalCtns } }
    val totalPkts = remember(activeData) { activeData.sumOf { it.totalPkts } }
    val totalKgs = remember(activeData) { activeData.sumOf { it.totalKgs } }

    val collectionPct = remember(totalSale, totalRecovery) {
        if (totalSale > 0.0) ((totalRecovery / totalSale) * 100.0).coerceAtMost(999.0).roundToInt()
        else if (totalRecovery > 0.0) 100 else 0
    }

    val progressAnim = remember { Animatable(0f) }
    LaunchedEffect(periodMode, chartStyle, metricMode, activeData) {
        progressAnim.snapTo(0f)
        progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
        )
    }
    val progress = progressAnim.value

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sales_analytics_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Header row: Title + Close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(TeaGreenDark, TeaGreenPrimary))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = "Sales and distribution trend chart",
                            tint = TeaGold,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Sales & Distribution Trends",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (periodMode) {
                                AnalyticsPeriodMode.DAILY -> "Last ${activeData.size.coerceAtLeast(1)} days • Sales, Recovery, CTN/PKT/KGS"
                                AnalyticsPeriodMode.WEEKLY -> "Last ${activeData.size.coerceAtLeast(1)} weeks • Sales, Recovery, CTN/PKT/KGS"
                                AnalyticsPeriodMode.MONTHLY -> "Last ${activeData.size.coerceAtLeast(1)} months • Sales, Recovery, CTN/PKT/KGS"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("close_sales_analytics_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Analytics Chart",
                            tint = Color(0xFF5D7067),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Daily / Weekly / Monthly segmented control
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnalyticsPeriodMode.entries.forEach { mode ->
                    val isSelected = periodMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isSelected) TeaGreenPrimary else Color.Transparent)
                            .clickable {
                                internalPeriodMode = mode
                                onPeriodModeChange?.invoke(mode)
                                selectedIndex = -1
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("analytics_mode_${mode.name.lowercase(Locale.US)}")
                            .semantics {
                                contentDescription = "Show ${mode.label.lowercase(Locale.US)} trend chart"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Metric Dataset Switch (Sales + Recovery vs Distribution CTN / PKT / KGS) + Chart Style (Trend / Bars)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    AnalyticsMetricMode.entries.forEach { mode ->
                        val active = metricMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) TeaGreenDark else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) TeaGold.copy(alpha = 0.65f) else Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    metricMode = mode
                                }
                                .testTag("analytics_metric_${mode.name.lowercase(Locale.US)}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (mode == AnalyticsMetricMode.SALES_RECOVERY) {
                                        Icons.Rounded.Payments
                                    } else {
                                        Icons.Rounded.LocalShipping
                                    },
                                    contentDescription = null,
                                    tint = if (active) TeaGold else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = mode.label,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnalyticsChartStyle.entries.forEach { style ->
                        val active = chartStyle == style
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) TeaGreenPrimary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { chartStyle = style }
                                .testTag("analytics_style_${style.name.lowercase(Locale.US)}")
                                .semantics {
                                    contentDescription = "Switch to ${style.label} chart view"
                                }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (style == AnalyticsChartStyle.BARS) Icons.Rounded.BarChart else Icons.Rounded.ShowChart,
                                    contentDescription = style.label,
                                    tint = if (active) TeaGold else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // KPI summary strip (Primary + Companion Totals so both Finance and CTN/PKT/KGS stay visible)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (metricMode == AnalyticsMetricMode.SALES_RECOVERY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnalyticsMetricPill(
                            label = "Net Sale",
                            value = formatRsCompactShort(totalSale),
                            accentColor = ChartSaleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)))
                        AnalyticsMetricPill(
                            label = "Recovery",
                            value = formatRsCompactShort(totalRecovery),
                            accentColor = Color(0xFFD97706),
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)))
                        AnalyticsMetricPill(
                            label = "Collection",
                            value = "$collectionPct%",
                            accentColor = if (collectionPct >= 75) TeaGreen else ChartClaimColor,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Text("CTN: $totalCtns", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ChartCtnColor)
                        Text("PKT: $totalPkts", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ChartPktColor)
                        Text("KGS: ${formatNumberClean(totalKgs)} kg", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ChartKgColor)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnalyticsMetricPill(
                            label = "Total CTN",
                            value = "$totalCtns CTN",
                            accentColor = ChartCtnColor,
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)))
                        AnalyticsMetricPill(
                            label = "Total PKT",
                            value = "$totalPkts PKT",
                            accentColor = ChartPktColor,
                            modifier = Modifier.weight(1f)
                        )
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)))
                        AnalyticsMetricPill(
                            label = "Total KGS",
                            value = "${formatNumberClean(totalKgs)} kg",
                            accentColor = ChartKgColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Text("Sale: ${formatRsCompactShort(totalSale)}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ChartSaleColor)
                        Text("Rec: ${formatRsCompactShort(totalRecovery)}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                        Text("$collectionPct% Rec", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Legend / Series Filter Row
            if (metricMode == AnalyticsMetricMode.SALES_RECOVERY) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartLegendDot("Sale (Rs)", ChartSaleColor)
                    ChartLegendDot("Recovery (Rs)", ChartRecoveryColor)
                    if (chartStyle == AnalyticsChartStyle.TREND || totalClaims > 0.0) {
                        ChartLegendDot("Claims/Ret", ChartClaimColor)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SeriesFilterPill(
                        label = "CTN",
                        color = ChartCtnColor,
                        selected = showCtns,
                        onClick = {
                            if (!showCtns || showPkts || showKgs) showCtns = !showCtns
                        },
                        tag = "analytics_series_ctn"
                    )
                    SeriesFilterPill(
                        label = "PKT",
                        color = ChartPktColor,
                        selected = showPkts,
                        onClick = {
                            if (!showPkts || showCtns || showKgs) showPkts = !showPkts
                        },
                        tag = "analytics_series_pkt"
                    )
                    SeriesFilterPill(
                        label = "KGS",
                        color = ChartKgColor,
                        selected = showKgs,
                        onClick = {
                            if (!showKgs || showCtns || showPkts) showKgs = !showKgs
                        },
                        tag = "analytics_series_kgs"
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Interactive tooltip banner when a point/bar is tapped or dragged over
            AnimatedVisibility(
                visible = selectedIndex in activeData.indices,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val pt = activeData.getOrNull(selectedIndex)
                if (pt != null) {
                    val rate = if (pt.netSale > 0.0) ((pt.recovery / pt.netSale) * 100).roundToInt() else 0
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag("analytics_tooltip_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = TeaGreenDark,
                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = pt.fullLabel,
                                        color = TeaGold,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "• $rate% rec",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Sale: ${formatRs(pt.netSale)}",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Rec: ${formatRs(pt.recovery)}",
                                        color = Color(0xFFFCE7A2),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "CTN: ${pt.totalCtns}",
                                        color = Color(0xFF86EFAC),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "PKT: ${pt.totalPkts}",
                                        color = Color(0xFFFDE68A),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "KGS: ${formatNumberClean(pt.totalKgs)} kg",
                                        color = Color(0xFF7DD3FC),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (pt.claimsOrReturns > 0.0) {
                                    Text(
                                        text = "Claims / Returns: ${formatRs(pt.claimsOrReturns)}",
                                        color = Color(0xFFFFB596),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            IconButton(
                                onClick = { selectedIndex = -1 },
                                modifier = Modifier.size(48.dp).testTag("analytics_tooltip_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close selected period details",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Chart body or empty state
            if (activeData.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "No ${periodMode.label.lowercase(Locale.US)} data yet",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Record a sale or recovery to visualize Sales, Recovery, CTN, PKT & KGS trends.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                InteractiveTrendCanvas(
                    data = activeData,
                    metricMode = metricMode,
                    style = chartStyle,
                    showCtns = showCtns,
                    showPkts = showPkts,
                    showKgs = showKgs,
                    selectedIndex = selectedIndex,
                    progress = progress,
                    onSelectIndex = { idx ->
                        selectedIndex = if (selectedIndex == idx) -1 else idx
                    },
                    onScrubIndex = { idx ->
                        selectedIndex = idx
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (selectedIndex in activeData.indices) {
                        "Slide across graph to compare periods • Tap to pin/clear"
                    } else {
                        "Tap or drag across the graph to inspect exact Sales, Recovery, CTN, PKT & KGS"
                    },
                    fontSize = 10.sp,
                    color = Color(0xFF6D8077),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SeriesFilterPill(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (selected) color else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AnalyticsMetricPill(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private data class ChartSeriesDescriptor(
    val color: Color,
    val isDashed: Boolean = false,
    val fillGradient: Boolean = false,
    val valueOf: (ChartTrendPoint) -> Double
)

@Composable
private fun InteractiveTrendCanvas(
    data: List<ChartTrendPoint>,
    metricMode: AnalyticsMetricMode,
    style: AnalyticsChartStyle,
    showCtns: Boolean,
    showPkts: Boolean,
    showKgs: Boolean,
    selectedIndex: Int,
    progress: Float,
    onSelectIndex: (Int) -> Unit,
    onScrubIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val axisTextColorArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val selectedAxisTextColorArgb = MaterialTheme.colorScheme.primary.toArgb()
    val yLabelPaint = remember(density, axisTextColorArgb) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = axisTextColorArgb
            textAlign = android.graphics.Paint.Align.RIGHT
            textSize = with(density) { 9.5.sp.toPx() }
        }
    }
    val xLabelPaint = remember(density, axisTextColorArgb) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = axisTextColorArgb
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = with(density) { 9.sp.toPx() }
        }
    }
    val xLabelSelectedPaint = remember(density, selectedAxisTextColorArgb) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = selectedAxisTextColorArgb
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = with(density) { 9.5.sp.toPx() }
            isFakeBoldText = true
        }
    }

    val seriesList = remember(metricMode, showCtns, showPkts, showKgs, data) {
        if (metricMode == AnalyticsMetricMode.SALES_RECOVERY) {
            buildList {
                add(ChartSeriesDescriptor(ChartSaleColor, fillGradient = true) { it.netSale })
                add(ChartSeriesDescriptor(ChartRecoveryColor) { it.recovery })
                if (data.any { it.claimsOrReturns > 0.0 }) {
                    add(ChartSeriesDescriptor(ChartClaimColor, isDashed = true) { it.claimsOrReturns })
                }
            }
        } else {
            buildList {
                if (showCtns) add(ChartSeriesDescriptor(ChartCtnColor, fillGradient = true) { it.totalCtns.toDouble() })
                if (showPkts) add(ChartSeriesDescriptor(ChartPktColor) { it.totalPkts.toDouble() })
                if (showKgs) add(ChartSeriesDescriptor(ChartKgColor) { it.totalKgs })
            }
        }
    }

    val rawMax = remember(data, seriesList) {
        max(
            1.0,
            data.maxOfOrNull { pt ->
                seriesList.maxOfOrNull { s -> s.valueOf(pt) } ?: 0.0
            } ?: 1.0
        )
    }
    val niceMax = remember(rawMax) { computeNiceCeiling(rawMax) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

    val leftMarginPx = with(density) { 46.dp.toPx() }
    val rightMarginPx = with(density) { 12.dp.toPx() }
    val topMarginPx = with(density) { 14.dp.toPx() }
    val bottomMarginPx = with(density) { 26.dp.toPx() }

    Box(
        modifier = modifier
            .testTag("sales_analytics_canvas")
            .semantics { contentDescription = "Interactive sales, recovery, and distribution trend chart" }
            .pointerInput(data.size) {
                detectTapGestures { offset ->
                    val plotW = (size.width - leftMarginPx - rightMarginPx).coerceAtLeast(1f)
                    if (offset.x >= leftMarginPx - 12f && offset.x <= size.width - rightMarginPx + 12f && data.isNotEmpty()) {
                        val slotW = plotW / data.size.toFloat()
                        val idx = floor((offset.x - leftMarginPx) / slotW).toInt()
                            .coerceIn(0, data.lastIndex)
                        onSelectIndex(idx)
                    }
                }
            }
            .pointerInput(data.size) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val plotW = (size.width - leftMarginPx - rightMarginPx).coerceAtLeast(1f)
                    if (data.isNotEmpty()) {
                        val slotW = plotW / data.size.toFloat()
                        val idx = floor((change.position.x - leftMarginPx) / slotW).toInt()
                            .coerceIn(0, data.lastIndex)
                        onScrubIndex(idx)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val plotLeft = leftMarginPx
            val plotRight = size.width - rightMarginPx
            val plotTop = topMarginPx
            val plotBottom = size.height - bottomMarginPx
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
            val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)

            val ticks = 4
            for (i in 0..ticks) {
                val frac = i.toFloat() / ticks.toFloat()
                val y = plotBottom - frac * plotHeight
                drawLine(
                    color = if (i == 0) TeaGreenPrimary.copy(alpha = 0.35f) else ChartGridColor,
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = if (i == 0) 2f else 1.4f,
                    pathEffect = if (i == 0) null else dashEffect
                )
                val tickVal = niceMax * frac
                drawContext.canvas.nativeCanvas.drawText(
                    formatAxisCompact(tickVal),
                    plotLeft - 8f,
                    y + (yLabelPaint.textSize * 0.35f),
                    yLabelPaint
                )
            }

            if (data.isEmpty() || seriesList.isEmpty()) return@Canvas
            val slotW = plotWidth / data.size.toFloat()

            // Highlight column for selected index
            if (selectedIndex in data.indices) {
                val hiX = plotLeft + selectedIndex * slotW
                drawRoundRect(
                    color = TeaGreenPrimary.copy(alpha = 0.09f),
                    topLeft = Offset(hiX + 2f, plotTop - 4f),
                    size = Size((slotW - 4f).coerceAtLeast(4f), plotHeight + 6f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }

            if (style == AnalyticsChartStyle.BARS) {
                val nonDashed = seriesList.filter { !it.isDashed }.ifEmpty { seriesList }
                val count = nonDashed.size.coerceAtLeast(1)
                val groupWidth = (slotW * 0.72f).coerceAtMost(with(density) { (18 * count).dp.toPx() })
                val gapPx = with(density) { 2.5.dp.toPx() }
                val barW = ((groupWidth - gapPx * (count - 1)) / count.toFloat()).coerceAtLeast(3.5f)
                val radius = CornerRadius(with(density) { 3.5.dp.toPx() }, with(density) { 3.5.dp.toPx() })

                data.forEachIndexed { idx, pt ->
                    val groupLeft = plotLeft + slotW * (idx + 0.5f) - (barW * count + gapPx * (count - 1)) / 2f
                    val isSel = idx == selectedIndex
                    nonDashed.forEachIndexed { sIdx, series ->
                        val v = series.valueOf(pt)
                        val frac = (v / niceMax).toFloat().coerceIn(0f, 1f) * progress
                        val barH = (frac * plotHeight).coerceAtLeast(if (v > 0.0 && progress > 0.05f) 3f else 0f)
                        if (barH > 0f) {
                            val drawColor = if (selectedIndex == -1 || isSel) series.color else series.color.copy(alpha = 0.38f)
                            drawRoundRect(
                                color = drawColor,
                                topLeft = Offset(groupLeft + sIdx * (barW + gapPx), plotBottom - barH),
                                size = Size(barW, barH),
                                cornerRadius = radius
                            )
                        }
                    }
                }
            } else {
                // Smooth Trend Curve + Gradient Area + Interactive Nodes
                if (selectedIndex in data.indices) {
                    val focusX = plotLeft + slotW * (selectedIndex + 0.5f)
                    drawLine(
                        color = TeaGreenPrimary.copy(alpha = 0.45f),
                        start = Offset(focusX, plotTop),
                        end = Offset(focusX, plotBottom),
                        strokeWidth = 2f,
                        pathEffect = dashEffect
                    )
                }

                seriesList.forEach { series ->
                    val pts = data.mapIndexed { idx, pt ->
                        val x = plotLeft + slotW * (idx + 0.5f)
                        val frac = (series.valueOf(pt) / niceMax).toFloat().coerceIn(0f, 1f) * progress
                        Offset(x, plotBottom - frac * plotHeight)
                    }

                    if (pts.size >= 2) {
                        if (series.fillGradient) {
                            val areaPath = buildSmoothPath(pts).apply {
                                lineTo(pts.last().x, plotBottom)
                                lineTo(pts.first().x, plotBottom)
                                close()
                            }
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        series.color.copy(alpha = 0.24f),
                                        series.color.copy(alpha = 0.02f)
                                    ),
                                    startY = plotTop,
                                    endY = plotBottom
                                )
                            )
                        }
                        drawPath(
                            path = buildSmoothPath(pts),
                            color = series.color,
                            style = Stroke(
                                width = if (series.isDashed) 3.2f else 4.8f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = if (series.isDashed) PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f) else null
                            )
                        )
                    }

                    pts.forEachIndexed { idx, p ->
                        val value = series.valueOf(data[idx])
                        if (!series.isDashed || value > 0.0) {
                            val r = if (idx == selectedIndex) 8.5f else 4.8f
                            drawCircle(color = Color.White, radius = r + 2.2f, center = p)
                            drawCircle(color = series.color, radius = r, center = p)
                        }
                    }
                }
            }

            // X-axis period labels (auto-thin if > 8 points so labels never collide)
            val labelStep = when {
                data.size > 10 -> 2
                else -> 1
            }
            data.forEachIndexed { idx, pt ->
                if (idx % labelStep == 0 || idx == data.lastIndex || idx == selectedIndex) {
                    val centerX = plotLeft + slotW * (idx + 0.5f)
                    val paint = if (idx == selectedIndex) xLabelSelectedPaint else xLabelPaint
                    drawContext.canvas.nativeCanvas.drawText(
                        pt.label,
                        centerX,
                        size.height - with(density) { 6.dp.toPx() },
                        paint
                    )
                }
            }
        }
    }
}

private fun buildSmoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    for (i in 0 until points.lastIndex) {
        val p0 = points[i]
        val p1 = points[i + 1]
        val midX = (p0.x + p1.x) / 2f
        path.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
    }
    return path
}

private fun computeNiceCeiling(value: Double): Double {
    if (value <= 0.0) return 100.0
    val exp = floor(log10(value))
    val base = 10.0.pow(exp)
    val fraction = value / base
    val niceFraction = when {
        fraction <= 1.0 -> 1.0
        fraction <= 1.5 -> 1.5
        fraction <= 2.0 -> 2.0
        fraction <= 3.0 -> 3.0
        fraction <= 5.0 -> 5.0
        fraction <= 7.5 -> 7.5
        else -> 10.0
    }
    return niceFraction * base
}

private fun formatAxisCompact(value: Double): String {
    if (value <= 0.0) return "0"
    return when {
        value >= 1_000_000 -> {
            val m = value / 1_000_000.0
            if (ceil(m) == m) String.format(Locale.US, "%.0fM", m)
            else String.format(Locale.US, "%.1fM", m)
        }
        value >= 1_000 -> {
            val k = value / 1_000.0
            if (ceil(k) == k) String.format(Locale.US, "%.0fk", k)
            else String.format(Locale.US, "%.1fk", k)
        }
        else -> String.format(Locale.US, "%.0f", value)
    }
}

private fun formatRsCompactShort(value: Double): String {
    val abs = kotlin.math.abs(value)
    return when {
        abs >= 1_000_000 -> String.format(Locale.US, "Rs %.2fM", value / 1_000_000.0)
        abs >= 100_000 -> String.format(Locale.US, "Rs %.1fk", value / 1_000.0)
        else -> formatRs(value)
    }
}

@Composable
fun SalesAnalyticsChartCard(
    transactions: List<TransactionRecord>,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    defaultMode: AnalyticsPeriodMode = AnalyticsPeriodMode.DAILY,
    defaultMetricMode: AnalyticsMetricMode = AnalyticsMetricMode.SALES_RECOVERY,
    defaultChartStyle: AnalyticsChartStyle = AnalyticsChartStyle.TREND,
    externalPeriodMode: AnalyticsPeriodMode? = null,
    onPeriodModeChange: ((AnalyticsPeriodMode) -> Unit)? = null
) {
    val dailyData = remember(transactions) {
        buildTrendPointsFromTransactions(transactions, AnalyticsPeriodMode.DAILY)
    }
    val weeklyData = remember(transactions) {
        buildTrendPointsFromTransactions(transactions, AnalyticsPeriodMode.WEEKLY)
    }
    val monthlyData = remember(transactions) {
        buildTrendPointsFromTransactions(transactions, AnalyticsPeriodMode.MONTHLY)
    }
    SalesAnalyticsChartCard(
        dailyData = dailyData,
        weeklyData = weeklyData,
        monthlyData = monthlyData,
        modifier = modifier,
        defaultMode = defaultMode,
        defaultMetricMode = defaultMetricMode,
        defaultChartStyle = defaultChartStyle,
        externalPeriodMode = externalPeriodMode,
        onPeriodModeChange = onPeriodModeChange,
        onClose = onClose
    )
}

fun buildTrendPointsFromTransactions(
    transactions: List<TransactionRecord>,
    mode: AnalyticsPeriodMode
): List<ChartTrendPoint> {
    if (transactions.isEmpty()) return emptyList()

    val cal = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
    }
    val dayShortFmt = SimpleDateFormat("dd MMM", Locale.US)
    val dayFullFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
    val monthShortFmt = SimpleDateFormat("MMM", Locale.US)
    val monthFullFmt = SimpleDateFormat("MMMM yyyy", Locale.US)

    class BucketAcc(
        val sortKey: Long,
        var shortLabel: String,
        var fullLabel: String,
        var netSale: Double = 0.0,
        var recovery: Double = 0.0,
        var claims: Double = 0.0,
        var ctns: Int = 0,
        var pkts: Int = 0,
        var kgs: Double = 0.0
    )

    val buckets = HashMap<Long, BucketAcc>(32)

    for (tx in transactions) {
        cal.timeInMillis = tx.date
        val sortKey: Long = when (mode) {
            AnalyticsPeriodMode.DAILY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            AnalyticsPeriodMode.WEEKLY -> {
                cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            AnalyticsPeriodMode.MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
        }

        val acc = buckets.getOrPut(sortKey) {
            val (sLabel, fLabel) = when (mode) {
                AnalyticsPeriodMode.DAILY -> {
                    val d = Date(sortKey)
                    dayShortFmt.format(d) to dayFullFmt.format(d)
                }
                AnalyticsPeriodMode.WEEKLY -> {
                    val wk = cal.get(Calendar.WEEK_OF_YEAR)
                    val yr = cal.get(Calendar.YEAR)
                    "W$wk" to "Week $wk, $yr"
                }
                AnalyticsPeriodMode.MONTHLY -> {
                    val d = Date(sortKey)
                    monthShortFmt.format(d) to monthFullFmt.format(d)
                }
            }
            BucketAcc(sortKey = sortKey, shortLabel = sLabel, fullLabel = fLabel)
        }

        when (tx.type) {
            "SALE" -> {
                acc.netSale += tx.totalAmount
                acc.recovery += tx.paidAmount
                for (item in tx.items) {
                    acc.ctns += item.resolvedCtns().toInt()
                    acc.pkts += item.resolvedPkts().toInt()
                    acc.kgs += item.resolvedMergedKgs()
                }
            }
            "PAYMENT_IN", "RECOVERY" -> {
                acc.recovery += if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
            }
            "CLAIM", "SALE_RETURN" -> {
                acc.claims += tx.totalAmount
            }
        }
    }

    val limit = when (mode) {
        AnalyticsPeriodMode.DAILY -> 10
        AnalyticsPeriodMode.WEEKLY -> 8
        AnalyticsPeriodMode.MONTHLY -> 6
    }

    return buckets.values
        .sortedBy { it.sortKey }
        .takeLast(limit)
        .map { acc ->
            ChartTrendPoint(
                label = acc.shortLabel,
                fullLabel = acc.fullLabel,
                netSale = acc.netSale,
                recovery = acc.recovery,
                claimsOrReturns = acc.claims,
                totalCtns = acc.ctns,
                totalPkts = acc.pkts,
                totalKgs = acc.kgs
            )
        }
}
