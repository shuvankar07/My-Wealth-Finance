package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.DateHelper
import com.example.core.InrFormatter
import com.example.data.model.Budget
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.WealthUiSnapshot

@Composable
fun BudgetsScreen(
    snapshot: WealthUiSnapshot,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddBudget: () -> Unit,
    onEditBudget: (Budget) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onConfirmRollover: () -> Unit
) {
    val progressList = snapshot.monthBudgetProgress
    val hidden = snapshot.hideAmounts
    val totalEffective = progressList.sumOf { it.effectiveLimitPaise }
    val totalSpent = progressList.sumOf { it.spentPaise }
    val overallRatio = if (totalEffective > 0L) (totalSpent.toDouble() / totalEffective.toDouble()).toFloat() else 0f
    var showRolloverDialog by remember { mutableStateOf(false) }

    if (showRolloverDialog) {
        val nextMonth = DateHelper.shiftMonthKey(snapshot.selectedMonth, 1)
        val recurringCount = progressList.count { it.budget.recurring }
        val carryPreview = progressList.filter { it.budget.recurring && it.budget.carryForwardEnabled }.sumOf { it.remainingPaise }
        AlertDialog(
            onDismissRequest = { showRolloverDialog = false },
            title = { Text("Rollover to ${DateHelper.monthLabel(nextMonth)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This will clone $recurringCount recurring budget(s) into ${DateHelper.monthLabel(nextMonth)} and save an immutable monthly archive snapshot for ${DateHelper.monthLabel(snapshot.selectedMonth)}.")
                    Text(
                        "Net carry-forward delta: ${InrFormatter.formatPaise(carryPreview, hidden, signed = true)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (carryPreview >= 0) WealthTheme.colors.positive else WealthTheme.colors.negative
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showRolloverDialog = false
                    onConfirmRollover()
                }) { Text("Confirm Rollover") }
            },
            dismissButton = {
                TextButton(onClick = { showRolloverDialog = false }) { Text("Cancel") }
            }
        )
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
                Text("Budgets", style = MaterialTheme.typography.headlineMedium)
                MonthSelectorBar(snapshot.selectedMonth, onPrevMonth, onNextMonth)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showRolloverDialog = true },
                    enabled = progressList.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("budget_rollover_button")
                ) {
                    Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rollover")
                }
                Button(
                    onClick = onAddBudget,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("budget_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Budget")
                }
            }
        }

        if (progressList.isNotEmpty()) {
            item {
                WealthCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Total Effective Limit", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                            Text(InrFormatter.formatPaise(totalEffective, hidden), style = MaterialTheme.typography.headlineMedium)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Spent", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                            Text(
                                InrFormatter.formatPaise(totalSpent, hidden),
                                style = MaterialTheme.typography.titleLarge,
                                color = if (totalSpent > totalEffective) WealthTheme.colors.negative else MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    BudgetProgressBar(overallRatio, totalSpent > totalEffective, overallRatio >= 0.80f && totalSpent <= totalEffective)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Remaining: ${InrFormatter.formatPaise(totalEffective - totalSpent, hidden, signed = true)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WealthTheme.colors.textSecondary
                    )
                }
            }
        }

        if (progressList.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No budgets for ${DateHelper.monthLabel(snapshot.selectedMonth)}",
                    subtitle = "Create recurring monthly category budgets with automatic carry-forward for unspent or overspent balances.",
                    primaryActionLabel = "Create First Budget",
                    onPrimaryAction = onAddBudget
                )
            }
        } else {
            items(progressList, key = { it.budget.id }) { bp ->
                val b = bp.budget
                WealthCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.categoryName, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (b.recurring) {
                                    StatusPill("Recurring", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                if (b.carryForwardEnabled) {
                                    val carryText = "Carry ${InrFormatter.formatPaise(b.carryForwardPaise, hidden, signed = true)}"
                                    StatusPill(
                                        carryText,
                                        if (b.carryForwardPaise >= 0) WealthTheme.colors.positiveContainer else WealthTheme.colors.negativeContainer,
                                        if (b.carryForwardPaise >= 0) WealthTheme.colors.positive else WealthTheme.colors.negative
                                    )
                                }
                            }
                        }
                        Row {
                            IconButton(onClick = { onEditBudget(b) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit budget", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteBudget(b.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete budget", tint = WealthTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    BudgetProgressBar(bp.ratio, bp.isExceeded, bp.isWarning)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Spent ${InrFormatter.formatPaise(bp.spentPaise, hidden)} of ${InrFormatter.formatPaise(bp.effectiveLimitPaise, hidden)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = WealthTheme.colors.textSecondary
                        )
                        Text(
                            text = if (bp.remainingPaise >= 0) "${InrFormatter.formatPaise(bp.remainingPaise, hidden)} left" else "${InrFormatter.formatPaise(-bp.remainingPaise, hidden)} over",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (bp.remainingPaise >= 0) WealthTheme.colors.positive else WealthTheme.colors.negative
                        )
                    }
                }
            }
        }

        if (snapshot.archives.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader("Immutable Monthly Archives")
            }
            items(snapshot.archives, key = { it.id }) { arch ->
                WealthCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, tint = WealthTheme.colors.gold)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(DateHelper.monthLabel(arch.monthKey), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Savings ${InrFormatter.formatPaise(arch.netSavingsPaise, hidden, signed = true)} • ${InrFormatter.formatPercent(arch.savingsRatePct, signed = false)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WealthTheme.colors.textSecondary
                                )
                            }
                        }
                        StatusPill("Snapshot", WealthTheme.colors.goldContainer, WealthTheme.colors.onGoldContainer)
                    }
                }
            }
        }
    }
}
