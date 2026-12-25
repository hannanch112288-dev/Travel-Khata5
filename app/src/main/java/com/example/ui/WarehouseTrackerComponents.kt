package com.example.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DEFAULT_WAREHOUSE_NAME
import com.example.data.StockSyncState
import com.example.data.StockSyncStatus
import com.example.data.TeaItem
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed

data class WarehouseSummary(
    val name: String,
    val itemCount: Int,
    val totalCtns: Int,
    val totalPkts: Int,
    val totalBdls: Int,
    val totalKgs: Double,
    val lowStockCount: Int,
    val outCount: Int,
    val weightShare: Float
)

fun buildWarehouseSummaries(
    warehouses: List<String>,
    items: List<TeaItem>
): List<WarehouseSummary> {
    val allNames = mutableListOf<String>()
    for (name in warehouses) {
        val clean = name.trim().ifBlank { DEFAULT_WAREHOUSE_NAME }
        if (allNames.none { it.equals(clean, ignoreCase = true) }) allNames.add(clean)
    }
    for (item in items) {
        val clean = item.warehouseName.trim().ifBlank { DEFAULT_WAREHOUSE_NAME }
        if (allNames.none { it.equals(clean, ignoreCase = true) }) allNames.add(clean)
    }
    if (allNames.isEmpty()) allNames.add(DEFAULT_WAREHOUSE_NAME)

    val grandTotalKgs = items.sumOf { it.stockKgs.coerceAtLeast(0.0) }
    return allNames.map { whName ->
        val whItems = items.filter {
            it.warehouseName.trim().ifBlank { DEFAULT_WAREHOUSE_NAME }.equals(whName, ignoreCase = true)
        }
        val kgs = whItems.sumOf { it.stockKgs.coerceAtLeast(0.0) }
        WarehouseSummary(
            name = whName,
            itemCount = whItems.size,
            totalCtns = whItems.sumOf { it.stockCtns },
            totalPkts = whItems.sumOf { it.stockPkts },
            totalBdls = whItems.sumOf { it.stockBdls },
            totalKgs = kgs,
            lowStockCount = whItems.count { it.stockCtns <= it.minStockAlert },
            outCount = whItems.count { it.stockCtns <= 0 && it.stockPkts <= 0 && it.stockKgs <= 0.0 },
            weightShare = if (grandTotalKgs > 0.0) (kgs / grandTotalKgs).toFloat().coerceIn(0f, 1f) else 0f
        )
    }
}

@Composable
fun MultiWarehouseTrackerCard(
    summaries: List<WarehouseSummary>,
    selectedWarehouse: String?,
    stockSyncState: StockSyncState,
    onSelectWarehouse: (String?) -> Unit,
    onAddWarehouseClick: () -> Unit,
    onTransferClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCtns = summaries.sumOf { it.totalCtns }
    val totalPkts = summaries.sumOf { it.totalPkts }
    val totalKgs = summaries.sumOf { it.totalKgs }
    val totalItems = summaries.sumOf { it.itemCount }

    val animAllCtns by animateIntAsState(
        targetValue = totalCtns,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "wh_all_ctns"
    )
    val animAllPkts by animateIntAsState(
        targetValue = totalPkts,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "wh_all_pkts"
    )
    val animAllKgs by animateFloatAsState(
        targetValue = totalKgs.toFloat(),
        animationSpec = tween(450, easing = FastOutSlowInEasing),
        label = "wh_all_kgs"
    )

    val syncColor = when (stockSyncState.status) {
        StockSyncStatus.LIVE -> Color(0xFF16A34A)
        StockSyncStatus.SYNCING -> Color(0xFFD97706)
        StockSyncStatus.ERROR -> TeaRed
        StockSyncStatus.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val syncLabel = when (stockSyncState.status) {
        StockSyncStatus.LIVE -> "LIVE SYNC"
        StockSyncStatus.SYNCING -> "SYNCING"
        StockSyncStatus.ERROR -> "OFFLINE"
        StockSyncStatus.OFFLINE -> "LOCAL"
    }
    val syncIcon = when (stockSyncState.status) {
        StockSyncStatus.LIVE -> Icons.Default.CloudDone
        StockSyncStatus.SYNCING -> Icons.Default.Sync
        StockSyncStatus.ERROR -> Icons.Default.CloudOff
        StockSyncStatus.OFFLINE -> Icons.Default.CloudOff
    }

    val pulse = rememberInfiniteTransition(label = "wh_live_pulse")
    val dotScale by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "wh_dot_scale"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            .testTag("multi_warehouse_tracker_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = TeaGreenPrimary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Warehouse,
                                contentDescription = null,
                                tint = TeaGreenPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Warehouse Stock Tracker",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${summaries.size} warehouse(s) • ${stockSyncState.scopeLabel}",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = syncColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(0.75.dp, syncColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (stockSyncState.status == StockSyncStatus.LIVE || stockSyncState.status == StockSyncStatus.SYNCING) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .graphicsLayer {
                                        scaleX = dotScale
                                        scaleY = dotScale
                                    }
                                    .clip(CircleShape)
                                    .background(syncColor)
                            )
                        } else {
                            Icon(
                                syncIcon,
                                contentDescription = null,
                                tint = syncColor,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = syncLabel,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = syncColor
                        )
                    }
                }
            }

            // Combined All Warehouses + Per-Warehouse Cards
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "all_warehouses") {
                    WarehouseLocationTile(
                        title = "All Warehouses",
                        subtitle = "$totalItems items",
                        ctns = animAllCtns,
                        pkts = animAllPkts,
                        kgs = animAllKgs.toDouble(),
                        lowStockCount = summaries.sumOf { it.lowStockCount },
                        shareProgress = 1f,
                        isSelected = selectedWarehouse == null,
                        onClick = { onSelectWarehouse(null) },
                        testTag = "warehouse_tile_all"
                    )
                }
                items(summaries, key = { "wh_${it.name.lowercase()}" }) { summary ->
                    val isSelected = selectedWarehouse != null &&
                        selectedWarehouse.equals(summary.name, ignoreCase = true)
                    WarehouseLocationTile(
                        title = summary.name,
                        subtitle = "${summary.itemCount} items",
                        ctns = summary.totalCtns,
                        pkts = summary.totalPkts,
                        kgs = summary.totalKgs,
                        lowStockCount = summary.lowStockCount,
                        shareProgress = summary.weightShare,
                        isSelected = isSelected,
                        onClick = { onSelectWarehouse(if (isSelected) null else summary.name) },
                        testTag = "warehouse_tile_${summary.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                    )
                }
            }

            // Quick Actions: + Warehouse & Transfer Stock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAddWarehouseClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("add_warehouse_location_button")
                ) {
                    Icon(Icons.Default.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Warehouse", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onTransferClick,
                    enabled = totalItems > 0,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("transfer_warehouse_stock_button")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Transfer Stock", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun WarehouseLocationTile(
    title: String,
    subtitle: String,
    ctns: Int,
    pkts: Int,
    kgs: Double,
    lowStockCount: Int,
    shareProgress: Float,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = if (isSelected) {
        TeaGreenPrimary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (isSelected) {
        TeaGreenPrimary
    } else if (lowStockCount > 0) {
        TeaRed.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }

    val animatedShare by animateFloatAsState(
        targetValue = shareProgress.coerceIn(0f, 1f),
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "wh_share_bar"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 0.9.dp, borderColor),
        modifier = Modifier
            .width(176.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) TeaGreenPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = TeaGreenPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                } else if (lowStockCount > 0) {
                    Surface(
                        color = TeaRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = "$lowStockCount Low",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TeaRed,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            // CTN | PKT | KGS compact row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                WarehouseTinyMetric("CTN", "$ctns", TeaGreenPrimary, Modifier.weight(1f))
                WarehouseTinyMetric("PKT", "$pkts", Color(0xFFB45309), Modifier.weight(1f))
                WarehouseTinyMetric("KGS", formatDecimal(kgs, 0), TeaGreen, Modifier.weight(1.1f))
            }

            // Share bar + item count
            LinearProgressIndicator(
                progress = { animatedShare },
                color = if (isSelected) TeaGreenPrimary else TeaGreen,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = subtitle,
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${(shareProgress * 100).toInt()}% wt",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) TeaGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WarehouseTinyMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(7.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(
                text = value,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
