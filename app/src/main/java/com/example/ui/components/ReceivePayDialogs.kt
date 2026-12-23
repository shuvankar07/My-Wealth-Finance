package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateHelper
import com.example.core.InrFormatter
import com.example.data.model.Account
import com.example.data.model.CounterpartyEntry
import com.example.data.model.EntryDirection
import com.example.ui.theme.WealthTheme

private fun queryDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Receipt"
    } catch (_: Exception) {
        uri.lastPathSegment?.substringAfterLast('/') ?: "Receipt"
    }
}

private fun takeReadPermissionSafely(context: Context, uri: Uri) {
    try {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    } catch (_: SecurityException) {
        // Provider does not support persistable permissions; transient read grant remains valid.
    } catch (_: IllegalArgumentException) {
        // Ignore unsupported URI schemes.
    }
}

@Composable
fun CounterpartyEntryDialog(
    existing: CounterpartyEntry?,
    onDismiss: () -> Unit,
    onSave: (
        direction: EntryDirection,
        personName: String,
        mobileNumber: String?,
        txnDate: String,
        amountPaise: Long,
        purpose: String,
        expectedDueDate: String,
        customReminderDate: String?,
        autoRemind3Days: Boolean,
        autoRemindOnDue: Boolean,
        receiptUri: String?,
        receiptName: String?
    ) -> Unit
) {
    val context = LocalContext.current
    var direction by remember { mutableStateOf(existing?.directionEnum ?: EntryDirection.RECEIVABLE) }
    var personName by remember { mutableStateOf(existing?.personName.orEmpty()) }
    var mobileNumber by remember { mutableStateOf(existing?.mobileNumber.orEmpty()) }
    var amountText by remember {
        mutableStateOf(
            existing?.let {
                val r = it.amountPaise / 100.0
                if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
            }.orEmpty()
        )
    }
    var purpose by remember { mutableStateOf(existing?.purpose.orEmpty()) }
    var txnDate by remember { mutableStateOf(existing?.txnDate ?: DateHelper.todayIso()) }
    var dueDate by remember {
        mutableStateOf(existing?.expectedDueDate ?: DateHelper.addDaysIso(DateHelper.todayIso(), 7))
    }
    var customReminderDate by remember { mutableStateOf(existing?.customReminderDate.orEmpty()) }
    var autoRemind3Days by remember { mutableStateOf(existing?.autoRemind3Days ?: true) }
    var autoRemindOnDue by remember { mutableStateOf(existing?.autoRemindOnDue ?: true) }
    var receiptUri by remember { mutableStateOf(existing?.receiptUri) }
    var receiptName by remember { mutableStateOf(existing?.receiptName) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            takeReadPermissionSafely(context, uri)
            receiptUri = uri.toString()
            receiptName = queryDisplayName(context, uri).take(140)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) "Add Receivable / Payable" else "Edit Entry",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EntryDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = direction == dir,
                            onClick = { direction = dir },
                            label = {
                                Text(
                                    if (dir == EntryDirection.RECEIVABLE) "To Receive" else "To Pay",
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entry_dir_${dir.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it; validationError = null },
                    label = { Text("Person's name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("entry_person_input")
                )

                OutlinedTextField(
                    value = mobileNumber,
                    onValueChange = { mobileNumber = it.take(20) },
                    label = { Text("Mobile number (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; validationError = null },
                    label = { Text("Amount (INR ₹) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("entry_amount_input")
                )

                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it.take(180) },
                    label = { Text("Purpose / description") },
                    placeholder = { Text("e.g., Electricity Bill") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("entry_purpose_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = txnDate,
                        onValueChange = { txnDate = it.trim(); validationError = null },
                        label = { Text("Txn Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it.trim(); validationError = null },
                        label = { Text("Due Date *") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("entry_due_date_input")
                    )
                }

                OutlinedTextField(
                    value = customReminderDate,
                    onValueChange = { customReminderDate = it.trim(); validationError = null },
                    label = { Text("Custom reminder date (optional)") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Remind 3 days before due", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoRemind3Days, onCheckedChange = { autoRemind3Days = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Remind on due date", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoRemindOnDue, onCheckedChange = { autoRemindOnDue = it })
                }

                // Supporting document / receipt via zero-permission SAF OpenDocument
                OutlinedButton(
                    onClick = { documentPicker.launch(arrayOf("image/*", "application/pdf")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("entry_attach_receipt_button")
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (receiptName.isNullOrBlank()) "Attach Receipt / Document"
                        else "Replace Receipt",
                        maxLines = 1
                    )
                }
                if (!receiptName.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = receiptName.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { receiptUri = null; receiptName = null }
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove receipt",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = WealthTheme.colors.negative
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountPaise = InrFormatter.parseRupeesToPaise(amountText)
                    val trimmedCustom = customReminderDate.trim().takeIf { it.isNotEmpty() }
                    when {
                        personName.isBlank() -> validationError = "Enter the person's name."
                        amountPaise == null || amountPaise <= 0L -> validationError = "Enter an amount greater than ₹0."
                        existing != null && amountPaise < existing.settledPaise ->
                            validationError = "Amount cannot be less than already settled (${InrFormatter.formatPaise(existing.settledPaise)})."
                        !DateHelper.isValidIsoDate(txnDate) -> validationError = "Transaction date must be YYYY-MM-DD."
                        !DateHelper.isValidIsoDate(dueDate) -> validationError = "Expected due date must be YYYY-MM-DD."
                        trimmedCustom != null && !DateHelper.isValidIsoDate(trimmedCustom) ->
                            validationError = "Custom reminder date must be YYYY-MM-DD."
                        else -> {
                            onSave(
                                direction,
                                personName.trim(),
                                mobileNumber.trim().takeIf { it.isNotBlank() },
                                txnDate,
                                amountPaise,
                                purpose.trim(),
                                dueDate,
                                trimmedCustom,
                                autoRemind3Days,
                                autoRemindOnDue,
                                receiptUri,
                                receiptName
                            )
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("entry_save_button")
            ) {
                Text(if (existing == null) "Save" else "Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SettlePaymentDialog(
    entry: CounterpartyEntry,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onConfirm: (
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String,
        receiptUri: String?,
        receiptName: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val remaining = entry.remainingPaise
    var isFullSettlement by remember { mutableStateOf(false) }
    var amountText by remember {
        mutableStateOf(
            if (remaining > 0L) {
                val r = remaining / 100.0
                if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
            } else ""
        )
    }
    var paymentDate by remember { mutableStateOf(DateHelper.todayIso()) }
    var note by remember { mutableStateOf("") }
    var syncLedger by remember { mutableStateOf(accounts.isNotEmpty()) }
    var selectedAccount by remember(accounts) { mutableStateOf(accounts.firstOrNull()) }
    var receiptUri by remember { mutableStateOf<String?>(null) }
    var receiptName by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            takeReadPermissionSafely(context, uri)
            receiptUri = uri.toString()
            receiptName = queryDisplayName(context, uri).take(140)
        }
    }

    val enteredPaise = if (isFullSettlement) remaining else (InrFormatter.parseRupeesToPaise(amountText) ?: 0L)
    val projectedRemaining = (remaining - enteredPaise).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (entry.isReceivable) "Record Collection" else "Record Payment",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(entry.personName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            entry.purpose.ifBlank { entry.directionEnum.label },
                            style = MaterialTheme.typography.bodySmall,
                            color = WealthTheme.colors.textSecondary
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Outstanding", style = MaterialTheme.typography.labelMedium)
                            Text(
                                InrFormatter.formatPaise(remaining),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (entry.isReceivable) WealthTheme.colors.positive else WealthTheme.colors.negative
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isFullSettlement,
                        onClick = { isFullSettlement = false },
                        label = { Text("Partial") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settle_mode_partial")
                    )
                    FilterChip(
                        selected = isFullSettlement,
                        onClick = {
                            isFullSettlement = true
                            val r = remaining / 100.0
                            amountText = if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
                            validationError = null
                        },
                        label = { Text("Full (${InrFormatter.formatPaise(remaining)})", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settle_mode_full")
                    )
                }

                if (!isFullSettlement) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; validationError = null },
                        label = { Text("Amount (INR ₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settle_amount_input")
                    )
                }

                Text(
                    text = "Remaining after payment: ${InrFormatter.formatPaise(projectedRemaining)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (projectedRemaining == 0L) WealthTheme.colors.positive else WealthTheme.colors.textSecondary
                )

                OutlinedTextField(
                    value = paymentDate,
                    onValueChange = { paymentDate = it.trim(); validationError = null },
                    label = { Text("Payment date") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("e.g., UPI reference or cash") },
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
                            Text("Post to Account & Ledger", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Updates balance as Settlement transfer (no income/expense double-count)",
                                style = MaterialTheme.typography.bodySmall,
                                color = WealthTheme.colors.textSecondary
                            )
                        }
                        Switch(checked = syncLedger, onCheckedChange = { syncLedger = it })
                    }
                    if (syncLedger) {
                        SimpleDropdown(
                            label = if (entry.isReceivable) "Deposit into account" else "Pay from account",
                            items = accounts,
                            selected = selectedAccount,
                            itemLabel = { "${it.name} (${InrFormatter.formatPaise(it.balancePaise)})" },
                            onSelect = { selectedAccount = it }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { documentPicker.launch(arrayOf("image/*", "application/pdf")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(receiptName ?: "Attach Proof / Receipt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.negative)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = if (isFullSettlement) remaining else InrFormatter.parseRupeesToPaise(amountText)
                    when {
                        amt == null || amt <= 0L -> validationError = "Enter an amount greater than ₹0."
                        amt > remaining -> validationError = "Amount cannot exceed ${InrFormatter.formatPaise(remaining)}."
                        !DateHelper.isValidIsoDate(paymentDate) -> validationError = "Use YYYY-MM-DD format."
                        else -> {
                            onConfirm(
                                amt,
                                paymentDate,
                                if (syncLedger) selectedAccount else null,
                                note.trim(),
                                receiptUri,
                                receiptName
                            )
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("settle_confirm_button")
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
