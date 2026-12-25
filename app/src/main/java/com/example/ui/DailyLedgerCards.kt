package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DailyLedgerDaySummary
import com.example.data.DailyLedgerEntry
import com.example.data.DailyLedgerEntryKind
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.formatNumberClean
import com.example.util.formatRs

@Composable
internal fun DailyLedgerCashFlowCard(
    day: DailyLedgerDaySummary,
    isAllTimeMode: Boolean = false
) {
    val animPct by animateFloatAsState(
        targetValue = (day.collectionPercent.coerceIn(0, 100)) / 100f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "daily_ledger_collection_pct"
    )
    val isPositive = day.netCashFlow >= 0.0

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        shadowElevation = 6.dp,
        border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_ledger_cashflow_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(TeaGreenDark, TeaGreenPrimary, Color(0xFF1F634D))
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = TeaGold.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.65f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = TeaGold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isAllTimeMode) "OVERALL CASH FLOW" else "NET DAILY CASH FLOW",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = TeaGold
                        )
                        Text(
                            text = formatRs(day.netCashFlow),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isPositive) Color.White else Color(0xFFFCA5A5)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "${day.totalEntries} entries",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${day.billCount} bills • ${day.recoveryCount} rec",
                            fontSize = 9.5.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // Cash In / Cash Out / Credit Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CashFlowMiniMetric(
                    label = "CASH IN",
                    value = formatRs(day.totalCashIn),
                    subLabel = if (day.recoveryCashIn > 0.0) "Rec: ${formatRs(day.recoveryCashIn)}" else "Sales Paid",
                    color = Color(0xFF6EE7B7),
                    icon = Icons.Default.ArrowDownward,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(40.dp)
                        .background(Color.White.copy(alpha = 0.18f))
                )
                CashFlowMiniMetric(
                    label = "CASH OUT",
                    value = formatRs(day.totalCashOut),
                    subLabel = if (day.expenseCashOut > 0.0) "Exp: ${formatRs(day.expenseCashOut)}" else "Expenses/Pur.",
                    color = Color(0xFFFCA5A5),
                    icon = Icons.Default.ArrowUpward,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(40.dp)
                        .background(Color.White.copy(alpha = 0.18f))
                )
                CashFlowMiniMetric(
                    label = "CREDIT DUE",
                    value = formatRs(day.totalCreditDue),
                    subLabel = "Gross: ${formatRs(day.grossSales)}",
                    color = Color(0xFFFCD34D),
                    icon = Icons.Default.Schedule,
                    modifier = Modifier.weight(1f)
                )
            }

            // Collection % Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Collection vs Gross Sales",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${day.collectionPercent}% collected",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TeaGold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animPct)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                Brush.horizontalGradient(listOf(TeaGold, Color(0xFF6EE7B7)))
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun CashFlowMiniMetric(
    label: String,
    value: String,
    subLabel: String,
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1
            )
        }
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subLabel,
            fontSize = 8.8.sp,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DailyLedgerQuantityStatsRow(
    totalCtns: Int,
    totalPkts: Int,
    totalKgs: Double,
    totalBdls: Int = 0,
    returnCtns: Int = 0,
    returnPkts: Int = 0,
    returnKgs: Double = 0.0
) {
    val animCtns by animateIntAsState(
        targetValue = totalCtns,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "dl_ctns"
    )
    val animPkts by animateIntAsState(
        targetValue = totalPkts,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "dl_pkts"
    )
    val animKgs by animateFloatAsState(
        targetValue = totalKgs.toFloat(),
        animationSpec = tween(480, easing = FastOutSlowInEasing),
        label = "dl_kgs"
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TEA DISTRIBUTION SUMMARY",
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.7.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (totalBdls > 0) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF4338CA).copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "+$totalBdls BDL",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF4338CA),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuantityStatTile(
                label = "CARTONS",
                value = "$animCtns",
                unit = "CTN",
                subText = if (returnCtns > 0) "-$returnCtns ret" else "Dispatched",
                accentColor = TeaGreenPrimary,
                icon = Icons.Default.Inventory2,
                modifier = Modifier.weight(1f).testTag("daily_ledger_stat_ctn")
            )
            QuantityStatTile(
                label = "PACKETS",
                value = "$animPkts",
                unit = "PKT",
                subText = if (returnPkts > 0) "-$returnPkts ret" else "Dispatched",
                accentColor = Color(0xFFD97706),
                icon = Icons.Default.Category,
                modifier = Modifier.weight(1f).testTag("daily_ledger_stat_pkt")
            )
            QuantityStatTile(
                label = "WEIGHT",
                value = formatNumberClean(animKgs.toDouble()),
                unit = "KGS",
                subText = if (returnKgs > 0.0) "-${formatNumberClean(returnKgs)} ret" else "Total kg",
                accentColor = Color(0xFF0F766E),
                icon = Icons.Default.Scale,
                modifier = Modifier.weight(1f).testTag("daily_ledger_stat_kgs")
            )
        }
    }
}

@Composable
private fun QuantityStatTile(
    label: String,
    value: String,
    unit: String,
    subText: String,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = value,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = unit,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            Text(
                text = subText,
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DailyLedgerEntryCard(
    entry: DailyLedgerEntry,
    onClick: () -> Unit
) {
    val tx = entry.transaction
    val (badgeLabel, badgeColor, icon) = when (entry.kind) {
        DailyLedgerEntryKind.SALE -> Triple("SALE", TeaGreenPrimary, Icons.Default.ReceiptLong)
        DailyLedgerEntryKind.RECOVERY -> Triple("RECOVERY", TeaGreen, Icons.Default.Payments)
        DailyLedgerEntryKind.SALE_RETURN -> Triple("RETURN", Color(0xFFB45309), Icons.Default.AssignmentReturn)
        DailyLedgerEntryKind.PURCHASE -> Triple("PURCHASE", Color(0xFF1D4ED8), Icons.Default.ShoppingCart)
        DailyLedgerEntryKind.PAYMENT_OUT -> Triple("PAY OUT", Color(0xFF9333EA), Icons.Default.MoneyOff)
        DailyLedgerEntryKind.EXPENSE -> Triple("EXPENSE", TeaRed, Icons.Default.Receipt)
    }

    val amountLabel: String
    val amountValue: String
    val amountColor: Color
    when {
        entry.cashIn > 0.0 && entry.creditAmount > 0.0 -> {
            amountLabel = "IN + DUE"
            amountValue = "+${formatRs(entry.cashIn)}"
            amountColor = TeaGreen
        }
        entry.cashIn > 0.0 -> {
            amountLabel = "CASH IN"
            amountValue = "+${formatRs(entry.cashIn)}"
            amountColor = TeaGreen
        }
        entry.cashOut > 0.0 -> {
            amountLabel = "CASH OUT"
            amountValue = "-${formatRs(entry.cashOut)}"
            amountColor = TeaRed
        }
        entry.creditAmount > 0.0 -> {
            amountLabel = "CREDIT"
            amountValue = formatRs(entry.creditAmount)
            amountColor = Color(0xFFD97706)
        }
        else -> {
            amountLabel = "AMOUNT"
            amountValue = formatRs(entry.billAmount)
            amountColor = MaterialTheme.colorScheme.onSurface
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(19.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tx.partyName.ifBlank { badgeLabel },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = badgeColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = badgeLabel,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            if (tx.invoiceNo.isNotBlank()) append("#${tx.invoiceNo} • ")
                            append(entry.timeLabel)
                            if (tx.notes.isNotBlank()) append(" • ${tx.notes}")
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = amountLabel,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = amountValue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = amountColor
                    )
                    if (entry.creditAmount > 0.0 && entry.cashIn > 0.0) {
                        Text(
                            text = "Due: ${formatRs(entry.creditAmount)}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD97706)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (entry.ctns > 0 || entry.pkts > 0 || entry.bdls > 0 || entry.kgs > 0.0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (entry.ctns > 0) QtyPill("${entry.ctns} CTN", TeaGreenPrimary)
                        if (entry.pkts > 0) QtyPill("${entry.pkts} PKT", Color(0xFFD97706))
                        if (entry.bdls > 0) QtyPill("${entry.bdls} BDL", Color(0xFF4338CA))
                        if (entry.kgs > 0.0) QtyPill("${formatNumberClean(entry.kgs)} KG", Color(0xFF0F766E))
                    }
                } else {
                    Text(
                        text = "Bill Total: ${formatRs(entry.billAmount)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Bal: ${formatRs(entry.runningBalance)}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (entry.runningBalance >= 0.0) MaterialTheme.colorScheme.onSurface else TeaRed
                )
            }
        }
    }
}

@Composable
private fun QtyPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = color.copy(alpha = 0.12f)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun DailyLedgerDaySummaryCard(
    day: DailyLedgerDaySummary,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val netColor = if (day.netCashFlow >= 0.0) TeaGreen else TeaRed
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(
            width = if (isSelected) 1.6.dp else 1.dp,
            color = if (isSelected) TeaGold else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        shadowElevation = if (isSelected) 4.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = day.shortDateLabel,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${day.billCount} bills • ${day.recoveryCount} rec • ${day.expenseCount} exp",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("NET CASH", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = formatRs(day.netCashFlow),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = netColor
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = "Open day",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QtyPill("${day.totalCtns} CTN", TeaGreenPrimary)
                    QtyPill("${day.totalPkts} PKT", Color(0xFFD97706))
                    QtyPill("${formatNumberClean(day.totalKgs)} KG", Color(0xFF0F766E))
                }
                Text(
                    text = "In ${formatRs(day.totalCashIn)} • Out ${formatRs(day.totalCashOut)}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
