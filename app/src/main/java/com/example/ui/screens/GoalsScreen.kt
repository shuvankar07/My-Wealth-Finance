
package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.data.model.Account
import com.example.data.model.FinancialGoal
import com.example.ui.viewmodel.WealthUiSnapshot
import com.example.ui.viewmodel.WealthViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private fun goalMoney(paise: Long): String =
    "₹" + String.format(Locale("en", "IN"), "%,.2f", paise / 100.0)

private fun parseGoalAmount(value: String): Long? =
    runCatching {
        value.trim().toBigDecimal()
            .movePointRight(2).longValueExact()
    }.getOrNull()?.takeIf { it > 0 }

private fun goalDateFormat() =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
    }

@Composable
fun GoalsScreen(
    snapshot: WealthUiSnapshot,
    vm: WealthViewModel,
    onBack: () -> Unit
) {
    var showForm by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<FinancialGoal?>(null) }
    var transferGoal by remember { mutableStateOf<FinancialGoal?>(null) }
    var isDeposit by remember { mutableStateOf(true) }
    var deletingGoal by remember { mutableStateOf<FinancialGoal?>(null) }

    val goals = snapshot.goals
    val accounts = snapshot.accounts.filter { !it.liability }

    fun money(value: Long): String =
        if (snapshot.hideAmounts) "••••" else goalMoney(value)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TextButton(onClick = onBack) {
                Text("‹ Back")
            }

            Text(
                "Financial Goals",
                style = MaterialTheme.typography.headlineMedium
            )

            Text("Plan your future, one goal at a time.")
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Total Goal Savings")

                    Text(
                        money(goals.sumOf { it.savedAmountPaise }),
                        style = MaterialTheme.typography.headlineMedium
                    )

                    Text(
                        "Total Target: " +
                            money(goals.sumOf { it.targetAmountPaise })
                    )

                    Text("Active Goals: ${goals.count {
                        it.savedAmountPaise < it.targetAmountPaise
                    }}")
                }
            }
        }

        item {
            Button(
                onClick = {
                    editingGoal = null
                    showForm = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ Create New Goal")
            }
        }

        if (goals.isEmpty()) {
            item {
                Text("No financial goals yet. Create your first goal.")
            }
        }

        items(goals, key = { it.id }) { goal ->

            val progress = if (goal.targetAmountPaise > 0)
                (goal.savedAmountPaise.toDouble() /
                    goal.targetAmountPaise).coerceIn(0.0, 1.0)
            else 0.0

            val remaining = (
                goal.targetAmountPaise - goal.savedAmountPaise
            ).coerceAtLeast(0L)

            val monthsLeft = goal.targetDateMillis?.let {
                ceil(
                    (it - System.currentTimeMillis()) /
                        (30.4375 * 86400000.0)
                ).toLong().coerceAtLeast(1L)
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        goal.name,
                        style = MaterialTheme.typography.titleLarge
                    )

                    LinearProgressIndicator(
                        progress = progress.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("${(progress * 100).toInt()}% Achieved")

                    Text("Target: ${money(goal.targetAmountPaise)}")
                    Text("Saved: ${money(goal.savedAmountPaise)}")
                    Text("Remaining: ${money(remaining)}")

                    goal.targetDateMillis?.let {
                        Text(
                            "Target Date: " +
                                goalDateFormat().format(Date(it))
                        )

                        if (remaining > 0 &&
                            it <= System.currentTimeMillis()
                        ) {
                            Text("Target date reached")
                        } else {
                            monthsLeft?.let { months ->
                                Text(
                                    "Monthly Required: " +
                                        money(
                                            ceil(
                                                remaining.toDouble() / months
                                            ).toLong()
                                        )
                                )
                            }
                        }
                    }

                    Text(
                        if (goal.includeInNetWorth)
                            "Included in Net Worth"
                        else
                            "Excluded from Net Worth"
                    )

                    if (goal.reminderEnabled) {
                        Text("Reminder preference enabled")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = accounts.isNotEmpty(),
                            onClick = {
                                isDeposit = true
                                transferGoal = goal
                            }
                        ) {
                            Text("Add Money")
                        }

                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            enabled = goal.savedAmountPaise > 0 &&
                                accounts.isNotEmpty(),
                            onClick = {
                                isDeposit = false
                                transferGoal = goal
                            }
                        ) {
                            Text("Withdraw")
                        }
                    }

                    Row {
                        TextButton(onClick = {
                            editingGoal = goal
                            showForm = true
                        }) {
                            Text("Edit")
                        }

                        TextButton(onClick = {
                            deletingGoal = goal
                        }) {
                            Text(
                                "Delete",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showForm) {
        GoalEditorDialog(
            existing = editingGoal,
            onDismiss = { showForm = false },
            onSave = { name, target, date, include, reminder ->
                val existing = editingGoal

                if (existing == null) {
                    vm.createGoal(
                        name, target, date, include, reminder
                    )
                } else {
                    vm.updateGoal(
                        existing.id,
                        name, target, date, include, reminder
                    )
                }

                showForm = false
            }
        )
    }

    transferGoal?.let { goal ->
        GoalMoneyDialog(
            goal = goal,
            accounts = accounts,
            isDeposit = isDeposit,
            hideAmounts = snapshot.hideAmounts,
            onDismiss = { transferGoal = null },
            onConfirm = { accountId, amount, note ->
                if (isDeposit) {
                    vm.depositToGoal(
                        goal.id, accountId, amount, note
                    )
                } else {
                    vm.withdrawFromGoal(
                        goal.id, accountId, amount, note
                    )
                }

                transferGoal = null
            }
        )
    }

    deletingGoal?.let { goal ->
        AlertDialog(
            onDismissRequest = { deletingGoal = null },
            title = { Text("Delete Goal?") },
            text = {
                Text(
                    "Only goals with no savings and no transfer " +
                        "history can be deleted."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteGoal(goal.id)
                    deletingGoal = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingGoal = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun GoalEditorDialog(
    existing: FinancialGoal?,
    onDismiss: () -> Unit,
    onSave: (String, Long, Long?, Boolean, Boolean) -> Unit
) {
    var name by remember {
        mutableStateOf(existing?.name.orEmpty())
    }

    var amount by remember {
        mutableStateOf(
            existing?.let {
                java.math.BigDecimal.valueOf(
                    it.targetAmountPaise, 2
                ).toPlainString()
            }.orEmpty()
        )
    }

    var date by remember {
        mutableStateOf(
            existing?.targetDateMillis?.let {
                goalDateFormat().format(Date(it))
            }.orEmpty()
        )
    }

    var include by remember {
        mutableStateOf(existing?.includeInNetWorth ?: true)
    }

    var reminder by remember {
        mutableStateOf(existing?.reminderEnabled ?: false)
    }

    val parsedAmount = parseGoalAmount(amount)

    val parsedDate = if (date.isBlank()) null else
        runCatching {
            val clean = date.trim()
            require(clean.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
            val format = goalDateFormat()
            val result = requireNotNull(format.parse(clean))
            require(format.format(result) == clean)
            result.time
        }.getOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "Create Goal" else "Edit Goal")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Goal Name") },
                    singleLine = true
                )

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Target Amount (₹)") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    ),
                    singleLine = true
                )

                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Target Date (YYYY-MM-DD)") },
                    singleLine = true
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = include,
                        onCheckedChange = { include = it }
                    )
                    Text("Include in Net Worth")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = reminder,
                        onCheckedChange = { reminder = it }
                    )
                    Text("Enable Reminder")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() &&
                    parsedAmount != null &&
                    (date.isBlank() || parsedDate != null),
                onClick = {
                    parsedAmount?.let {
                        onSave(name.trim(), it, parsedDate, include, reminder)
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun GoalMoneyDialog(
    goal: FinancialGoal,
    accounts: List<Account>,
    isDeposit: Boolean,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, Long, String) -> Unit
) {
    var accountId by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }

    val selectedAccount = accounts.firstOrNull {
        it.id == accountId
    }

    val parsedAmount = parseGoalAmount(amount)

    val validAmount = parsedAmount != null &&
        selectedAccount != null &&
        if (isDeposit)
            parsedAmount <= selectedAccount.balancePaise
        else
            parsedAmount <= goal.savedAmountPaise

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isDeposit) "Add Money" else "Withdraw Money")
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(goal.name)

                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedAccount?.name ?: "Select Account")
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        accounts.forEach { account ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        account.name + " • " +
                                            if (hideAmounts) "••••"
                                            else goalMoney(account.balancePaise)
                                    )
                                },
                                onClick = {
                                    accountId = account.id
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    ),
                    singleLine = true
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (Optional)") }
                )

                Text(
                    "Internal transfer only. No actual bank " +
                        "transaction will take place.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                enabled = validAmount,
                onClick = {
                    parsedAmount?.let {
                        onConfirm(accountId, it, note)
                    }
                }
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
