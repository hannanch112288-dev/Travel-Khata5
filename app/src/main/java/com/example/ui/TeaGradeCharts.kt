package com.example.ui

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GradeMetricMode
import com.example.data.GradePeriodBucket
import com.example.data.TeaGradeSeries
import com.example.util.formatNumberClean
import com.example.util.formatRs
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Recharts-style smooth multi-series area/line chart built natively in Jetpack Compose Canvas.
 * Supports tap and horizontal drag scrubbing to inspect period values per tea grade.
 */
@Composable
fun TeaGradeMultiLineChart(
    buckets: List<GradePeriodBucket>,
    activeGrades: List<TeaGradeSeries>,
    metric: GradeMetricMode,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
    animationKey: Any,
    modifier: Modifier = Modifier
) {
    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(animationKey) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    val density = LocalDensity.current
    val axisTextColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val dotHaloColor = MaterialTheme.colorScheme.surface

    val maxRaw = remember(buckets, activeGrades, metric) {
        buckets.maxOfOrNull { bucket ->
            activeGrades.maxOfOrNull { grade -> bucket.valueFor(grade.gradeKey, metric) } ?: 0.0
        } ?: 0.0
    }
    val niceCeiling = remember(maxRaw) { computeNiceCeilingValue(maxRaw) }

    val yPaint = remember(density, axisTextColor) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisTextColor
            textSize = with(density) { 10.sp.toPx() }
            textAlign = Paint.Align.RIGHT
        }
    }
    val xPaint = remember(density, axisTextColor) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisTextColor
            textSize = with(density) { 10.sp.toPx() }
            textAlign = Paint.Align.CENTER
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .semantics {
                contentDescription = "Weekly and monthly tea grade trend line chart"
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(buckets.size) {
                    detectTapGestures { offset ->
                        if (buckets.isEmpty()) return@detectTapGestures
                        val leftPad = 48.dp.toPx()
                        val rightPad = 14.dp.toPx()
                        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val idx = nearestBucketIndex(offset.x, leftPad, plotW, buckets.size)
                        onSelectIndex(if (selectedIndex == idx) null else idx)
                    }
                }
                .pointerInput(buckets.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (buckets.isEmpty()) return@detectHorizontalDragGestures
                            val leftPad = 48.dp.toPx()
                            val rightPad = 14.dp.toPx()
                            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            onSelectIndex(nearestBucketIndex(offset.x, leftPad, plotW, buckets.size))
                        },
                        onHorizontalDrag = { change, _ ->
                            if (buckets.isEmpty()) return@detectHorizontalDragGestures
                            val leftPad = 48.dp.toPx()
                            val rightPad = 14.dp.toPx()
                            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            onSelectIndex(nearestBucketIndex(change.position.x, leftPad, plotW, buckets.size))
                        }
                    )
                }
        ) {
            val leftPad = 48.dp.toPx()
            val rightPad = 14.dp.toPx()
            val topPad = 16.dp.toPx()
            val bottomPad = 28.dp.toPx()
            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val baselineY = topPad + plotH

            // Horizontal dashed gridlines & Y-axis labels
            val steps = 4
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            for (s in 0..steps) {
                val frac = s.toFloat() / steps
                val y = baselineY - frac * plotH
                val labelVal = niceCeiling * frac
                drawLine(
                    color = if (s == 0) gridColor.copy(alpha = 0.6f) else gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotW, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (s == 0) null else dashEffect
                )
                drawContext.canvas.nativeCanvas.drawText(
                    formatGradeAxisValue(labelVal, metric),
                    leftPad - 6.dp.toPx(),
                    y + 3.5.dp.toPx(),
                    yPaint
                )
            }

            if (buckets.isEmpty()) return@Canvas

            val stepX = if (buckets.size > 1) plotW / (buckets.size - 1) else 0f
            fun xFor(i: Int): Float =
                if (buckets.size == 1) leftPad + plotW / 2f else leftPad + i * stepX

            fun yFor(value: Double): Float {
                val ratio = (value / niceCeiling).coerceIn(0.0, 1.0).toFloat()
                return baselineY - ratio * plotH
            }

            // X-axis labels (avoid crowding if > 7)
            val labelStride = if (buckets.size > 7) 2 else 1
            buckets.forEachIndexed { idx, bucket ->
                if (idx % labelStride == 0 || idx == buckets.lastIndex) {
                    drawContext.canvas.nativeCanvas.drawText(
                        bucket.label,
                        xFor(idx),
                        size.height - 6.dp.toPx(),
                        xPaint
                    )
                }
            }

            // Selected column crosshair
            val activeIdx = selectedIndex?.takeIf { it in buckets.indices }
            if (activeIdx != null) {
                val cx = xFor(activeIdx)
                drawLine(
                    color = crosshairColor,
                    start = Offset(cx, topPad),
                    end = Offset(cx, baselineY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
            }

            // Clip reveal horizontally for smooth drawing entrance
            val revealWidth = leftPad + plotW * revealProgress.value + rightPad
            clipRect(left = 0f, top = 0f, right = revealWidth, bottom = size.height) {
                activeGrades.asReversed().forEach { grade ->
                    val seriesColor = Color(grade.colorArgb)
                    val points = buckets.mapIndexed { idx, bucket ->
                        Offset(xFor(idx), yFor(bucket.valueFor(grade.gradeKey, metric)))
                    }
                    if (points.isEmpty()) return@forEach

                    val linePath = buildSmoothCurvePath(points)
                    val areaPath = Path().apply {
                        addPath(linePath)
                        lineTo(points.last().x, baselineY)
                        lineTo(points.first().x, baselineY)
                        close()
                    }

                    // Soft vertical gradient fill under each curve
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                seriesColor.copy(alpha = if (activeGrades.size == 1) 0.28f else 0.12f),
                                seriesColor.copy(alpha = 0.01f)
                            ),
                            startY = topPad,
                            endY = baselineY
                        )
                    )

                    // Smooth curve stroke
                    drawPath(
                        path = linePath,
                        color = seriesColor,
                        style = Stroke(
                            width = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Draw subtle dots on data points, larger ringed dot on selected column
                    points.forEachIndexed { idx, pt ->
                        val isSelected = idx == activeIdx
                        if (isSelected) {
                            drawCircle(
                                color = seriesColor.copy(alpha = 0.22f),
                                radius = 9.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = dotHaloColor,
                                radius = 5.5.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = seriesColor,
                                radius = 3.8.dp.toPx(),
                                center = pt
                            )
                        } else if (buckets.size <= 8) {
                            drawCircle(
                                color = dotHaloColor,
                                radius = 3.6.dp.toPx(),
                                center = pt
                            )
                            drawCircle(
                                color = seriesColor,
                                radius = 2.4.dp.toPx(),
                                center = pt
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Stacked vertical bar chart showing period totals broken down by active tea grades.
 */
@Composable
fun TeaGradeStackedBarChart(
    buckets: List<GradePeriodBucket>,
    activeGrades: List<TeaGradeSeries>,
    metric: GradeMetricMode,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
    animationKey: Any,
    modifier: Modifier = Modifier
) {
    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(animationKey) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
    }

    val density = LocalDensity.current
    val axisTextColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val highlightBandColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    val segmentGapColor = MaterialTheme.colorScheme.surface

    val activeKeys = remember(activeGrades) { activeGrades.map { it.gradeKey }.toSet() }
    val maxRaw = remember(buckets, activeKeys, metric) {
        buckets.maxOfOrNull { it.totalFor(metric, activeKeys) } ?: 0.0
    }
    val niceCeiling = remember(maxRaw) { computeNiceCeilingValue(maxRaw) }

    val yPaint = remember(density, axisTextColor) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisTextColor
            textSize = with(density) { 10.sp.toPx() }
            textAlign = Paint.Align.RIGHT
        }
    }
    val xPaint = remember(density, axisTextColor) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisTextColor
            textSize = with(density) { 10.sp.toPx() }
            textAlign = Paint.Align.CENTER
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .semantics {
                contentDescription = "Stacked bar chart comparing tea grades per period"
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(buckets.size) {
                    detectTapGestures { offset ->
                        if (buckets.isEmpty()) return@detectTapGestures
                        val leftPad = 48.dp.toPx()
                        val rightPad = 14.dp.toPx()
                        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val slotW = plotW / buckets.size
                        val idx = ((offset.x - leftPad) / slotW).toInt().coerceIn(0, buckets.lastIndex)
                        onSelectIndex(if (selectedIndex == idx) null else idx)
                    }
                }
        ) {
            val leftPad = 48.dp.toPx()
            val rightPad = 14.dp.toPx()
            val topPad = 16.dp.toPx()
            val bottomPad = 28.dp.toPx()
            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val baselineY = topPad + plotH

            val steps = 4
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            for (s in 0..steps) {
                val frac = s.toFloat() / steps
                val y = baselineY - frac * plotH
                drawLine(
                    color = if (s == 0) gridColor.copy(alpha = 0.6f) else gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotW, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (s == 0) null else dashEffect
                )
                drawContext.canvas.nativeCanvas.drawText(
                    formatGradeAxisValue(niceCeiling * frac, metric),
                    leftPad - 6.dp.toPx(),
                    y + 3.5.dp.toPx(),
                    yPaint
                )
            }

            if (buckets.isEmpty()) return@Canvas

            val slotW = plotW / buckets.size
            val barW = (slotW * 0.56f).coerceIn(14.dp.toPx(), 38.dp.toPx())
            val labelStride = if (buckets.size > 7) 2 else 1

            buckets.forEachIndexed { idx, bucket ->
                val centerX = leftPad + slotW * (idx + 0.5f)
                val barLeft = centerX - barW / 2f

                if (idx == selectedIndex) {
                    drawRoundRect(
                        color = highlightBandColor,
                        topLeft = Offset(leftPad + slotW * idx + 2.dp.toPx(), topPad),
                        size = Size(slotW - 4.dp.toPx(), plotH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }

                var currentY = baselineY
                val nonZeroGrades = activeGrades.filter { bucket.valueFor(it.gradeKey, metric) > 0.0 }
                nonZeroGrades.forEachIndexed { gIdx, grade ->
                    val valNum = bucket.valueFor(grade.gradeKey, metric)
                    val segH = ((valNum / niceCeiling).toFloat() * plotH * revealProgress.value)
                        .coerceAtLeast(1.5.dp.toPx())
                    val segTop = (currentY - segH).coerceAtLeast(topPad)
                    val actualH = (currentY - segTop).coerceAtLeast(0f)

                    val isTop = gIdx == nonZeroGrades.lastIndex
                    if (isTop) {
                        drawRoundRect(
                            color = Color(grade.colorArgb),
                            topLeft = Offset(barLeft, segTop),
                            size = Size(barW, actualH),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                        if (actualH > 8.dp.toPx() && nonZeroGrades.size > 1) {
                            drawRect(
                                color = Color(grade.colorArgb),
                                topLeft = Offset(barLeft, currentY - 5.dp.toPx()),
                                size = Size(barW, 5.dp.toPx())
                            )
                        }
                    } else {
                        drawRect(
                            color = Color(grade.colorArgb),
                            topLeft = Offset(barLeft, segTop),
                            size = Size(barW, actualH)
                        )
                    }

                    if (gIdx < nonZeroGrades.lastIndex) {
                        drawLine(
                            color = segmentGapColor,
                            start = Offset(barLeft, segTop),
                            end = Offset(barLeft + barW, segTop),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }
                    currentY = segTop
                }

                if (idx % labelStride == 0 || idx == buckets.lastIndex) {
                    drawContext.canvas.nativeCanvas.drawText(
                        bucket.label,
                        centerX,
                        size.height - 6.dp.toPx(),
                        xPaint
                    )
                }
            }
        }
    }
}

/**
 * Interactive Donut / Ring Chart displaying each tea grade's % share.
 */
@Composable
fun TeaGradeDonutChart(
    grades: List<TeaGradeSeries>,
    metric: GradeMetricMode,
    highlightedGradeKey: String?,
    onSelectGrade: (String?) -> Unit,
    animationKey: Any,
    modifier: Modifier = Modifier
) {
    val sweepProgress = remember { Animatable(0f) }
    LaunchedEffect(animationKey) {
        sweepProgress.snapTo(0f)
        sweepProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
        )
    }

    val total = remember(grades, metric) { grades.sumOf { it.valueFor(metric) } }
    val highlighted = remember(grades, highlightedGradeKey) {
        grades.firstOrNull { it.gradeKey == highlightedGradeKey }
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier
            .size(168.dp)
            .semantics {
                contentDescription = "Donut chart showing share breakdown by tea grade"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(grades, total) {
                    detectTapGestures { offset ->
                        if (grades.isEmpty() || total <= 0.0) return@detectTapGestures
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = sqrt(dx * dx + dy * dy)
                        val minDim = minOf(size.width, size.height).toFloat()
                        if (dist < minDim * 0.22f || dist > minDim * 0.52f) {
                            onSelectGrade(null)
                            return@detectTapGestures
                        }
                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (angle < 0f) angle += 360f
                        var accum = 0f
                        for (g in grades) {
                            val slice = ((g.valueFor(metric) / total) * 360.0).toFloat()
                            if (angle in accum..(accum + slice)) {
                                onSelectGrade(if (highlightedGradeKey == g.gradeKey) null else g.gradeKey)
                                return@detectTapGestures
                            }
                            accum += slice
                        }
                    }
                }
        ) {
            val strokePx = 22.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Base track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx)
            )

            if (total <= 0.0) return@Canvas

            var startAngle = -90f
            val gapDeg = if (grades.size > 1) 2.2f else 0f
            grades.forEach { g ->
                val rawSweep = ((g.valueFor(metric) / total) * 360.0).toFloat()
                val drawSweep = (rawSweep * sweepProgress.value - gapDeg).coerceAtLeast(0.5f)
                val isSelected = highlightedGradeKey == g.gradeKey
                val alpha = if (highlightedGradeKey == null || isSelected) 1f else 0.30f
                val effectiveStroke = if (isSelected) strokePx + 5.dp.toPx() else strokePx

                drawArc(
                    color = Color(g.colorArgb).copy(alpha = alpha),
                    startAngle = startAngle,
                    sweepAngle = drawSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = effectiveStroke, cap = StrokeCap.Butt)
                )
                startAngle += rawSweep
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            Text(
                text = highlighted?.shortLabel ?: "Total",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (highlighted != null) {
                    formatMetricCompact(highlighted.valueFor(metric), metric)
                } else {
                    formatMetricCompact(total, metric)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (highlighted != null) {
                Text(
                    text = "${highlighted.shareFor(metric).roundToInt()}% share",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(highlighted.colorArgb)
                )
            }
        }
    }
}

/**
 * Tooltip card displayed when the user taps or scrubs a period column on either chart.
 */
@Composable
fun TeaGradeTooltipCard(
    bucket: GradePeriodBucket,
    activeGrades: List<TeaGradeSeries>,
    metric: GradeMetricMode,
    modifier: Modifier = Modifier
) {
    val activeKeys = activeGrades.map { it.gradeKey }.toSet()
    val periodTotal = bucket.totalFor(metric, activeKeys)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                shape = RoundedCornerShape(14.dp)
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = bucket.fullLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${bucket.billCount} sale bills",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = formatMetricFull(periodTotal, metric),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(6.dp))

            activeGrades.forEach { grade ->
                val value = bucket.valueFor(grade.gradeKey, metric)
                val share = if (periodTotal > 0.0) (value / periodTotal) * 100.0 else 0.0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(grade.colorArgb))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = grade.shortLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatMetricFull(value, metric),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${share.roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(34.dp)
                    )
                }
            }
        }
    }
}

private fun buildSmoothCurvePath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 1) return path
    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }
    for (i in 0 until points.lastIndex) {
        val p0 = points[i]
        val p1 = points[i + 1]
        val midX = (p0.x + p1.x) / 2f
        path.cubicTo(
            midX, p0.y,
            midX, p1.y,
            p1.x, p1.y
        )
    }
    return path
}

private fun nearestBucketIndex(touchX: Float, leftPad: Float, plotW: Float, count: Int): Int {
    if (count <= 1) return 0
    val stepX = plotW / (count - 1)
    return ((touchX - leftPad) / stepX).roundToInt().coerceIn(0, count - 1)
}

fun computeNiceCeilingValue(maxVal: Double): Double {
    if (maxVal <= 0.0) return 100.0
    val exponent = floor(log10(maxVal))
    val base = 10.0.pow(exponent)
    val fraction = maxVal / base
    val niceFraction = when {
        fraction <= 1.0 -> 1.0
        fraction <= 1.5 -> 1.5
        fraction <= 2.0 -> 2.0
        fraction <= 3.0 -> 3.0
        fraction <= 5.0 -> 5.0
        fraction <= 7.5 -> 7.5
        else -> 10.0
    }
    return ceil(niceFraction * base).coerceAtLeast(1.0)
}

fun formatGradeAxisValue(value: Double, metric: GradeMetricMode): String {
    if (value <= 0.0) return "0"
    return when (metric) {
        GradeMetricMode.REVENUE -> formatCompactNumber(value)
        GradeMetricMode.VOLUME_KG -> "${formatCompactNumber(value)}"
        GradeMetricMode.CARTONS -> formatCompactNumber(value)
    }
}

fun formatCompactNumber(value: Double): String {
    val absVal = kotlin.math.abs(value)
    return when {
        absVal >= 1_000_000 -> String.format(java.util.Locale.ENGLISH, "%.1fM", value / 1_000_000.0)
        absVal >= 1_000 -> {
            val k = value / 1_000.0
            if (k >= 100 || k % 1.0 < 0.05) "${k.roundToInt()}k"
            else String.format(java.util.Locale.ENGLISH, "%.1fk", k)
        }
        else -> formatNumberClean(value)
    }
}

fun formatMetricCompact(value: Double, metric: GradeMetricMode): String = when (metric) {
    GradeMetricMode.REVENUE -> "Rs ${formatCompactNumber(value)}"
    GradeMetricMode.VOLUME_KG -> "${formatCompactNumber(value)} kg"
    GradeMetricMode.CARTONS -> "${formatNumberClean(value)} ctn"
}

fun formatMetricFull(value: Double, metric: GradeMetricMode): String = when (metric) {
    GradeMetricMode.REVENUE -> formatRs(value)
    GradeMetricMode.VOLUME_KG -> "${formatNumberClean(value)} KG"
    GradeMetricMode.CARTONS -> "${value.roundToInt()} CTN"
}
