package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.example.data.model.DefaultIncomeTypes
import com.example.data.model.DefaultSubscriptionCategories
import com.example.data.model.IncomeFrequency
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.SubscriptionFrequency
import com.example.data.model.SubscriptionItem
import com.example.data.model.SubscriptionStatus
import com.example.ui.theme.WealthTheme

private fun paiseToPlainText(paise: Long): String {
    val r = paise / 100.0
    return if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
}

@Composable
fun LoanFormDialog(
    existing: LoanItem?,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (
        loanName: String,
        lender: String,
        principalPaise: Long,
        interestRatePct: Double,
        emiAmountPaise: Long,
        tenureMonths: Long,
        paidPaise: Long,
        paidInstallments: Long,
        nextDueDate: String,
        autoRemind3Days: Boolean,
        linkedAccountId: String?,
        note: String
    ) -> Unit
) {
    var loanName by remember { mutableStateOf(existing?.loanName.orEmpty()) }
    var lender by remember { mutableStateOf(existing?.lender.orEmpty()) }
    var principalText by remember { mutableStateOf(existing?.let { paiseToPlainText(it.principalPaise) }.orEmpty()) }
    var rateText by remember { mutableStateOf(existing?.let { (it.interestRateBps / 100.0).toString() }.orEmpty()) }
    var emiText by remember { mutableStateOf(existing?.let { paiseToPlainText(it.emiAmountPaise) }.orEmpty()) }
    var tenureText by remember { mutableStateOf(existing?.tenureMonths?.toString() ?: "60") }
    var paidText by remember { mutableStateOf(existing?.let { paiseToPlainText(it.paidPaise) } ?: "0") }
    var paidInstText by remember { mutableStateOf(existing?.paidInstallments?.toString() ?: "0") }
    var nextDueDate by remember { mutableStateOf(existing?.nextDueDate ?: DateHelper.addDaysIso(DateHelper.todayIso(), 10)) }
    var autoRemind by remember { mutableStateOf(existing?.autoRemind3Days ?: true) }
    var selectedAccount by remember(accounts) {
        mutableStateOf(accounts.firstOrNull { it.id == existing?.linkedAccountId })
    }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Loan / EMI" else "Edit Loan / EMI") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = loanName,
                    onValueChange = { loanName = it; error = null },
                    label = { Text("Loan name *") },
                    placeholder = { Text("e.g., Home Loan, Car Loan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("loan_name_input")
                )
                OutlinedTextField(
                    value = lender,
                    onValueChange = { lender = it; error = null },
                    label = { Text("Lender / Bank *") },
                    placeholder = { Text("e.g., HDFC Bank, SBI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = principalText,
                        onValueChange = { principalText = it; error = null },
                        label = { Text("Principal ₹ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text("Rate % p.a.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emiText,
                        onValueChange = { emiText = it; error = null },
                        label = { Text("EMI Amount ₹ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tenureText,
                        onValueChange = { tenureText = it.filter(Char::isDigit) },
                        label = { Text("Tenure (mo)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it },
                        label = { Text("Paid so far ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paidInstText,
                        onValueChange = { paidInstText = it.filter(Char::isDigit) },
                        label = { Text("EMIs Paid") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = nextDueDate,
                    onValueChange = { nextDueDate = it.trim(); error = null },
                    label = { Text("Next due date (YYYY-MM-DD) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    SimpleDropdown(
                        label = "Auto-debit account (optional)",
                        items = accounts,
                        selected = selectedAccount,
                        itemLabel = { it.name },
                        onSelect = { selectedAccount = it }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Remind 3 days before due", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoRemind, onCheckedChange = { autoRemind = it })
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.negative)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val principal = InrFormatter.parseRupeesToPaise(principalText)
                    val emi = InrFormatter.parseRupeesToPaise(emiText)
                    val paid = InrFormatter.parseRupeesToPaise(paidText) ?: 0L
                    val tenure = tenureText.toLongOrNull() ?: 0L
                    val paidInst = paidInstText.toLongOrNull() ?: 0L
                    val rate = rateText.toDoubleOrNull() ?: 0.0
                    when {
                        loanName.isBlank() || lender.isBlank() -> error = "Enter loan name and lender."
                        principal == null || principal <= 0L -> error = "Enter a valid principal > ₹0."
                        emi == null || emi <= 0L -> error = "Enter a valid EMI amount > ₹0."
                        tenure !in 1L..600L -> error = "Tenure must be between 1 and 600 months."
                        !DateHelper.isValidIsoDate(nextDueDate) -> error = "Use YYYY-MM-DD for due date."
                        else -> {
                            onSave(
                                loanName.trim(), lender.trim(), principal, rate.coerceIn(0.0, 100.0),
                                emi, tenure, paid.coerceAtLeast(0L), paidInst.coerceIn(0L, tenure),
                                nextDueDate, autoRemind, selectedAccount?.id, note.trim()
                            )
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("loan_save_button")
            ) {
                Text(if (existing == null) "Save" else "Update")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun IncomeSourceFormDialog(
    existing: IncomeSource?,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (
        sourceName: String,
        sourceType: String,
        amountPaise: Long,
        frequency: IncomeFrequency,
        account: Account?,
        nextDate: String?,
        notes: String
    ) -> Unit
) {
    var sourceName by remember { mutableStateOf(existing?.sourceName.orEmpty()) }
    var sourceType by remember { mutableStateOf(existing?.sourceType ?: "Salary") }
    var amountText by remember { mutableStateOf(existing?.let { paiseToPlainText(it.amountPaise) }.orEmpty()) }
    var frequency by remember { mutableStateOf(existing?.frequencyEnum ?: IncomeFrequency.MONTHLY) }
    var selectedAccount by remember(accounts) {
        mutableStateOf(accounts.firstOrNull { it.id == existing?.accountId })
    }
    var nextDate by remember { mutableStateOf(existing?.nextDate.orEmpty()) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Income Source" else "Edit Income Source") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = sourceName,
                    onValueChange = { sourceName = it; error = null },
                    label = { Text("Source name *") },
                    placeholder = { Text("e.g., Acme Salary, Shop Rent") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("income_name_input")
                )
                Text("Type", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DefaultIncomeTypes.forEach { preset ->
                        FilterChip(
                            selected = sourceType.equals(preset, ignoreCase = true),
                            onClick = { sourceType = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sourceType,
                    onValueChange = { sourceType = it.take(40) },
                    label = { Text("Custom type label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("Amount (INR ₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Frequency", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IncomeFrequency.entries.forEach { f ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            label = { Text(f.label) }
                        )
                    }
                }
                if (accounts.isNotEmpty()) {
                    SimpleDropdown(
                        label = "Deposit account (optional)",
                        items = accounts,
                        selected = selectedAccount,
                        itemLabel = { it.name },
                        onSelect = { selectedAccount = it }
                    )
                }
                OutlinedTextField(
                    value = nextDate,
                    onValueChange = { nextDate = it.trim(); error = null },
                    label = { Text("Next expected date (optional)") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(200) },
                    label = { Text("Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.negative)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = InrFormatter.parseRupeesToPaise(amountText)
                    val cleanNext = nextDate.trim().takeIf { it.isNotEmpty() }
                    when {
                        sourceName.isBlank() -> error = "Enter a source name."
                        amt == null || amt <= 0L -> error = "Enter an amount > ₹0."
                        cleanNext != null && !DateHelper.isValidIsoDate(cleanNext) -> error = "Use YYYY-MM-DD for next date."
                        else -> {
                            onSave(sourceName.trim(), sourceType.trim().ifBlank { "Other" }, amt, frequency, selectedAccount, cleanNext, notes.trim())
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("income_save_button")
            ) {
                Text(if (existing == null) "Save" else "Update")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SubscriptionFormDialog(
    existing: SubscriptionItem?,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (
        serviceName: String,
        category: String,
        amountPaise: Long,
        billingDate: String,
        renewalDate: String,
        frequency: SubscriptionFrequency,
        account: Account?,
        status: SubscriptionStatus,
        autoRemind3Days: Boolean,
        notes: String
    ) -> Unit
) {
    var serviceName by remember { mutableStateOf(existing?.serviceName.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: "Streaming") }
    var amountText by remember { mutableStateOf(existing?.let { paiseToPlainText(it.amountPaise) }.orEmpty()) }
    var billingDate by remember { mutableStateOf(existing?.billingDate ?: DateHelper.todayIso()) }
    var renewalDate by remember { mutableStateOf(existing?.renewalDate ?: DateHelper.addDaysIso(DateHelper.todayIso(), 28)) }
    var frequency by remember { mutableStateOf(existing?.frequencyEnum ?: SubscriptionFrequency.MONTHLY) }
    var status by remember { mutableStateOf(existing?.statusEnum ?: SubscriptionStatus.ACTIVE) }
    var selectedAccount by remember(accounts) {
        mutableStateOf(accounts.firstOrNull { it.id == existing?.accountId })
    }
    var autoRemind by remember { mutableStateOf(existing?.autoRemind3Days ?: true) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Subscription / Recharge" else "Edit Subscription") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = serviceName,
                    onValueChange = { serviceName = it; error = null },
                    label = { Text("Service name *") },
                    placeholder = { Text("e.g., Jio Prepaid, Netflix") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sub_name_input")
                )
                Text("Category", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DefaultSubscriptionCategories.forEach { cat ->
                        FilterChip(
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("Amount (INR ₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = billingDate,
                        onValueChange = { billingDate = it.trim(); error = null },
                        label = { Text("Billing / Recharge") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = renewalDate,
                        onValueChange = { renewalDate = it.trim(); error = null },
                        label = { Text("Renewal / Expiry") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Frequency", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SubscriptionFrequency.entries.forEach { f ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            label = { Text(f.label) }
                        )
                    }
                }
                Text("Status", style = MaterialTheme.typography.labelMedium, color = WealthTheme.colors.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SubscriptionStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                if (accounts.isNotEmpty()) {
                    SimpleDropdown(
                        label = "Payment account (optional)",
                        items = accounts,
                        selected = selectedAccount,
                        itemLabel = { it.name },
                        onSelect = { selectedAccount = it }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Remind 3 days before renewal", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoRemind, onCheckedChange = { autoRemind = it })
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(200) },
                    label = { Text("Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.negative)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = InrFormatter.parseRupeesToPaise(amountText)
                    when {
                        serviceName.isBlank() -> error = "Enter a service name."
                        amt == null || amt <= 0L -> error = "Enter an amount > ₹0."
                        !DateHelper.isValidIsoDate(billingDate) -> error = "Billing date must be YYYY-MM-DD."
                        !DateHelper.isValidIsoDate(renewalDate) -> error = "Renewal/expiry date must be YYYY-MM-DD."
                        else -> {
                            onSave(
                                serviceName.trim(), category.trim().ifBlank { "Other" }, amt,
                                billingDate, renewalDate, frequency, selectedAccount, status, autoRemind, notes.trim()
                            )
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("sub_save_button")
            ) {
                Text(if (existing == null) "Save" else "Update")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun RecordCommitmentPaymentDialog(
    title: String,
    subtitle: String,
    defaultAmountPaise: Long,
    defaultAccountId: String?,
    accounts: List<Account>,
    isIncome: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (amountPaise: Long, paymentDate: String, account: Account?, note: String) -> Unit
) {
    var amountText by remember { mutableStateOf(paiseToPlainText(defaultAmountPaise)) }
    var paymentDate by remember { mutableStateOf(DateHelper.todayIso()) }
    var note by remember { mutableStateOf("") }
    var syncLedger by remember { mutableStateOf(accounts.isNotEmpty() && defaultAccountId != null) }
    var selectedAccount by remember(accounts) {
        mutableStateOf(accounts.firstOrNull { it.id == defaultAccountId } ?: accounts.firstOrNull())
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isIncome) "Record Income Received" else "Mark Paid") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("Amount (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cp_amount_input")
                )
                OutlinedTextField(
                    value = paymentDate,
                    onValueChange = { paymentDate = it.trim(); error = null },
                    label = { Text("Payment date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sync to Account & Ledger", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (isIncome) "Credits account as Income" else "Debits account as Expense",
                                style = MaterialTheme.typography.bodySmall,
                                color = WealthTheme.colors.textSecondary
                            )
                        }
                        Switch(checked = syncLedger, onCheckedChange = { syncLedger = it })
                    }
                    if (syncLedger) {
                        SimpleDropdown(
                            label = "Account",
                            items = accounts,
                            selected = selectedAccount,
                            itemLabel = { "${it.name} (${InrFormatter.formatPaise(it.balancePaise)})" },
                            onSelect = { selectedAccount = it }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.negative)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = InrFormatter.parseRupeesToPaise(amountText)
                    when {
                        amt == null || amt <= 0L -> error = "Enter an amount > ₹0."
                        !DateHelper.isValidIsoDate(paymentDate) -> error = "Use YYYY-MM-DD format."
                        else -> {
                            onConfirm(amt, paymentDate, if (syncLedger) selectedAccount else null, note.trim())
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("cp_confirm_button")
            ) {
                Text("Confirm")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
