package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateHelper
import com.example.core.InrFormatter
import com.example.data.model.TransactionRecord
import com.example.data.model.TxnType
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.WealthCard
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.WealthUiSnapshot

@Composable
fun LedgerScreen(
    snapshot: WealthUiSnapshot,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddTxn: () -> Unit,
    onEditTxn: (TransactionRecord) -> Unit,
    onDeleteTxn: (TransactionRecord) -> Unit,
    onTransfer: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TxnType?>(null) }
    var accountFilterId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(snapshot.monthTransactions, search, typeFilter, accountFilterId) {
        snapshot.monthTransactions.filter { tx ->
            val matchesType = typeFilter == null || tx.txnType == typeFilter
            val matchesAcc = accountFilterId == null || tx.accountId == accountFilterId
            val q = search.trim()
            val matchesSearch = q.isEmpty() ||
                tx.merchant.contains(q, ignoreCase = true) ||
                tx.note.contains(q, ignoreCase = true) ||
                tx.categoryName.contains(q, ignoreCase = true) ||
                tx.utrRrn.orEmpty().contains(q, ignoreCase = true)
            matchesType && matchesAcc && matchesSearch
        }
    }

    val groupedByDate = remember(filtered) {
        filtered.groupBy { it.txnDate }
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
                Text("Ledger", style = MaterialTheme.typography.headlineMedium)
                MonthSelectorBar(snapshot.selectedMonth, onPrevMonth, onNextMonth)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onTransfer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("ledger_transfer_button")
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Transfer")
                }
                androidx.compose.material3.Button(
                    onClick = onAddTxn,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("ledger_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Entry")
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search merchant, note, UTR/RRN...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("ledger_search_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = typeFilter == null,
                        onClick = { typeFilter = null },
                        label = { Text("All") }
                    )
                }
                items(TxnType.entries) { t ->
                    FilterChip(
                        selected = typeFilter == t,
                        onClick = { typeFilter = if (typeFilter == t) null else t },
                        label = { Text(t.label) }
                    )
                }
                items(snapshot.accounts, key = { it.id }) { acc ->
                    FilterChip(
                        selected = accountFilterId == acc.id,
                        onClick = { accountFilterId = if (accountFilterId == acc.id) null else acc.id },
                        label = { Text(acc.name) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No matching entries",
                    subtitle = "Record an income/expense entry or switch months to inspect earlier transactions.",
                    primaryActionLabel = "Record Transaction",
                    onPrimaryAction = onAddTxn
                )
            }
        } else {
            groupedByDate.forEach { (dateIso, dayTxns) ->
                item(key = "hdr_$dateIso") {
                    Text(
                        text = DateHelper.shortDateLabel(dateIso) + " • $dateIso",
                        style = MaterialTheme.typography.labelMedium,
                        color = WealthTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(dayTxns, key = { it.id }) { tx ->
                    val isIncome = tx.txnType == TxnType.INCOME
                    val isTransfer = tx.txnType == TxnType.TRANSFER
                    val tint = when {
                        isTransfer -> MaterialTheme.colorScheme.secondary
                        isIncome -> WealthTheme.colors.positive
                        else -> WealthTheme.colors.negative
                    }
                    WealthCard(
                        modifier = Modifier.clickable { if (!isTransfer) onEditTxn(tx) }
                    ) {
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
                                Text(
                                    tx.merchant.ifBlank { tx.categoryName },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${tx.categoryName} • ${tx.accountName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WealthTheme.colors.textSecondary
                                )
                                if (!tx.utrRrn.isNullOrBlank()) {
                                    Text(
                                        "UTR ${tx.utrRrn}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = WealthTheme.colors.textSecondary
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = when {
                                        isTransfer -> if (tx.transferSide == "CREDIT") "+${InrFormatter.formatPaise(tx.amountPaise, snapshot.hideAmounts)}" else "-${InrFormatter.formatPaise(tx.amountPaise, snapshot.hideAmounts)}"
                                        isIncome -> InrFormatter.formatPaise(tx.amountPaise, snapshot.hideAmounts, signed = true)
                                        else -> InrFormatter.formatPaise(-tx.amountPaise, snapshot.hideAmounts)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = tint
                                )
                                IconButton(onClick = { onDeleteTxn(tx) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete transaction",
                                        tint = WealthTheme.colors.textSecondary,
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
