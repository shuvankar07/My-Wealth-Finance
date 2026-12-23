package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.DateHelper
import com.example.core.InrFormatter
import com.example.data.model.Account
import com.example.data.model.AccountType
import com.example.data.model.AssetClass
import com.example.data.model.Budget
import com.example.data.model.CashflowType
import com.example.data.model.Category
import com.example.data.model.Holding
import com.example.data.model.Reminder
import com.example.data.model.ReminderKind
import com.example.data.model.RuleMatchType
import com.example.data.model.TransactionRecord
import com.example.data.model.TxnType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SimpleDropdown(
    label: String,
    items: List<T>,
    selected: T?,
    itemLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selected?.let(itemLabel) ?: "Select...",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(itemLabel(item)) },
                    onClick = {
                        onSelect(item)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun TransactionFormDialog(
    existing: TransactionRecord?,
    accounts: List<Account>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (txnDate: String, type: TxnType, amountPaise: Long, account: Account, category: Category, merchant: String, note: String) -> Unit
) {
    var type by remember { mutableStateOf(existing?.txnType?.takeIf { it != TxnType.TRANSFER } ?: TxnType.EXPENSE) }
    var amountText by remember { mutableStateOf(existing?.let { (it.amountPaise / 100.0).toString().removeSuffix(".0") }.orEmpty()) }
    var dateText by remember { mutableStateOf(existing?.txnDate ?: DateHelper.todayIso()) }
    var merchant by remember { mutableStateOf(existing?.merchant.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var selectedAccount by remember(accounts) {
        mutableStateOf(accounts.firstOrNull { it.id == existing?.accountId } ?: accounts.firstOrNull())
    }
    val filteredCats = remember(categories, type) {
        val kindStr = if (type == TxnType.INCOME) "INCOME" else "EXPENSE"
        categories.filter { it.kind == kindStr }.ifEmpty { categories }
    }
    var selectedCategory by remember(filteredCats) {
        mutableStateOf(filteredCats.firstOrNull { it.id == existing?.categoryId } ?: filteredCats.firstOrNull())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Record Transaction" else "Edit Transaction") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == TxnType.EXPENSE,
                        onClick = { type = TxnType.EXPENSE },
                        label = { Text("Expense") }
                    )
                    FilterChip(
                        selected = type == TxnType.INCOME,
                        onClick = { type = TxnType.INCOME },
                        label = { Text("Income") }
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("txn_amount_input")
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Merchant / Source") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("txn_merchant_input")
                )
                SimpleDropdown(
                    label = "Account",
                    items = accounts,
                    selected = selectedAccount,
                    itemLabel = { it.name },
                    onSelect = { selectedAccount = it }
                )
                SimpleDropdown(
                    label = "Category",
                    items = filteredCats,
                    selected = selectedCategory,
                    itemLabel = { it.name },
                    onSelect = { selectedCategory = it }
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = InrFormatter.parseRupeesToPaise(amountText) ?: return@Button
                    val acc = selectedAccount ?: return@Button
                    val cat = selectedCategory ?: return@Button
                    if (!DateHelper.isValidIsoDate(dateText)) return@Button
                    onSave(dateText, type, paise, acc, cat, merchant.ifBlank { cat.name }, note)
                    onDismiss()
                },
                modifier = Modifier.testTag("txn_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun TransferFormDialog(
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onTransfer: (date: String, amountPaise: Long, from: Account, to: Account, note: String) -> Unit
) {
    var fromAcc by remember(accounts) { mutableStateOf(accounts.firstOrNull()) }
    var toAcc by remember(accounts) { mutableStateOf(accounts.getOrNull(1) ?: accounts.firstOrNull()) }
    var amountText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(DateHelper.todayIso()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account Transfer") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Creates a linked debit/credit pair across own accounts without distorting net worth or cashflow.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SimpleDropdown("From Account", accounts, fromAcc, { it.name }, { fromAcc = it })
                SimpleDropdown("To Account", accounts, toAcc, { it.name }, { toAcc = it })
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = InrFormatter.parseRupeesToPaise(amountText) ?: return@Button
                    val f = fromAcc ?: return@Button
                    val t = toAcc ?: return@Button
                    if (f.id == t.id || !DateHelper.isValidIsoDate(dateText)) return@Button
                    onTransfer(dateText, paise, f, t, note)
                    onDismiss()
                },
                modifier = Modifier.testTag("transfer_submit_button")
            ) { Text("Transfer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AccountFormDialog(
    existing: Account?,
    onDismiss: () -> Unit,
    onSave: (name: String, type: AccountType, institution: String, last4: String, balancePaise: Long, liability: Boolean, colorKey: String) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember { mutableStateOf(existing?.accountType ?: AccountType.BANK) }
    var institution by remember { mutableStateOf(existing?.institution.orEmpty()) }
    var last4 by remember { mutableStateOf(existing?.accountLast4.orEmpty()) }
    var balanceText by remember { mutableStateOf(existing?.let { (kotlin.math.abs(it.balancePaise) / 100.0).toString().removeSuffix(".0") }.orEmpty()) }
    var liability by remember { mutableStateOf(existing?.liability ?: type.defaultLiability) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Account" else "Edit Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_name_input")
                )
                SimpleDropdown(
                    label = "Account Type",
                    items = AccountType.entries,
                    selected = type,
                    itemLabel = { it.label },
                    onSelect = {
                        type = it
                        liability = it.defaultLiability
                    }
                )
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Bank / Institution") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = last4,
                    onValueChange = { if (it.length <= 4) last4 = it.filter { c -> c.isDigit() } },
                    label = { Text("Last 4 Digits") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text(if (liability) "Outstanding Due (₹)" else "Current Balance (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Count as Liability", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = liability, onCheckedChange = { liability = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = InrFormatter.parseRupeesToPaise(balanceText) ?: 0L
                val signed = if (liability) -kotlin.math.abs(parsed) else parsed
                val colorKey = if (liability) "coral" else "navy"
                if (name.isBlank()) return@Button
                onSave(name, type, institution, last4, signed, liability, colorKey)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BudgetFormDialog(
    existing: Budget?,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (category: Category, baseLimitPaise: Long, carryForwardPaise: Long, recurring: Boolean, carryForwardEnabled: Boolean) -> Unit
) {
    val expenseCats = remember(categories) { categories.filter { it.kind == "EXPENSE" }.ifEmpty { categories } }
    var selectedCategory by remember(expenseCats) {
        mutableStateOf(expenseCats.firstOrNull { it.id == existing?.categoryId } ?: expenseCats.firstOrNull())
    }
    var limitText by remember { mutableStateOf(existing?.let { (it.baseLimitPaise / 100.0).toString().removeSuffix(".0") }.orEmpty()) }
    var carryText by remember { mutableStateOf(existing?.let { (it.carryForwardPaise / 100.0).toString().removeSuffix(".0") } ?: "0") }
    var recurring by remember { mutableStateOf(existing?.recurring ?: true) }
    var carryEnabled by remember { mutableStateOf(existing?.carryForwardEnabled ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Set Monthly Budget" else "Edit Budget") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SimpleDropdown("Category", expenseCats, selectedCategory, { it.name }, { selectedCategory = it })
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("Base Monthly Limit (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = carryText,
                    onValueChange = { carryText = it },
                    label = { Text("Carry-Forward Balance (₹, +/-)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recurring Monthly", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = recurring, onCheckedChange = { recurring = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Carry-Forward", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = carryEnabled, onCheckedChange = { carryEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cat = selectedCategory ?: return@Button
                val basePaise = (InrFormatter.parseRupeesToPaise(limitText) ?: 0L).coerceAtLeast(0L)
                val carryPaise = InrFormatter.parseRupeesToPaise(carryText) ?: 0L
                onSave(cat, basePaise, carryPaise, recurring, carryEnabled)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ReminderFormDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, kind: ReminderKind, amountPaise: Long, dueDate: String, note: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ReminderKind.BILL) }
    var amountText by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf(DateHelper.addDaysIso(DateHelper.todayIso(), 3)) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Reminder") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SimpleDropdown("Type", ReminderKind.entries, kind, { it.label }, { kind = it })
                OutlinedTextField(
                    value = amountText, onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val paise = (InrFormatter.parseRupeesToPaise(amountText) ?: 0L).coerceAtLeast(0L)
                if (title.isBlank() || !DateHelper.isValidIsoDate(dueDate)) return@Button
                onSave(title, kind, paise, dueDate, note)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun HoldingFormDialog(
    existing: Holding?,
    onDismiss: () -> Unit,
    onSave: (assetClass: AssetClass, symbol: String, name: String, qty: Double, avgCostPaise: Long, currentValPaise: Long, maturityDate: String?, ratePct: Double) -> Unit
) {
    var assetClass by remember { mutableStateOf(existing?.parsedAssetClass ?: AssetClass.MUTUAL_FUND) }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var symbol by remember { mutableStateOf(existing?.symbolOrIsin.orEmpty()) }
    var qtyText by remember { mutableStateOf(existing?.quantity?.toString()?.removeSuffix(".0") ?: "1") }
    var avgCostText by remember { mutableStateOf(existing?.let { (it.avgCostPaise / 100.0).toString().removeSuffix(".0") }.orEmpty()) }
    var currentValText by remember { mutableStateOf(existing?.let { (it.currentValuePaise / 100.0).toString().removeSuffix(".0") }.orEmpty()) }
    var rateText by remember { mutableStateOf(existing?.interestRatePct?.takeIf { it > 0 }?.toString().orEmpty()) }
    var maturityText by remember { mutableStateOf(existing?.maturityDate.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Holding" else "Edit Holding") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SimpleDropdown("Asset Class", AssetClass.entries, assetClass, { it.label }, { assetClass = it })
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = symbol, onValueChange = { symbol = it }, label = { Text("Symbol / ISIN / Folio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText, onValueChange = { qtyText = it }, label = { Text("Qty / Units") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText, onValueChange = { rateText = it }, label = { Text("Rate %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = avgCostText, onValueChange = { avgCostText = it }, label = { Text("Avg Unit Cost (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = currentValText, onValueChange = { currentValText = it }, label = { Text("Current Value (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (assetClass == AssetClass.FIXED_DEPOSIT || assetClass == AssetClass.PPF || assetClass == AssetClass.GOLD) {
                    OutlinedTextField(value = maturityText, onValueChange = { maturityText = it }, label = { Text("Maturity Date (YYYY-MM-DD, optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) return@Button
                val qty = qtyText.toDoubleOrNull() ?: 1.0
                val avgPaise = (InrFormatter.parseRupeesToPaise(avgCostText) ?: 0L).coerceAtLeast(0L)
                val currPaise = (InrFormatter.parseRupeesToPaise(currentValText) ?: 0L).coerceAtLeast(0L)
                val rate = rateText.toDoubleOrNull() ?: 0.0
                onSave(assetClass, symbol, name, qty, avgPaise, currPaise, maturityText.takeIf { it.isNotBlank() }, rate)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CashflowFormDialog(
    holdingName: String,
    onDismiss: () -> Unit,
    onSave: (flowDate: String, type: CashflowType, amountMagnitudePaise: Long, units: Double, navPaise: Long, note: String) -> Unit
) {
    var flowType by remember { mutableStateOf(CashflowType.SIP) }
    var dateText by remember { mutableStateOf(DateHelper.todayIso()) }
    var amountText by remember { mutableStateOf("") }
    var unitsText by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Cashflow — $holdingName") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (flowType.defaultOutflow) "Outflow (recorded negative for XIRR)" else "Inflow (recorded positive for XIRR)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                SimpleDropdown("Cashflow Type", CashflowType.entries, flowType, { it.label }, { flowType = it })
                OutlinedTextField(value = dateText, onValueChange = { dateText = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = amountText, onValueChange = { amountText = it }, label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = unitsText, onValueChange = { unitsText = it }, label = { Text("Units (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val paise = InrFormatter.parseRupeesToPaise(amountText) ?: return@Button
                if (paise <= 0L || !DateHelper.isValidIsoDate(dateText)) return@Button
                val units = unitsText.toDoubleOrNull() ?: 0.0
                onSave(dateText, flowType, paise, units, 0L, note)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun RuleFormDialog(
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (pattern: String, matchType: RuleMatchType, category: Category, priority: Long) -> Unit
) {
    var pattern by remember { mutableStateOf("") }
    var matchType by remember { mutableStateOf(RuleMatchType.CONTAINS) }
    var selectedCategory by remember(categories) { mutableStateOf(categories.firstOrNull()) }
    var priorityText by remember { mutableStateOf("10") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Tier-1 Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = pattern, onValueChange = { pattern = it }, label = { Text("Pattern / Merchant Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SimpleDropdown("Match Type", RuleMatchType.entries, matchType, { it.label }, { matchType = it })
                SimpleDropdown("Category", categories, selectedCategory, { it.name }, { selectedCategory = it })
                OutlinedTextField(
                    value = priorityText, onValueChange = { priorityText = it.filter { c -> c.isDigit() } },
                    label = { Text("Priority (1 = highest)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val cat = selectedCategory ?: return@Button
                if (pattern.isBlank()) return@Button
                val prio = (priorityText.toLongOrNull() ?: 10L).coerceIn(1L, 1000L)
                onSave(pattern, matchType, cat, prio)
                onDismiss()
            }) { Text("Save Rule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SetupPinDialog(
    initialBio: Boolean,
    canUseBio: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (pin: String, enableBiometric: Boolean) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf(initialBio && canUseBio) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure App Lock") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 4) pin = it.filter { c -> c.isDigit() } },
                    label = { Text("4-Digit PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 4) confirmPin = it.filter { c -> c.isDigit() } },
                    label = { Text("Confirm 4-Digit PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (canUseBio) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Allow Biometric Unlock", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = bio, onCheckedChange = { bio = it })
                    }
                }
                if (!error.isNullOrBlank()) {
                    Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(2.dp))
                    Text(
                        "Stored as a salted SHA-256 hash, never plaintext.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    pin.length != 4 -> error = "PIN must be 4 digits."
                    pin != confirmPin -> error = "PINs do not match."
                    else -> {
                        onConfirm(pin, bio)
                        onDismiss()
                    }
                }
            }) { Text("Enable Lock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
