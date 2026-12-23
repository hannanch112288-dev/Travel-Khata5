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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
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
import com.example.data.TransactionRecord
import java.text.SimpleDateFormat
import java.util.Date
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
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.util.formatRs
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class AnalyticsPeriodMode(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class AnalyticsChartStyle(val label: String) {
    BARS("Bars"),
    TREND("Trend")
}

data class ChartTrendPoint(
    val label: String,
    val fullLabel: String,
    val netSale: Double,
    val recovery: Double,
    val claimsOrReturns: Double
)

private val ChartSaleColor = TeaGreenPrimary
private val ChartRecoveryColor = TeaGold
private val ChartClaimColor = Color(0xFFC2410C)
private val ChartGridColor = Color(0xFFD5E1DA)
private val ChartAxisTextColor = Color(0xFF566B62)

@Composable
fun SalesAnalyticsChartCard(
    weeklyData: List<ChartTrendPoint>,
    monthlyData: List<ChartTrendPoint>,
    modifier: Modifier = Modifier,
    defaultMode: AnalyticsPeriodMode = AnalyticsPeriodMode.WEEKLY,
    onClose: (() -> Unit)? = null
) {
    var periodMode by remember { mutableStateOf(defaultMode) }
    var chartStyle by remember { mutableStateOf(AnalyticsChartStyle.BARS) }
    var selectedIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(defaultMode) {
        periodMode = defaultMode
        selectedIndex = -1
    }

    val activeData = remember(periodMode, weeklyData, monthlyData) {
        when (periodMode) {
            AnalyticsPeriodMode.WEEKLY -> weeklyData
            AnalyticsPeriodMode.MONTHLY -> monthlyData
        }
    }

    LaunchedEffect(activeData.size, periodMode) {
        if (selectedIndex >= activeData.size) {
            selectedIndex = -1
        }
    }

    val totalSale = remember(activeData) { activeData.sumOf { it.netSale } }
    val totalRecovery = remember(activeData) { activeData.sumOf { it.recovery } }
    val totalClaims = remember(activeData) { activeData.sumOf { it.claimsOrReturns } }
    val collectionPct = remember(totalSale, totalRecovery) {
        if (totalSale > 0.0) ((totalRecovery / totalSale) * 100.0).coerceAtMost(999.0).roundToInt()
        else if (totalRecovery > 0.0) 100 else 0
    }

    val progressAnim = remember { Animatable(0f) }
    LaunchedEffect(periodMode, chartStyle, activeData) {
        progressAnim.snapTo(0f)
        progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
    }
    val progress = progressAnim.value

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sales_analytics_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.96f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            // Header row: Title + Weekly/Monthly toggle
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
                            .background(
                                Brush.linearGradient(
                                    listOf(TeaGreenDark, TeaGreenPrimary)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = "Sales analytics chart",
                            tint = TeaGold,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Sales Analytics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TeaGreenDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (periodMode == AnalyticsPeriodMode.WEEKLY) {
                                "Last ${activeData.size.coerceAtLeast(1)} weeks trend"
                            } else {
                                "Last ${activeData.size.coerceAtLeast(1)} months trend"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF5D7067),
                            maxLines = 1
                        )
                    }
                }

                // Weekly / Monthly segmented toggle
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFEDF3F0))
                        .padding(horizontal = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnalyticsPeriodMode.entries.forEach { mode ->
                        val isSelected = periodMode == mode
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) TeaGreenPrimary else Color.Transparent)
                                .clickable {
                                    periodMode = mode
                                    selectedIndex = -1
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("analytics_mode_${mode.name.lowercase(Locale.US)}")
                                .semantics {
                                    contentDescription = "Show ${mode.label.lowercase(Locale.US)} sales chart"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else TeaGreenDark
                            )
                        }
                    }
                }

                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_sales_analytics_chart_button")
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

            Spacer(Modifier.height(10.dp))

            // KPI summary strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF3F8F5))
                    .border(1.dp, Color(0xFFDDE9E2), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnalyticsMetricPill(
                    label = "Net Sale",
                    value = formatRsCompactShort(totalSale),
                    accentColor = ChartSaleColor,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(Color(0xFFD3E0D8))
                )
                AnalyticsMetricPill(
                    label = "Recovery",
                    value = formatRsCompactShort(totalRecovery),
                    accentColor = Color(0xFF9C7808),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .background(Color(0xFFD3E0D8))
                )
                AnalyticsMetricPill(
                    label = "Collection",
                    value = "$collectionPct%",
                    accentColor = if (collectionPct >= 75) TeaGreen else ChartClaimColor,
                    modifier = Modifier.weight(0.85f)
                )
            }

            Spacer(Modifier.height(10.dp))

            // Style toggle + legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    ChartLegendDot("Sale", ChartSaleColor)
                    ChartLegendDot("Recovery", ChartRecoveryColor)
                    if (chartStyle == AnalyticsChartStyle.TREND || totalClaims > 0.0) {
                        ChartLegendDot("Claim/Ret", ChartClaimColor)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnalyticsChartStyle.entries.forEach { style ->
                        val active = chartStyle == style
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) TeaGreenDark else Color(0xFFEDF3F0),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { chartStyle = style }
                                .testTag("analytics_style_${style.name.lowercase(Locale.US)}")
                                .semantics {
                                    contentDescription = "Switch to ${style.label} chart view"
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (style == AnalyticsChartStyle.BARS) Icons.Rounded.BarChart else Icons.Rounded.ShowChart,
                                    contentDescription = null,
                                    tint = if (active) TeaGold else TeaGreenDark,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = style.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) Color.White else TeaGreenDark
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Interactive tooltip banner when a point is selected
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
                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = pt.fullLabel,
                                        color = TeaGold,
                                        fontSize = 12.sp,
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
                                Spacer(Modifier.height(3.dp))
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
                                modifier = Modifier.testTag("analytics_tooltip_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close selected period details",
                                    tint = Color.White.copy(alpha = 0.8f),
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
                        .height(150.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF6F9F7))
                        .border(1.dp, Color(0xFFDDE7E1), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Analytics,
                            contentDescription = null,
                            tint = TeaGreenPrimary.copy(alpha = 0.45f),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "No ${periodMode.label.lowercase(Locale.US)} sales data yet",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TeaGreenDark
                        )
                        Text(
                            text = "Add a sale or recovery to see trend charts.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF60746B),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                SalesTrendCanvas(
                    data = activeData,
                    style = chartStyle,
                    selectedIndex = selectedIndex,
                    progress = progress,
                    onSelectIndex = { idx ->
                        selectedIndex = if (selectedIndex == idx) -1 else idx
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(198.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (selectedIndex in activeData.indices) {
                        "Tap another bar or point to compare • Tap again to clear"
                    } else {
                        "Tap any ${if (periodMode == AnalyticsPeriodMode.WEEKLY) "week" else "month"} on the chart to inspect exact Rs amounts"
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
            color = Color(0xFF5D7067),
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
            fontSize = 10.sp,
            color = TeaGreenDark,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun SalesTrendCanvas(
    data: List<ChartTrendPoint>,
    style: AnalyticsChartStyle,
    selectedIndex: Int,
    progress: Float,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val yLabelPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = ChartAxisTextColor.toArgb()
            textAlign = android.graphics.Paint.Align.RIGHT
            textSize = with(density) { 9.5.sp.toPx() }
        }
    }
    val xLabelPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = ChartAxisTextColor.toArgb()
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = with(density) { 9.5.sp.toPx() }
        }
    }
    val xLabelSelectedPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = TeaGreenDark.toArgb()
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = with(density) { 9.5.sp.toPx() }
            isFakeBoldText = true
        }
    }

    val rawMax = remember(data) {
        max(
            1.0,
            data.maxOfOrNull { max(it.netSale, max(it.recovery, it.claimsOrReturns)) } ?: 1.0
        )
    }
    val niceMax = remember(rawMax) { computeNiceCeiling(rawMax) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

    val leftMarginPx = with(density) { 46.dp.toPx() }
    val rightMarginPx = with(density) { 12.dp.toPx() }
    val topMarginPx = with(density) { 12.dp.toPx() }
    val bottomMarginPx = with(density) { 26.dp.toPx() }

    Box(
        modifier = modifier
            .testTag("sales_analytics_canvas")
            .semantics { contentDescription = "Interactive sales and recovery chart" }
            .pointerInput(data.size) {
                detectTapGestures { offset ->
                    val plotW = (size.width - leftMarginPx - rightMarginPx).coerceAtLeast(1f)
                    if (offset.x >= leftMarginPx - 8f && offset.x <= size.width - rightMarginPx + 8f && data.isNotEmpty()) {
                        val slotW = plotW / data.size.toFloat()
                        val idx = floor(((offset.x - leftMarginPx) / slotW)).toInt()
                            .coerceIn(0, data.lastIndex)
                        onSelectIndex(idx)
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
                    strokeWidth = if (i == 0) 2f else 1.5f,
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

            if (data.isEmpty()) return@Canvas
            val slotW = plotWidth / data.size.toFloat()

            // Highlight column for selected index
            if (selectedIndex in data.indices) {
                val hiX = plotLeft + selectedIndex * slotW
                drawRoundRect(
                    color = TeaGreenPrimary.copy(alpha = 0.08f),
                    topLeft = Offset(hiX + 2f, plotTop - 4f),
                    size = Size((slotW - 4f).coerceAtLeast(4f), plotHeight + 6f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }

            if (style == AnalyticsChartStyle.BARS) {
                val pairWidth = (slotW * 0.68f).coerceAtMost(with(density) { 42.dp.toPx() })
                val gapPx = with(density) { 3.dp.toPx() }
                val barW = ((pairWidth - gapPx) / 2f).coerceAtLeast(4f)
                val radius = CornerRadius(with(density) { 4.dp.toPx() }, with(density) { 4.dp.toPx() })

                data.forEachIndexed { idx, pt ->
                    val centerX = plotLeft + slotW * (idx + 0.5f)
                    val saleFrac = (pt.netSale / niceMax).toFloat().coerceIn(0f, 1f) * progress
                    val recFrac = (pt.recovery / niceMax).toFloat().coerceIn(0f, 1f) * progress

                    val saleH = (saleFrac * plotHeight).coerceAtLeast(if (pt.netSale > 0.0 && progress > 0.05f) 3f else 0f)
                    val recH = (recFrac * plotHeight).coerceAtLeast(if (pt.recovery > 0.0 && progress > 0.05f) 3f else 0f)

                    val isSel = idx == selectedIndex
                    val saleColor = if (selectedIndex == -1 || isSel) ChartSaleColor else ChartSaleColor.copy(alpha = 0.42f)
                    val recColor = if (selectedIndex == -1 || isSel) ChartRecoveryColor else ChartRecoveryColor.copy(alpha = 0.42f)

                    if (saleH > 0f) {
                        drawRoundRect(
                            color = saleColor,
                            topLeft = Offset(centerX - barW - gapPx / 2f, plotBottom - saleH),
                            size = Size(barW, saleH),
                            cornerRadius = radius
                        )
                    }
                    if (recH > 0f) {
                        drawRoundRect(
                            color = recColor,
                            topLeft = Offset(centerX + gapPx / 2f, plotBottom - recH),
                            size = Size(barW, recH),
                            cornerRadius = radius
                        )
                    }
                }
            } else {
                // Smooth Trend Line + Area Fill
                val salePts = data.mapIndexed { idx, pt ->
                    val x = plotLeft + slotW * (idx + 0.5f)
                    val frac = (pt.netSale / niceMax).toFloat().coerceIn(0f, 1f) * progress
                    Offset(x, plotBottom - frac * plotHeight)
                }
                val recPts = data.mapIndexed { idx, pt ->
                    val x = plotLeft + slotW * (idx + 0.5f)
                    val frac = (pt.recovery / niceMax).toFloat().coerceIn(0f, 1f) * progress
                    Offset(x, plotBottom - frac * plotHeight)
                }
                val claimPts = data.mapIndexed { idx, pt ->
                    val x = plotLeft + slotW * (idx + 0.5f)
                    val frac = (pt.claimsOrReturns / niceMax).toFloat().coerceIn(0f, 1f) * progress
                    Offset(x, plotBottom - frac * plotHeight)
                }

                // Vertical focus guide when tapped
                if (selectedIndex in salePts.indices) {
                    val focusX = salePts[selectedIndex].x
                    drawLine(
                        color = TeaGreenPrimary.copy(alpha = 0.45f),
                        start = Offset(focusX, plotTop),
                        end = Offset(focusX, plotBottom),
                        strokeWidth = 2f,
                        pathEffect = dashEffect
                    )
                }

                // Sale area gradient
                if (salePts.size >= 2) {
                    val areaPath = buildSmoothPath(salePts).apply {
                        lineTo(salePts.last().x, plotBottom)
                        lineTo(salePts.first().x, plotBottom)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ChartSaleColor.copy(alpha = 0.24f),
                                ChartSaleColor.copy(alpha = 0.02f)
                            ),
                            startY = plotTop,
                            endY = plotBottom
                        )
                    )
                    drawPath(
                        path = buildSmoothPath(salePts),
                        color = ChartSaleColor,
                        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (recPts.size >= 2) {
                    drawPath(
                        path = buildSmoothPath(recPts),
                        color = ChartRecoveryColor,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (data.any { it.claimsOrReturns > 0.0 } && claimPts.size >= 2) {
                    drawPath(
                        path = buildSmoothPath(claimPts),
                        color = ChartClaimColor,
                        style = Stroke(
                            width = 3.2f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                        )
                    )
                }

                // Draw dots
                salePts.forEachIndexed { idx, p ->
                    val r = if (idx == selectedIndex) 9f else 5.5f
                    drawCircle(color = Color.White, radius = r + 2.5f, center = p)
                    drawCircle(color = ChartSaleColor, radius = r, center = p)
                }
                recPts.forEachIndexed { idx, p ->
                    val r = if (idx == selectedIndex) 8f else 5f
                    drawCircle(color = Color.White, radius = r + 2f, center = p)
                    drawCircle(color = ChartRecoveryColor, radius = r, center = p)
                }
                if (data.any { it.claimsOrReturns > 0.0 }) {
                    claimPts.forEachIndexed { idx, p ->
                        if (data[idx].claimsOrReturns > 0.0) {
                            val r = if (idx == selectedIndex) 6.5f else 4f
                            drawCircle(color = Color.White, radius = r + 1.5f, center = p)
                            drawCircle(color = ChartClaimColor, radius = r, center = p)
                        }
                    }
                }
            }

            // X-axis period labels
            data.forEachIndexed { idx, pt ->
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
    if (value <= 0.0) return 1000.0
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
    defaultMode: AnalyticsPeriodMode = AnalyticsPeriodMode.WEEKLY
) {
    val weeklyData = remember(transactions) {
        buildTrendPointsFromTransactions(transactions, AnalyticsPeriodMode.WEEKLY)
    }
    val monthlyData = remember(transactions) {
        buildTrendPointsFromTransactions(transactions, AnalyticsPeriodMode.MONTHLY)
    }
    SalesAnalyticsChartCard(
        weeklyData = weeklyData,
        monthlyData = monthlyData,
        modifier = modifier,
        defaultMode = defaultMode,
        onClose = onClose
    )
}

private fun buildTrendPointsFromTransactions(
    transactions: List<TransactionRecord>,
    mode: AnalyticsPeriodMode
): List<ChartTrendPoint> {
    val pattern = when (mode) {
        AnalyticsPeriodMode.WEEKLY -> "'Week' w - yyyy"
        AnalyticsPeriodMode.MONTHLY -> "MMM yyyy"
    }
    val sdf = SimpleDateFormat(pattern, Locale.US)
    val grouped = transactions.sortedBy { it.date }.groupBy { sdf.format(Date(it.date)) }
    if (grouped.isEmpty()) {
        return listOf(
            ChartTrendPoint(
                label = if (mode == AnalyticsPeriodMode.WEEKLY) "W1" else "M1",
                fullLabel = if (mode == AnalyticsPeriodMode.WEEKLY) "Week 1" else "Month 1",
                netSale = 0.0,
                recovery = 0.0,
                claimsOrReturns = 0.0
            )
        )
    }
    return grouped.map { (label, txList) ->
        val netSale = txList.filter { it.type == "SALE" }.sumOf { it.totalAmount }
        val recovery = txList.filter { it.type == "PAYMENT_IN" || it.type == "RECOVERY" }
            .sumOf { if (it.paidAmount > 0) it.paidAmount else it.totalAmount }
        val claims = txList.filter { it.type == "CLAIM" }.sumOf { it.totalAmount }
        val shortLabel = when (mode) {
            AnalyticsPeriodMode.WEEKLY -> label.replace("Week ", "W").substringBefore(" -")
            AnalyticsPeriodMode.MONTHLY -> label.substringBefore(" ")
        }
        ChartTrendPoint(
            label = shortLabel,
            fullLabel = label,
            netSale = netSale,
            recovery = recovery,
            claimsOrReturns = claims
        )
    }.takeLast(if (mode == AnalyticsPeriodMode.WEEKLY) 8 else 6)
}

