package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateHelper
import com.example.core.InrFormatter
import com.example.data.model.AssetClass
import com.example.data.model.Holding
import com.example.domain.XirrResult
import com.example.domain.XirrScope
import com.example.domain.XirrStatus
import com.example.ui.components.AssetAllocationCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.components.assetClassColor
import com.example.ui.theme.HighlightGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedGold
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.WealthUiSnapshot

@Composable
fun PortfolioScreen(
    snapshot: WealthUiSnapshot,
    computeXirr: (XirrScope, AssetClass?, String?) -> XirrResult,
    onAddHolding: () -> Unit,
    onEditHolding: (Holding) -> Unit,
    onDeleteHolding: (Holding) -> Unit,
    onAddCashflow: (Holding) -> Unit,
    onDeleteCashflow: (String) -> Unit
) {
    var scope by remember { mutableStateOf(XirrScope.ALL) }
    var selectedAssetClass by remember { mutableStateOf(AssetClass.MUTUAL_FUND) }
    var selectedHoldingId by remember(snapshot.holdings) { mutableStateOf(snapshot.holdings.firstOrNull()?.id) }
    var expandedHoldingId by remember { mutableStateOf<String?>(null) }

    val xirrResult = remember(snapshot.holdings, snapshot.cashflows, scope, selectedAssetClass, selectedHoldingId) {
        computeXirr(
            scope,
            if (scope == XirrScope.ASSET_CLASS) selectedAssetClass else null,
            if (scope == XirrScope.HOLDING) selectedHoldingId else null
        )
    }

    val filteredHoldings = remember(snapshot.holdings, scope, selectedAssetClass) {
        if (scope == XirrScope.ASSET_CLASS) {
            snapshot.holdings.filter { it.parsedAssetClass == selectedAssetClass }
        } else {
            snapshot.holdings
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Portfolio & XIRR", style = MaterialTheme.typography.headlineMedium)
                Button(
                    onClick = onAddHolding,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("portfolio_add_holding")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Asset")
                }
            }
        }

        // Scope Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(XirrScope.entries) { s ->
                    FilterChip(
                        selected = scope == s,
                        onClick = { scope = s },
                        label = { Text(s.label) }
                    )
                }
            }
        }

        if (scope == XirrScope.ASSET_CLASS) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AssetClass.entries) { ac ->
                        FilterChip(
                            selected = selectedAssetClass == ac,
                            onClick = { selectedAssetClass = ac },
                            label = { Text(ac.shortLabel) }
                        )
                    }
                }
            }
        }

        if (scope == XirrScope.HOLDING && snapshot.holdings.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(snapshot.holdings, key = { it.id }) { h ->
                        FilterChip(
                            selected = selectedHoldingId == h.id,
                            onClick = { selectedHoldingId = h.id },
                            label = { Text(h.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }

        // XIRR Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(WealthTheme.colors.heroStart, WealthTheme.colors.heroEnd)))
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timeline, contentDescription = null, tint = MutedGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ACT/365 XIRR", style = MaterialTheme.typography.labelMedium, color = MutedGold)
                        }
                        StatusPill(
                            text = when (xirrResult.status) {
                                XirrStatus.COMPUTED -> xirrResult.methodUsed
                                XirrStatus.INSUFFICIENT_CASHFLOWS -> "INSUFFICIENT_CASHFLOWS"
                                XirrStatus.NO_SOLUTION -> "NO_SOLUTION"
                            },
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = InrFormatter.formatPercent(xirrResult.xirrPct, signed = true),
                        style = MaterialTheme.typography.displayLarge,
                        color = when {
                            xirrResult.xirrPct == null -> Color.White.copy(alpha = 0.7f)
                            xirrResult.xirrPct >= 0 -> HighlightGold
                            else -> Color(0xFFFDA4AF)
                        },
                        modifier = Modifier.testTag("xirr_value_text")
                    )
                    if (xirrResult.status == XirrStatus.INSUFFICIENT_CASHFLOWS) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Log at least one buy/SIP cashflow dated ≥ 1 day before today to solve XIRR.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        XirrStat("Invested", InrFormatter.formatCompactPaise(xirrResult.totalInvestedPaise, snapshot.hideAmounts), Color.White)
                        XirrStat("Current", InrFormatter.formatCompactPaise(xirrResult.currentValuePaise, snapshot.hideAmounts), Color(0xFF5EEAD4))
                        XirrStat("Abs Return", InrFormatter.formatPercent(xirrResult.absoluteReturnPct, signed = true), if (xirrResult.absoluteReturnPct >= 0) Color(0xFF6EE7B7) else Color(0xFFFDA4AF))
                    }
                }
            }
        }

        if (snapshot.holdings.isNotEmpty() && scope == XirrScope.ALL) {
            item {
                AssetAllocationCard(holdings = snapshot.holdings, hideAmounts = snapshot.hideAmounts)
            }
        }

        item {
            SectionHeader("Holdings (${filteredHoldings.size})")
        }

        if (filteredHoldings.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No holdings yet",
                    subtitle = "Track Stocks, Mutual Funds, FDs, PPF, and Gold with dated cashflows for true annualized XIRR.",
                    primaryActionLabel = "Add First Asset",
                    onPrimaryAction = onAddHolding
                )
            }
        } else {
            items(filteredHoldings, key = { it.id }) { holding ->
                val expanded = expandedHoldingId == holding.id
                val holdingFlows = snapshot.cashflows.filter { it.holdingId == holding.id }
                val holdingXirr = remember(holding, holdingFlows) {
                    computeXirr(XirrScope.HOLDING, null, holding.id)
                }
                val accent = assetClassColor(holding.parsedAssetClass)

                WealthCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedHoldingId = if (expanded) null else holding.id },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(accent, CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(holding.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(holding.parsedAssetClass.shortLabel, style = MaterialTheme.typography.labelSmall, color = accent)
                                if (holding.symbolOrIsin.isNotBlank()) {
                                    Text("• ${holding.symbolOrIsin}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = WealthTheme.colors.textSecondary)
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                InrFormatter.formatPaise(holding.currentValuePaise, snapshot.hideAmounts),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                "XIRR ${InrFormatter.formatPercent(holdingXirr.xirrPct)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if ((holdingXirr.xirrPct ?: 0.0) >= 0) WealthTheme.colors.positive else WealthTheme.colors.negative
                            )
                        }
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle cashflows",
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Qty: ${holding.quantity}", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                                if (holding.interestRateBps > 0) {
                                    Text("Rate: ${holding.interestRatePct}%", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                                }
                                holding.maturityDate?.let {
                                    Text("Mat: $it", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onAddCashflow(holding) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cashflow")
                                }
                                IconButton(onClick = { onEditHolding(holding) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit holding")
                                }
                                IconButton(onClick = { onDeleteHolding(holding) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete holding", tint = WealthTheme.colors.negative)
                                }
                            }
                            if (holdingFlows.isEmpty()) {
                                Text("No cashflows logged yet.", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                            } else {
                                holdingFlows.forEach { cf ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${cf.parsedFlowType.label} • ${DateHelper.shortDateLabel(cf.flowDate)} (${cf.flowDate})", style = MaterialTheme.typography.labelMedium)
                                                if (cf.note.isNotBlank()) {
                                                    Text(cf.note, style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                                                }
                                            }
                                            Text(
                                                InrFormatter.formatPaise(cf.amountPaise, snapshot.hideAmounts, signed = true),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (cf.amountPaise >= 0) WealthTheme.colors.positive else WealthTheme.colors.negative
                                            )
                                            IconButton(onClick = { onDeleteCashflow(cf.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete cashflow", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun XirrStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = color)
    }
}
