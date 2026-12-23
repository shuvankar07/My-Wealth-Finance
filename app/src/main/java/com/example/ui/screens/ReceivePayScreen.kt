package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.example.data.model.CounterpartyEntry
import com.example.data.model.EntryStatus
import com.example.data.model.ReceivePayAlertType
import com.example.data.model.Settlement
import com.example.data.model.SubscriptionStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.theme.HighlightGold
import com.example.ui.theme.MutedGold
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.Phase5UiSnapshot
import com.example.ui.viewmodel.WealthUiSnapshot

private enum class ReceivePayFilter(val label: String) {
    ALL("All"),
    RECEIVE("Receive"),
    PAY("Pay"),
    OVERDUE("Overdue"),
    SETTLED("Settled")
}

private data class CalendarItem(
    val key: String,
    val date: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val amountPaise: Long,
    val isUrgent: Boolean,
    val isPositive: Boolean,
    val isCompleted: Boolean
)

private fun openReceiptSafely(context: Context, uriString: String) {
    try {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app available to open this receipt.", Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, "Could not open the attached receipt.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun ReceivePayScreen(
    snapshot: WealthUiSnapshot,
    onBack: () -> Unit,
    onAddEntry: () -> Unit,
    onEditEntry: (CounterpartyEntry) -> Unit,
    onSettleEntry: (CounterpartyEntry) -> Unit,
    onMarkSettled: (CounterpartyEntry) -> Unit,
    onDeleteEntry: (CounterpartyEntry) -> Unit,
    onDeleteSettlement: (Settlement) -> Unit,
    onLoadSample: () -> Unit,
    phase5State: Phase5UiSnapshot = Phase5UiSnapshot()
) {
    val context = LocalContext.current
    val today = DateHelper.todayIso()
    val hidden = snapshot.hideAmounts
    val summary = snapshot.receivePaySummary
    var selectedTab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(ReceivePayFilter.ALL) }
    var expandedEntryIds by remember { mutableStateOf(setOf<String>()) }

    val sendAlertsNow = {
        val sent = PaymentReminderNotifier.notifyAlerts(context, summary.alerts, hidden)
        val msg = when {
            summary.alerts.isEmpty() -> "No active overdue, due-today, or 3-day payment alerts."
            sent > 0 -> "Sent $sent payment reminder notification(s)."
            else -> "Notifications unavailable — check app settings."
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            sendAlertsNow()
        } else {
            Toast.makeText(context, "Notification permission denied.", Toast.LENGTH_SHORT).show()
        }
    }

    val filteredEntries = remember(snapshot.counterpartyEntries, filter, today) {
        snapshot.counterpartyEntries.filter { entry ->
            val st = entry.effectiveStatus(today)
            when (filter) {
                ReceivePayFilter.ALL -> true
                ReceivePayFilter.RECEIVE -> entry.isReceivable
                ReceivePayFilter.PAY -> !entry.isReceivable
                ReceivePayFilter.OVERDUE -> st == EntryStatus.OVERDUE
                ReceivePayFilter.SETTLED -> st == EntryStatus.SETTLED
            }
        }
    }

    val settlementsByEntry = remember(snapshot.settlements) {
        snapshot.settlements.groupBy { it.entryId }
    }

    val calendarItems = remember(snapshot.counterpartyEntries, snapshot.reminders, phase5State.loans, phase5State.subscriptions, today) {
        val list = mutableListOf<CalendarItem>()
        snapshot.counterpartyEntries.forEach { entry ->
            val st = entry.effectiveStatus(today)
            if (entry.remainingPaise > 0L) {
                val days = DateHelper.daysBetweenIso(today, entry.expectedDueDate) ?: 99L
                list.add(
                    CalendarItem(
                        key = "cp_due_${entry.id}",
                        date = entry.expectedDueDate,
                        title = entry.personName,
                        subtitle = "${if (entry.isReceivable) "Collect" else "Pay"} • ${entry.purpose.ifBlank { "Payment" }}",
                        badge = when {
                            days < 0 -> "Overdue ${-days}d"
                            days == 0L -> "Due Today"
                            days in 1L..3L -> "In ${days}d"
                            else -> entry.directionEnum.shortLabel
                        },
                        amountPaise = entry.remainingPaise,
                        isUrgent = days <= 3L,
                        isPositive = entry.isReceivable,
                        isCompleted = st == EntryStatus.SETTLED
                    )
                )
                entry.customReminderDate?.takeIf { DateHelper.isValidIsoDate(it) }?.let { remDate ->
                    list.add(
                        CalendarItem(
                            key = "cp_rem_${entry.id}",
                            date = remDate,
                            title = "Reminder: ${entry.personName}",
                            subtitle = entry.purpose.ifBlank { "Custom payment reminder" },
                            badge = "Custom",
                            amountPaise = entry.remainingPaise,
                            isUrgent = remDate <= today,
                            isPositive = entry.isReceivable,
                            isCompleted = false
                        )
                    )
                }
            }
        }
        phase5State.loans.forEach { loan ->
            if (!loan.isPaidOff && DateHelper.isValidIsoDate(loan.nextDueDate)) {
                val days = DateHelper.daysBetweenIso(today, loan.nextDueDate) ?: 99L
                list.add(
                    CalendarItem(
                        key = "p5_loan_${loan.id}",
                        date = loan.nextDueDate,
                        title = loan.loanName,
                        subtitle = "${loan.lender} • EMI #${(loan.paidInstallments + 1).coerceAtMost(loan.tenureMonths)}",
                        badge = when {
                            days < 0 -> "EMI Overdue"
                            days == 0L -> "EMI Today"
                            days in 1L..3L -> "EMI in ${days}d"
                            else -> "Loan EMI"
                        },
                        amountPaise = loan.emiAmountPaise,
                        isUrgent = days <= 3L,
                        isPositive = false,
                        isCompleted = false
                    )
                )
            }
        }
        phase5State.subscriptions.forEach { sub ->
            if (sub.statusEnum != SubscriptionStatus.PAUSED &&
                sub.statusEnum != SubscriptionStatus.CANCELLED &&
                DateHelper.isValidIsoDate(sub.renewalDate)
            ) {
                val days = DateHelper.daysBetweenIso(today, sub.renewalDate) ?: 99L
                list.add(
                    CalendarItem(
                        key = "p5_sub_${sub.id}",
                        date = sub.renewalDate,
                        title = sub.serviceName,
                        subtitle = "${sub.category} • ${sub.frequencyEnum.label}",
                        badge = when {
                            days < 0 -> "Expired"
                            days == 0L -> "Renews Today"
                            days in 1L..3L -> "In ${days}d"
                            else -> "Renewal"
                        },
                        amountPaise = sub.amountPaise,
                        isUrgent = days <= 3L,
                        isPositive = false,
                        isCompleted = false
                    )
                )
            }
        }
        snapshot.reminders.forEach { rem ->
            val days = DateHelper.daysBetweenIso(today, rem.dueDate) ?: 99L
            list.add(
                CalendarItem(
                    key = "rem_${rem.id}",
                    date = rem.dueDate,
                    title = rem.title,
                    subtitle = rem.reminderKind.label,
                    badge = if (rem.paid) "Paid" else rem.reminderKind.label,
                    amountPaise = rem.amountPaise,
                    isUrgent = !rem.paid && days <= 3L,
                    isPositive = false,
                    isCompleted = rem.paid
                )
            )
        }
        list.sortedWith(compareBy<CalendarItem> { it.isCompleted }.thenBy { it.date })
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddEntry,
                modifier = Modifier.testTag("rp_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add entry")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("rp_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Money to Receive & Pay",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Receivables, payables & reminders",
                        style = MaterialTheme.typography.bodySmall,
                        color = WealthTheme.colors.textSecondary
                    )
                }
                IconButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !PaymentReminderNotifier.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            sendAlertsNow()
                        }
                    },
                    modifier = Modifier.testTag("rp_notify_button")
                ) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = "Send due payment notifications",
                        tint = if (summary.alerts.isNotEmpty()) WealthTheme.colors.warning else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Overview Card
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
                                        text = "NET OUTSTANDING",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MutedGold
                                    )
                                    StatusPill(
                                        text = if (summary.overdueCount > 0) "${summary.overdueCount} Overdue" else "${summary.upcomingCount} Upcoming",
                                        containerColor = if (summary.overdueCount > 0) Color(0xFFE76F51).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
                                        contentColor = if (summary.overdueCount > 0) Color(0xFFFED7AA) else Color.White
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = InrFormatter.formatPaise(summary.netOutstandingPaise, hidden = hidden, signed = true),
                                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                    color = HighlightGold,
                                    modifier = Modifier.testTag("rp_net_outstanding")
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    OverviewStat(
                                        label = "To Receive",
                                        value = InrFormatter.formatPaise(summary.totalReceivablePaise, hidden),
                                        color = Color(0xFF5EEAD4)
                                    )
                                    OverviewStat(
                                        label = "To Pay",
                                        value = InrFormatter.formatPaise(summary.totalPayablePaise, hidden),
                                        color = Color(0xFFFDA4AF)
                                    )
                                    OverviewStat(
                                        label = "Settled",
                                        value = "${summary.settledCount}",
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Alert Strip
                if (summary.alerts.isNotEmpty()) {
                    item {
                        val topAlert = summary.alerts.first()
                        val isOverdue = topAlert.type == ReceivePayAlertType.OVERDUE
                        WealthCard(
                            containerColor = if (isOverdue) WealthTheme.colors.negativeContainer else WealthTheme.colors.warningContainer
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (isOverdue) WealthTheme.colors.negative else WealthTheme.colors.warning
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "${summary.alerts.size} active payment alert(s)",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "${topAlert.triggerLabel}: ${topAlert.entry.personName} (${InrFormatter.formatPaise(topAlert.entry.remainingPaise, hidden)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WealthTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                TextButton(onClick = { onSettleEntry(topAlert.entry) }) {
                                    Text("Settle")
                                }
                            }
                        }
                    }
                }

                // Tabs
                item {
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Entries (${snapshot.counterpartyEntries.size})") },
                            modifier = Modifier.testTag("rp_tab_entries")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Calendar") },
                            modifier = Modifier.testTag("rp_tab_calendar")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("History (${snapshot.settlements.size})") },
                            modifier = Modifier.testTag("rp_tab_history")
                        )
                    }
                }

                when (selectedTab) {
                    0 -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReceivePayFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = filter == f,
                                        onClick = { filter = f },
                                        label = { Text(f.label) },
                                        modifier = Modifier.testTag("rp_filter_${f.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        if (snapshot.counterpartyEntries.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = "No Receivables or Payables",
                                    subtitle = "Track money lent, bills paid on behalf of friends, or borrowed amounts without distorting income or expenses.",
                                    primaryActionLabel = "Add Entry",
                                    onPrimaryAction = onAddEntry,
                                    secondaryActionLabel = "Load Naran ₹2,000 Example",
                                    onSecondaryAction = onLoadSample
                                )
                            }
                        } else if (filteredEntries.isEmpty()) {
                            item {
                                WealthCard {
                                    Text(
                                        "No entries match the ${filter.label} filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = WealthTheme.colors.textSecondary
                                    )
                                }
                            }
                        } else {
                            items(filteredEntries, key = { it.id }) { entry ->
                                val st = entry.effectiveStatus(today)
                                val entrySettlements = settlementsByEntry[entry.id].orEmpty()
                                val expanded = entry.id in expandedEntryIds
                                CounterpartyEntryCard(
                                    entry = entry,
                                    status = st,
                                    settlements = entrySettlements,
                                    expanded = expanded,
                                    hideAmounts = hidden,
                                    onToggleExpand = {
                                        expandedEntryIds = if (expanded) {
                                            expandedEntryIds - entry.id
                                        } else {
                                            expandedEntryIds + entry.id
                                        }
                                    },
                                    onOpenReceipt = { uri -> openReceiptSafely(context, uri) },
                                    onEdit = { onEditEntry(entry) },
                                    onSettle = { onSettleEntry(entry) },
                                    onMarkSettled = { onMarkSettled(entry) },
                                    onDelete = { onDeleteEntry(entry) },
                                    onDeleteSettlement = onDeleteSettlement
                                )
                            }
                        }
                    }

                    1 -> {
                        item {
                            SectionHeader("Unified Financial Calendar")
                        }
                        if (calendarItems.isEmpty()) {
                            item {
                                WealthCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Event, contentDescription = null, tint = WealthTheme.colors.textSecondary)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "No upcoming due dates or custom reminders.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = WealthTheme.colors.textSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            items(calendarItems, key = { it.key }) { item ->
                                WealthCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (item.isUrgent && !item.isCompleted) {
                                                WealthTheme.colors.negativeContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .width(64.dp)
                                                    .padding(vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = DateHelper.shortDateLabel(item.date),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (item.isUrgent && !item.isCompleted) {
                                                        WealthTheme.colors.negative
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Spacer(Modifier.height(4.dp))
                                            StatusPill(
                                                text = item.badge,
                                                containerColor = when {
                                                    item.isCompleted -> WealthTheme.colors.positiveContainer
                                                    item.isUrgent -> WealthTheme.colors.warningContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                },
                                                contentColor = when {
                                                    item.isCompleted -> WealthTheme.colors.positive
                                                    item.isUrgent -> WealthTheme.colors.warning
                                                    else -> WealthTheme.colors.textSecondary
                                                }
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = InrFormatter.formatPaise(item.amountPaise, hidden),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (item.isCompleted) WealthTheme.colors.textSecondary
                                            else if (item.isPositive) WealthTheme.colors.positive
                                            else WealthTheme.colors.negative
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        item {
                            SectionHeader("Settlement History")
                        }
                        if (snapshot.settlements.isEmpty()) {
                            item {
                                WealthCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.History, contentDescription = null, tint = WealthTheme.colors.textSecondary)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "Partial and full settlements will appear here.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = WealthTheme.colors.textSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            items(snapshot.settlements, key = { it.id }) { st ->
                                WealthCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background(
                                                    (if (st.isReceivable) WealthTheme.colors.positive else WealthTheme.colors.negative)
                                                        .copy(alpha = 0.14f),
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Payments,
                                                contentDescription = null,
                                                tint = if (st.isReceivable) WealthTheme.colors.positive else WealthTheme.colors.negative,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(st.personName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                buildString {
                                                    append(if (st.isReceivable) "Collected" else "Paid")
                                                    append(" • ${DateHelper.shortDateLabel(st.paymentDate)}")
                                                    if (!st.accountName.isNullOrBlank()) append(" • ${st.accountName}")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = WealthTheme.colors.textSecondary
                                            )
                                            if (st.note.isNotBlank()) {
                                                Text(st.note, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            if (!st.receiptUri.isNullOrBlank()) {
                                                TextButton(
                                                    onClick = { openReceiptSafely(context, st.receiptUri) },
                                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                                ) {
                                                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(st.receiptName ?: "Receipt", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                        Text(
                                            text = InrFormatter.formatPaise(
                                                if (st.isReceivable) st.amountPaise else -st.amountPaise,
                                                hidden = hidden,
                                                signed = st.isReceivable
                                            ),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (st.isReceivable) WealthTheme.colors.positive else WealthTheme.colors.negative
                                        )
                                        IconButton(onClick = { onDeleteSettlement(st) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Reverse settlement",
                                                modifier = Modifier.size(18.dp)
                                            )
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
private fun OverviewStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f))
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun CounterpartyEntryCard(
    entry: CounterpartyEntry,
    status: EntryStatus,
    settlements: List<Settlement>,
    expanded: Boolean,
    hideAmounts: Boolean,
    onToggleExpand: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onEdit: () -> Unit,
    onSettle: () -> Unit,
    onMarkSettled: () -> Unit,
    onDelete: () -> Unit,
    onDeleteSettlement: (Settlement) -> Unit
) {
    val accent = if (entry.isReceivable) WealthTheme.colors.positive else WealthTheme.colors.negative
    val (statusBg, statusFg) = when (status) {
        EntryStatus.SETTLED -> WealthTheme.colors.positiveContainer to WealthTheme.colors.positive
        EntryStatus.OVERDUE -> WealthTheme.colors.negativeContainer to WealthTheme.colors.negative
        EntryStatus.PARTIALLY_SETTLED -> WealthTheme.colors.goldContainer to WealthTheme.colors.onGoldContainer
        EntryStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
    }

    WealthCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = entry.personName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusPill(
                        text = status.label,
                        containerColor = statusBg,
                        contentColor = statusFg
                    )
                }
                if (entry.purpose.isNotBlank()) {
                    Text(
                        text = entry.purpose,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WealthTheme.colors.textSecondary
                    )
                }
                if (!entry.mobileNumber.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(13.dp), tint = WealthTheme.colors.textSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text(entry.mobileNumber, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (entry.isReceivable) "RECEIVE" else "PAY",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                Text(
                    text = InrFormatter.formatPaise(entry.remainingPaise, hideAmounts),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (status == EntryStatus.SETTLED) WealthTheme.colors.textSecondary else accent
                )
                Text(
                    text = "of ${InrFormatter.formatPaise(entry.amountPaise, hideAmounts)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = WealthTheme.colors.textSecondary
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { entry.settlementProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = accent,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
        Spacer(Modifier.height(8.dp))

        // Date & reminder metadata pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                text = "Due ${DateHelper.shortDateLabel(entry.expectedDueDate)}",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (entry.autoRemind3Days) {
                StatusPill("3d before", MaterialTheme.colorScheme.surfaceVariant, WealthTheme.colors.textSecondary)
            }
            if (entry.autoRemindOnDue) {
                StatusPill("On due", MaterialTheme.colorScheme.surfaceVariant, WealthTheme.colors.textSecondary)
            }
            if (!entry.customReminderDate.isNullOrBlank()) {
                StatusPill(
                    "Custom ${DateHelper.shortDateLabel(entry.customReminderDate)}",
                    WealthTheme.colors.goldContainer,
                    WealthTheme.colors.onGoldContainer
                )
            }
            if (entry.ledgerSynced) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WealthTheme.colors.positiveContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.SyncAlt, contentDescription = null, modifier = Modifier.size(12.dp), tint = WealthTheme.colors.positive)
                        Spacer(Modifier.width(4.dp))
                        Text("Ledger Synced", style = MaterialTheme.typography.labelSmall, color = WealthTheme.colors.positive)
                    }
                }
            }
        }

        if (!entry.receiptUri.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { onOpenReceipt(entry.receiptUri) },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, WealthTheme.colors.subtleBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(entry.receiptName ?: "View Receipt", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (status != EntryStatus.SETTLED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSettle,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("rp_settle_${entry.id}")
                    ) {
                        Text(if (entry.isReceivable) "Collect" else "Pay")
                    }
                    OutlinedButton(
                        onClick = onMarkSettled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Settled")
                    }
                }
            } else {
                Text(
                    "Paid in full",
                    style = MaterialTheme.typography.labelMedium,
                    color = WealthTheme.colors.positive
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit entry", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", modifier = Modifier.size(18.dp))
                }
            }
        }

        if (settlements.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Payment History (${settlements.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = WealthTheme.colors.textSecondary
                )
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse payment history" else "Expand payment history"
                    )
                }
            }
            if (expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    settlements.forEach { st ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${DateHelper.shortDateLabel(st.paymentDate)} • ${InrFormatter.formatPaise(st.amountPaise, hideAmounts)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    buildString {
                                        if (!st.accountName.isNullOrBlank()) append(st.accountName)
                                        if (st.note.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(st.note)
                                        }
                                    }.ifBlank { "Recorded settlement" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WealthTheme.colors.textSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteSettlement(st) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Reverse payment", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
