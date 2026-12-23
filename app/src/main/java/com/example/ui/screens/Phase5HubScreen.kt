package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateHelper
import com.example.core.InrFormatter
import com.example.core.PaymentReminderNotifier
import com.example.data.model.CommitmentAlertType
import com.example.data.model.CommitmentPayment
import com.example.data.model.CommitmentPaymentKind
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.SubscriptionItem
import com.example.data.model.SubscriptionStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.theme.HighlightGold
import com.example.ui.theme.MutedGold
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.Phase5UiSnapshot

@Composable
fun Phase5HubScreen(
    state: Phase5UiSnapshot,
    hideAmounts: Boolean,
    onBack: () -> Unit,
    onAddLoan: () -> Unit,
    onEditLoan: (LoanItem) -> Unit,
    onPayLoan: (LoanItem) -> Unit,
    onDeleteLoan: (LoanItem) -> Unit,
    onAddIncome: () -> Unit,
    onEditIncome: (IncomeSource) -> Unit,
    onReceiveIncome: (IncomeSource) -> Unit,
    onDeleteIncome: (IncomeSource) -> Unit,
    onAddSubscription: () -> Unit,
    onEditSubscription: (SubscriptionItem) -> Unit,
    onPaySubscription: (SubscriptionItem) -> Unit,
    onDeleteSubscription: (SubscriptionItem) -> Unit,
    onDeletePayment: (CommitmentPayment) -> Unit,
    onLoadSample: () -> Unit
) {
    val context = LocalContext.current
    val today = DateHelper.todayIso()
    val summary = state.summary
    var selectedTab by remember { mutableIntStateOf(0) }
    var expandedIds by remember { mutableStateOf(setOf<String>()) }

    val sendAlertsNow = {
        val sent = PaymentReminderNotifier.notifyCommitmentAlerts(context, summary.alerts, hideAmounts)
        val msg = when {
            summary.alerts.isEmpty() -> "No active 3-day EMI, renewal, or expiry reminders."
            sent > 0 -> "Sent $sent EMI / subscription reminder notification(s)."
            else -> "Notifications unavailable — check app settings."
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) sendAlertsNow()
        else Toast.makeText(context, "Notification permission denied.", Toast.LENGTH_SHORT).show()
    }

    val paymentsByItem = remember(state.payments) { state.payments.groupBy { it.itemId } }

    Scaffold(
        floatingActionButton = {
            if (selectedTab in 0..2) {
                FloatingActionButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> onAddLoan()
                            1 -> onAddIncome()
                            2 -> onAddSubscription()
                        }
                    },
                    modifier = Modifier.testTag("p5_add_fab")
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = when (selectedTab) {
                            0 -> "Add loan"
                            1 -> "Add income source"
                            else -> "Add subscription or recharge"
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("p5_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Loans, Income & Subscriptions",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "EMIs, recurring income & recharge renewals",
                        style = MaterialTheme.typography.bodySmall,
                        color = WealthTheme.colors.textSecondary
                    )
                }
                IconButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !PaymentReminderNotifier.hasNotificationPermission(context)
                        ) {
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            sendAlertsNow()
                        }
                    },
                    modifier = Modifier.testTag("p5_notify_button")
                ) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = "Send 3-day EMI & renewal reminders",
                        tint = if (summary.alerts.isNotEmpty()) WealthTheme.colors.warning else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Summary Card
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        shadowElevation = 4.dp,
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
                                .padding(18.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "MONTHLY COMMITMENTS",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MutedGold
                                    )
                                    StatusPill(
                                        text = if (summary.overdueCount > 0) "${summary.overdueCount} Overdue"
                                        else "${summary.dueSoonCount} Due Soon",
                                        containerColor = if (summary.overdueCount > 0) Color(0xFFE76F51).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
                                        contentColor = if (summary.overdueCount > 0) Color(0xFFFED7AA) else Color.White
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = InrFormatter.formatPaise(summary.totalMonthlyEmiPaise + summary.totalMonthlySubRunRatePaise, hideAmounts),
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                    color = HighlightGold
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    P5HeroStat("EMIs / mo", InrFormatter.formatCompactPaise(summary.totalMonthlyEmiPaise, hideAmounts), Color(0xFFFDA4AF))
                                    P5HeroStat("Income / mo", InrFormatter.formatCompactPaise(summary.totalMonthlyIncomeRunRatePaise, hideAmounts), Color(0xFF5EEAD4))
                                    P5HeroStat("Subs / mo", InrFormatter.formatCompactPaise(summary.totalMonthlySubRunRatePaise, hideAmounts), Color.White)
                                }
                            }
                        }
                    }
                }

                // 3-day Alert Strip
                if (summary.alerts.isNotEmpty()) {
                    item {
                        val top = summary.alerts.first()
                        val isOverdue = top.type == CommitmentAlertType.OVERDUE
                        WealthCard(
                            containerColor = if (isOverdue) WealthTheme.colors.negativeContainer else WealthTheme.colors.warningContainer
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (isOverdue) WealthTheme.colors.negative else WealthTheme.colors.warning
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text("${summary.alerts.size} upcoming EMI / renewal alert(s)", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${top.triggerLabel}: ${top.title} (${InrFormatter.formatPaise(top.amountPaise, hideAmounts)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WealthTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        if (top.kind == CommitmentPaymentKind.LOAN_EMI) {
                                            state.loans.firstOrNull { it.id == top.itemId }?.let(onPayLoan)
                                        } else {
                                            state.subscriptions.firstOrNull { it.id == top.itemId }?.let(onPaySubscription)
                                        }
                                    }
                                ) {
                                    Text("Pay")
                                }
                            }
                        }
                    }
                }

                // Tabs
                item {
                    ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Loans & EMIs (${state.loans.size})") },
                            modifier = Modifier.testTag("p5_tab_loans")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Income (${state.incomeSources.size})") },
                            modifier = Modifier.testTag("p5_tab_income")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("Subs & Recharges (${state.subscriptions.size})") },
                            modifier = Modifier.testTag("p5_tab_subs")
                        )
                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            text = { Text("History (${state.payments.size})") },
                            modifier = Modifier.testTag("p5_tab_history")
                        )
                    }
                }

                when (selectedTab) {
                    0 -> {
                        if (state.loans.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = "No Loans or EMIs Tracked",
                                    subtitle = "Add home, car, or personal loans to monitor remaining balance, tenure, payment history, and 3-day EMI reminders.",
                                    primaryActionLabel = "Add Loan / EMI",
                                    onPrimaryAction = onAddLoan,
                                    secondaryActionLabel = "Load Sample Data",
                                    onSecondaryAction = onLoadSample
                                )
                            }
                        } else {
                            items(state.loans, key = { it.id }) { loan ->
                                val history = paymentsByItem[loan.id].orEmpty()
                                val expanded = loan.id in expandedIds
                                LoanCard(
                                    loan = loan,
                                    today = today,
                                    history = history,
                                    expanded = expanded,
                                    hideAmounts = hideAmounts,
                                    onToggleExpand = {
                                        expandedIds = if (expanded) expandedIds - loan.id else expandedIds + loan.id
                                    },
                                    onPay = { onPayLoan(loan) },
                                    onEdit = { onEditLoan(loan) },
                                    onDelete = { onDeleteLoan(loan) },
                                    onDeletePayment = onDeletePayment
                                )
                            }
                        }
                    }

                    1 -> {
                        if (state.incomeSources.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = "No Income Sources Yet",
                                    subtitle = "Track salary, business, commission, interest, or rental income with frequency and optional next payout date.",
                                    primaryActionLabel = "Add Income Source",
                                    onPrimaryAction = onAddIncome,
                                    secondaryActionLabel = "Load Sample Data",
                                    onSecondaryAction = onLoadSample
                                )
                            }
                        } else {
                            items(state.incomeSources, key = { it.id }) { src ->
                                val history = paymentsByItem[src.id].orEmpty()
                                val expanded = src.id in expandedIds
                                IncomeSourceCard(
                                    source = src,
                                    history = history,
                                    expanded = expanded,
                                    hideAmounts = hideAmounts,
                                    onToggleExpand = {
                                        expandedIds = if (expanded) expandedIds - src.id else expandedIds + src.id
                                    },
                                    onReceive = { onReceiveIncome(src) },
                                    onEdit = { onEditIncome(src) },
                                    onDelete = { onDeleteIncome(src) },
                                    onDeletePayment = onDeletePayment
                                )
                            }
                        }
                    }

                    2 -> {
                        if (state.subscriptions.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = "No Subscriptions or Recharges",
                                    subtitle = "Track streaming plans, mobile recharges, broadband, and cloud tools with 3-day renewal and expiry alerts.",
                                    primaryActionLabel = "Add Subscription",
                                    onPrimaryAction = onAddSubscription,
                                    secondaryActionLabel = "Load Sample Data",
                                    onSecondaryAction = onLoadSample
                                )
                            }
                        } else {
                            items(state.subscriptions, key = { it.id }) { sub ->
                                val history = paymentsByItem[sub.id].orEmpty()
                                val expanded = sub.id in expandedIds
                                SubscriptionCard(
                                    sub = sub,
                                    today = today,
                                    history = history,
                                    expanded = expanded,
                                    hideAmounts = hideAmounts,
                                    onToggleExpand = {
                                        expandedIds = if (expanded) expandedIds - sub.id else expandedIds + sub.id
                                    },
                                    onPay = { onPaySubscription(sub) },
                                    onEdit = { onEditSubscription(sub) },
                                    onDelete = { onDeleteSubscription(sub) },
                                    onDeletePayment = onDeletePayment
                                )
                            }
                        }
                    }

                    3 -> {
                        item { SectionHeader("Unified Payment History") }
                        if (state.payments.isEmpty()) {
                            item {
                                WealthCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.History, contentDescription = null, tint = WealthTheme.colors.textSecondary)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "Paid EMIs, received income, and renewed subscriptions appear here.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = WealthTheme.colors.textSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            items(state.payments, key = { it.id }) { p ->
                                val isIncome = p.kindEnum == CommitmentPaymentKind.INCOME_SOURCE
                                val tint = if (isIncome) WealthTheme.colors.positive else WealthTheme.colors.negative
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
                                                imageVector = when (p.kindEnum) {
                                                    CommitmentPaymentKind.LOAN_EMI -> Icons.Rounded.AccountBalance
                                                    CommitmentPaymentKind.INCOME_SOURCE -> Icons.Rounded.Payments
                                                    CommitmentPaymentKind.SUBSCRIPTION -> Icons.Rounded.Subscriptions
                                                },
                                                contentDescription = null,
                                                tint = tint,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.title, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                buildString {
                                                    append(p.kindEnum.label)
                                                    append(" • ${DateHelper.shortDateLabel(p.paymentDate)}")
                                                    if (!p.accountName.isNullOrBlank()) append(" • ${p.accountName}")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = WealthTheme.colors.textSecondary
                                            )
                                            if (p.note.isNotBlank()) {
                                                Text(p.note, style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                                            }
                                        }
                                        Text(
                                            InrFormatter.formatPaise(if (isIncome) p.amountPaise else -p.amountPaise, hideAmounts, signed = isIncome),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = tint
                                        )
                                        IconButton(onClick = { onDeletePayment(p) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Reverse payment", modifier = Modifier.size(18.dp))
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
private fun P5HeroStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f))
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun LoanCard(
    loan: LoanItem,
    today: String,
    history: List<CommitmentPayment>,
    expanded: Boolean,
    hideAmounts: Boolean,
    onToggleExpand: () -> Unit,
    onPay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeletePayment: (CommitmentPayment) -> Unit
) {
    val days = DateHelper.daysBetweenIso(today, loan.nextDueDate) ?: 99L
    val badgeText = when {
        loan.isPaidOff -> "Paid Off"
        days < 0 -> "Overdue ${-days}d"
        days == 0L -> "Due Today"
        days in 1L..3L -> "Due in ${days}d"
        else -> "Due ${DateHelper.shortDateLabel(loan.nextDueDate)}"
    }
    val (bg, fg) = when {
        loan.isPaidOff -> WealthTheme.colors.positiveContainer to WealthTheme.colors.positive
        days <= 0L -> WealthTheme.colors.negativeContainer to WealthTheme.colors.negative
        days in 1L..3L -> WealthTheme.colors.warningContainer to WealthTheme.colors.warning
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
    }

    WealthCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(loan.loanName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    StatusPill(badgeText, bg, fg)
                }
                Text(
                    "${loan.lender} • ${String.format("%.2f", loan.interestRatePct)}% p.a. • ${loan.paidInstallments}/${loan.tenureMonths} EMIs",
                    style = MaterialTheme.typography.bodySmall,
                    color = WealthTheme.colors.textSecondary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("EMI", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
                Text(
                    InrFormatter.formatPaise(loan.emiAmountPaise, hideAmounts),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = WealthTheme.colors.negative
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { loan.progressRatio },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Paid: ${InrFormatter.formatCompactPaise(loan.paidPaise, hideAmounts)}", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.positive)
            Text("Remaining: ${InrFormatter.formatCompactPaise(loan.remainingPaise, hideAmounts)}", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
            Text("Principal: ${InrFormatter.formatCompactPaise(loan.principalPaise, hideAmounts)}", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.textSecondary)
        }
        if (loan.note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(loan.note, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            if (!loan.isPaidOff) {
                Button(onClick = onPay, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mark EMI Paid")
                }
            } else {
                Text("Loan Closed", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.positive)
            }
            Row {
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit loan", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete loan", modifier = Modifier.size(18.dp)) }
            }
        }
        ExpandablePaymentHistory(history, expanded, hideAmounts, onToggleExpand, onDeletePayment)
    }
}

@Composable
private fun IncomeSourceCard(
    source: IncomeSource,
    history: List<CommitmentPayment>,
    expanded: Boolean,
    hideAmounts: Boolean,
    onToggleExpand: () -> Unit,
    onReceive: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeletePayment: (CommitmentPayment) -> Unit
) {
    WealthCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(source.sourceName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    StatusPill(source.sourceType, WealthTheme.colors.positiveContainer, WealthTheme.colors.positive)
                }
                Text(
                    buildString {
                        append(source.frequencyEnum.label)
                        if (!source.accountName.isNullOrBlank()) append(" • ${source.accountName}")
                        if (!source.nextDate.isNullOrBlank()) append(" • Next ${DateHelper.shortDateLabel(source.nextDate)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = WealthTheme.colors.textSecondary
                )
            }
            Text(
                InrFormatter.formatPaise(source.amountPaise, hideAmounts),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = WealthTheme.colors.positive
            )
        }
        if (source.notes.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(source.notes, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Button(onClick = onReceive, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mark Received")
            }
            Row {
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit income source", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete income source", modifier = Modifier.size(18.dp)) }
            }
        }
        ExpandablePaymentHistory(history, expanded, hideAmounts, onToggleExpand, onDeletePayment)
    }
}

@Composable
private fun SubscriptionCard(
    sub: SubscriptionItem,
    today: String,
    history: List<CommitmentPayment>,
    expanded: Boolean,
    hideAmounts: Boolean,
    onToggleExpand: () -> Unit,
    onPay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeletePayment: (CommitmentPayment) -> Unit
) {
    val label = sub.displayStatusLabel(today)
    val days = DateHelper.daysBetweenIso(today, sub.renewalDate) ?: 99L
    val (bg, fg) = when {
        sub.statusEnum == SubscriptionStatus.PAUSED || sub.statusEnum == SubscriptionStatus.CANCELLED ->
            MaterialTheme.colorScheme.surfaceVariant to WealthTheme.colors.textSecondary
        label == "Expired" || days <= 0L -> WealthTheme.colors.negativeContainer to WealthTheme.colors.negative
        days in 1L..3L -> WealthTheme.colors.warningContainer to WealthTheme.colors.warning
        else -> WealthTheme.colors.positiveContainer to WealthTheme.colors.positive
    }

    WealthCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sub.serviceName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    StatusPill(label, bg, fg)
                }
                Text(
                    buildString {
                        append("${sub.category} • ${sub.frequencyEnum.label}")
                        if (!sub.accountName.isNullOrBlank()) append(" • ${sub.accountName}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = WealthTheme.colors.textSecondary
                )
            }
            Text(
                InrFormatter.formatPaise(sub.amountPaise, hideAmounts),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill("Billed ${DateHelper.shortDateLabel(sub.billingDate)}", MaterialTheme.colorScheme.surfaceVariant, WealthTheme.colors.textSecondary)
            StatusPill("Renews ${DateHelper.shortDateLabel(sub.renewalDate)}", bg, fg)
            if (sub.autoRemind3Days) StatusPill("3d reminder", MaterialTheme.colorScheme.surfaceVariant, WealthTheme.colors.textSecondary)
        }
        if (sub.notes.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(sub.notes, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Button(onClick = onPay, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mark Paid")
            }
            Row {
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit subscription", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete subscription", modifier = Modifier.size(18.dp)) }
            }
        }
        ExpandablePaymentHistory(history, expanded, hideAmounts, onToggleExpand, onDeletePayment)
    }
}

@Composable
private fun ExpandablePaymentHistory(
    history: List<CommitmentPayment>,
    expanded: Boolean,
    hideAmounts: Boolean,
    onToggleExpand: () -> Unit,
    onDeletePayment: (CommitmentPayment) -> Unit
) {
    if (history.isEmpty()) return
    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Payment History (${history.size})", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
        IconButton(onClick = onToggleExpand) {
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse history" else "Expand history"
            )
        }
    }
    if (expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            history.forEach { p ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${DateHelper.shortDateLabel(p.paymentDate)} • ${InrFormatter.formatPaise(p.amountPaise, hideAmounts)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        if (p.note.isNotBlank() || !p.accountName.isNullOrBlank()) {
                            Text(
                                listOfNotNull(p.accountName, p.note.takeIf { it.isNotBlank() }).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = WealthTheme.colors.textSecondary
                            )
                        }
                    }
                    IconButton(onClick = { onDeletePayment(p) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Reverse payment", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
