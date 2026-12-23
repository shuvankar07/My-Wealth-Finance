package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DateHelper
import com.example.core.InrFormatter
import com.example.data.model.TxnType
import com.example.ui.components.AssetAllocationCard
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.theme.HighlightGold
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MutedGold
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.Phase5UiSnapshot
import com.example.ui.viewmodel.WealthUiSnapshot

@Composable
fun DashboardScreen(
    snapshot: WealthUiSnapshot,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToggleHideAmounts: () -> Unit,
    onQuickAddTxn: () -> Unit,
    onQuickTransfer: () -> Unit,
    onQuickImport: () -> Unit,
    onOpenPortfolio: () -> Unit,
    onOpenLedger: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenReceivePay: () -> Unit,
    onMarkReminderPaid: (String) -> Unit,
    onLoadSampleWorkspace: () -> Unit,
    onOpenAccounts: () -> Unit,
    phase5State: Phase5UiSnapshot = Phase5UiSnapshot(),
    onOpenPhase5: () -> Unit = {}
) {
    val summary = snapshot.dashboardSummary
    val rpSummary = snapshot.receivePaySummary
    val p5Summary = phase5State.summary
    val hidden = snapshot.hideAmounts
    val firstName = snapshot.profile?.displayName?.substringBefore(" ").orEmpty().ifBlank { "there" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Good day, $firstName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Your private wealth overview",
                        style = MaterialTheme.typography.bodySmall,
                        color = WealthTheme.colors.textSecondary
                    )
                }
                IconButton(
                    onClick = onToggleHideAmounts,
                    modifier = Modifier.testTag("toggle_hide_amounts_button")
                ) {
                    Icon(
                        imageVector = if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (hidden) "Show amounts" else "Hide amounts",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Net Worth Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(WealthTheme.colors.heroStart, WealthTheme.colors.heroEnd)
                            )
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_wealth_hero_1798040347539),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.34f,
                        modifier = Modifier.matchParentSize()
                    )
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NET WORTH",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MutedGold
                            )
                            StatusPill(
                                text = "INR ₹",
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = InrFormatter.formatPaise(summary.netWorthPaise, hidden = hidden),
                            style = MaterialTheme.typography.displayLarge,
                            color = HighlightGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("net_worth_value")
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HeroMetric("Cash", InrFormatter.formatCompactPaise(summary.liquidCashPaise, hidden), Color.White)
                            HeroMetric("Investments", InrFormatter.formatCompactPaise(summary.investmentsValuePaise, hidden), Color(0xFF5EEAD4))
                            HeroMetric("Liabilities", InrFormatter.formatCompactPaise(summary.liabilitiesPaise, hidden), Color(0xFFFDA4AF))
                        }
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionTile(Icons.Rounded.Add, "Record", onQuickAddTxn, Modifier.weight(1f).testTag("quick_add_txn"))
                QuickActionTile(Icons.Rounded.SwapHoriz, "Transfer", onQuickTransfer, Modifier.weight(1f).testTag("quick_transfer"))
                QuickActionTile(Icons.Rounded.PeopleOutline, "Owed", onOpenReceivePay, Modifier.weight(1f).testTag("quick_receive_pay"))
                QuickActionTile(Icons.Rounded.UploadFile, "Import", onQuickImport, Modifier.weight(1f).testTag("quick_import"))
                QuickActionTile(Icons.AutoMirrored.Rounded.TrendingUp, "XIRR", onOpenPortfolio, Modifier.weight(1f).testTag("quick_xirr"))
            }
        }

        // Phase 4: Money to Receive & Pay Summary Card
        item {
            WealthCard(
                modifier = Modifier
                    .clickable(onClick = onOpenReceivePay)
                    .testTag("dashboard_receive_pay_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.PeopleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Money to Receive & Pay", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        text = if (rpSummary.overdueCount > 0) "${rpSummary.overdueCount} Overdue" else "Open",
                        containerColor = if (rpSummary.overdueCount > 0) WealthTheme.colors.negativeContainer else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (rpSummary.overdueCount > 0) WealthTheme.colors.negative else MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("To Receive", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                        Text(
                            InrFormatter.formatPaise(rpSummary.totalReceivablePaise, hidden),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = WealthTheme.colors.positive
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("To Pay", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                        Text(
                            InrFormatter.formatPaise(rpSummary.totalPayablePaise, hidden),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = WealthTheme.colors.negative
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Net", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                        Text(
                            InrFormatter.formatPaise(rpSummary.netOutstandingPaise, hidden, signed = true),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Phase 5: EMIs, Income & Subscriptions Summary Card
        item {
            WealthCard(
                modifier = Modifier
                    .clickable(onClick = onOpenPhase5)
                    .testTag("dashboard_phase5_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AccountBalance,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("EMIs, Income & Subscriptions", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        text = when {
                            p5Summary.overdueCount > 0 -> "${p5Summary.overdueCount} Overdue"
                            p5Summary.dueSoonCount > 0 -> "${p5Summary.dueSoonCount} Due Soon"
                            else -> "Manage"
                        },
                        containerColor = when {
                            p5Summary.overdueCount > 0 -> WealthTheme.colors.negativeContainer
                            p5Summary.dueSoonCount > 0 -> WealthTheme.colors.warningContainer
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = when {
                            p5Summary.overdueCount > 0 -> WealthTheme.colors.negative
                            p5Summary.dueSoonCount > 0 -> WealthTheme.colors.warning
                            else -> MaterialTheme.colorScheme.secondary
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("EMIs / mo", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                        Text(
                            InrFormatter.formatCompactPaise(p5Summary.totalMonthlyEmiPaise, hidden),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = WealthTheme.colors.negative
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Income / mo", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                        Text(
                            InrFormatter.formatCompactPaise(p5Summary.totalMonthlyIncomeRunRatePaise, hidden),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = WealthTheme.colors.positive
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Subs / mo", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                        Text(
                            InrFormatter.formatCompactPaise(p5Summary.totalMonthlySubRunRatePaise, hidden),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Empty workspace onboarding prompt
        if (snapshot.accounts.isEmpty() && snapshot.holdings.isEmpty()) {
            item {
                EmptyStateView(
                    title = "Start Your Wealth Vault",
                    subtitle = "Add your real bank accounts and assets, or load a sample Indian portfolio to explore cashflow, budgets, and live XIRR right away.",
                    primaryActionLabel = "Add First Account",
                    onPrimaryAction = onOpenAccounts,
                    secondaryActionLabel = "Load Sample Workspace",
                    onSecondaryAction = onLoadSampleWorkspace
                )
            }
        } else {
            // Month selector + Cashflow Summary
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Monthly Cashflow", style = MaterialTheme.typography.titleLarge)
                    MonthSelectorBar(snapshot.selectedMonth, onPrevMonth, onNextMonth)
                }
            }

            item {
                WealthCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Income", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = InrFormatter.formatPaise(summary.monthlyIncomePaise, hidden = hidden),
                                style = MaterialTheme.typography.titleLarge,
                                color = WealthTheme.colors.positive
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Expenses", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = InrFormatter.formatPaise(summary.monthlyExpensePaise, hidden = hidden),
                                style = MaterialTheme.typography.titleLarge,
                                color = WealthTheme.colors.negative
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Net Savings", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                                Text(
                                    text = InrFormatter.formatPaise(summary.netSavingsPaise, hidden = hidden, signed = true),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (summary.netSavingsPaise >= 0) WealthTheme.colors.positive else WealthTheme.colors.negative
                                )
                            }
                            StatusPill(
                                text = "Rate ${InrFormatter.formatPercent(summary.savingsRatePct, signed = false)}",
                                containerColor = if (summary.savingsRatePct >= 20) WealthTheme.colors.positiveContainer else WealthTheme.colors.goldContainer,
                                contentColor = if (summary.savingsRatePct >= 20) WealthTheme.colors.positive else WealthTheme.colors.onGoldContainer
                            )
                        }
                    }
                }
            }

            // Urgent Reminders (due/overdue within 7 days + Phase 4 & 5 alerts)
            if (summary.urgentReminders.isNotEmpty() || rpSummary.alerts.isNotEmpty() || p5Summary.alerts.isNotEmpty()) {
                item {
                    SectionHeader(title = "Urgent Reminders (7 days)")
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(p5Summary.alerts, key = { it.key }) { alert ->
                            val urgentColor = if (alert.daysFromDue <= 0L) WealthTheme.colors.negative else WealthTheme.colors.warning
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .width(236.dp)
                                    .clickable(onClick = onOpenPhase5)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = urgentColor, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(alert.kind.label, style = MaterialTheme.typography.labelSmall, color = urgentColor)
                                        }
                                        StatusPill(alert.triggerLabel, urgentColor.copy(alpha = 0.14f), urgentColor)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(alert.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(alert.subtitle, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        InrFormatter.formatPaise(alert.amountPaise, hidden = hidden),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = WealthTheme.colors.negative
                                    )
                                }
                            }
                        }
                        items(rpSummary.alerts, key = { "rp_${it.entry.id}_${it.type.name}" }) { alert ->
                            val urgentColor = if (alert.daysFromDue <= 0L) WealthTheme.colors.negative else WealthTheme.colors.warning
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .width(236.dp)
                                    .clickable(onClick = onOpenReceivePay)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.PeopleOutline, contentDescription = null, tint = urgentColor, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(alert.entry.directionEnum.shortLabel, style = MaterialTheme.typography.labelSmall, color = urgentColor)
                                        }
                                        StatusPill(alert.triggerLabel, urgentColor.copy(alpha = 0.14f), urgentColor)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(alert.entry.personName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        alert.entry.purpose.ifBlank { alert.entry.directionEnum.label },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WealthTheme.colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        InrFormatter.formatPaise(alert.entry.remainingPaise, hidden = hidden),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (alert.entry.isReceivable) WealthTheme.colors.positive else WealthTheme.colors.negative
                                    )
                                }
                            }
                        }
                        items(summary.urgentReminders, key = { it.id }) { rem ->
                            val diff = DateHelper.daysBetweenIso(DateHelper.todayIso(), rem.dueDate) ?: 0L
                            val dueLabel = when {
                                diff < 0 -> "${-diff}d overdue"
                                diff == 0L -> "Due today"
                                else -> "In ${diff}d"
                            }
                            val urgentColor = if (diff <= 0) WealthTheme.colors.negative else WealthTheme.colors.warning
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier.width(236.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = urgentColor, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(rem.reminderKind.label, style = MaterialTheme.typography.labelSmall, color = urgentColor)
                                        }
                                        StatusPill(dueLabel, urgentColor.copy(alpha = 0.14f), urgentColor)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(rem.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            InrFormatter.formatPaise(rem.amountPaise, hidden = hidden),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        IconButton(onClick = { onMarkReminderPaid(rem.id) }) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Mark paid", tint = WealthTheme.colors.positive)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Budget Alerts (80% warning / 100% exceeded)
            if (summary.budgetAlerts.isNotEmpty()) {
                item {
                    SectionHeader("Budget Alerts", "Budgets", onOpenBudgets)
                }
                items(summary.budgetAlerts, key = { it.budget.id }) { alert ->
                    WealthCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (alert.isExceeded) WealthTheme.colors.negative else WealthTheme.colors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(alert.budget.categoryName, style = MaterialTheme.typography.titleSmall)
                            }
                            StatusPill(
                                text = if (alert.isExceeded) "EXCEEDED ${String.format("%.0f", alert.pct)}%" else "${String.format("%.0f", alert.pct)}% USED",
                                containerColor = if (alert.isExceeded) WealthTheme.colors.negativeContainer else WealthTheme.colors.warningContainer,
                                contentColor = if (alert.isExceeded) WealthTheme.colors.negative else WealthTheme.colors.warning
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        BudgetProgressBar(alert.ratio, alert.isExceeded, alert.isWarning)
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Spent ${InrFormatter.formatPaise(alert.spentPaise, hidden)}", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                            Text("Limit ${InrFormatter.formatPaise(alert.effectiveLimitPaise, hidden)}", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                        }
                    }
                }
            }

            // Asset Allocation Donut
            if (snapshot.holdings.isNotEmpty()) {
                item {
                    AssetAllocationCard(holdings = snapshot.holdings, hideAmounts = hidden)
                }
            }

            // Latest 5 Transactions
            item {
                SectionHeader("Latest Transactions", "View all", onOpenLedger)
            }
            if (summary.latestTransactions.isEmpty()) {
                item {
                    WealthCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = WealthTheme.colors.textSecondary)
                            Spacer(Modifier.width(10.dp))
                            Text("No transactions recorded yet.", style = MaterialTheme.typography.bodyMedium, color = WealthTheme.colors.textSecondary)
                        }
                    }
                }
            } else {
                items(summary.latestTransactions, key = { it.id }) { tx ->
                    val isIncome = tx.txnType == TxnType.INCOME
                    val isTransfer = tx.txnType == TxnType.TRANSFER
                    val tint = when {
                        isTransfer -> MaterialTheme.colorScheme.secondary
                        isIncome -> WealthTheme.colors.positive
                        else -> WealthTheme.colors.negative
                    }
                    WealthCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(tint.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        isTransfer -> Icons.Rounded.SwapHoriz
                                        isIncome -> Icons.AutoMirrored.Rounded.TrendingUp
                                        else -> Icons.AutoMirrored.Rounded.TrendingDown
                                    },
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tx.merchant.ifBlank { tx.categoryName }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${tx.categoryName} • ${tx.accountName} • ${DateHelper.shortDateLabel(tx.txnDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WealthTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isTransfer -> InrFormatter.formatPaise(tx.amountPaise, hidden)
                                    isIncome -> InrFormatter.formatPaise(tx.amountPaise, hidden, signed = true)
                                    else -> InrFormatter.formatPaise(-tx.amountPaise, hidden)
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = tint
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, valueColor: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = valueColor)
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, WealthTheme.colors.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
        }
    }
}
