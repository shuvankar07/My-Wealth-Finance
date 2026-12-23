package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.InrFormatter
import com.example.data.model.Account
import com.example.data.model.Category
import com.example.domain.CategorizationTier
import com.example.domain.DuplicateFlag
import com.example.domain.StagingAction
import com.example.domain.StatementParser
import com.example.ui.components.SimpleDropdown
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.ImportPipelineStatus
import com.example.ui.viewmodel.ImportUiState
import com.example.ui.viewmodel.WealthUiSnapshot

@Composable
fun ImportScreen(
    snapshot: WealthUiSnapshot,
    importState: ImportUiState,
    onBack: (() -> Unit)? = null,
    onParseFile: (fileName: String, bytes: ByteArray, account: Account) -> Unit,
    onRerunRules: () -> Unit,
    onToggleRowAction: (String) -> Unit,
    onOverrideCategory: (String, Category) -> Unit,
    onCommitImport: (Account) -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    var selectedAccount by remember(snapshot.accounts) {
        mutableStateOf(
            snapshot.accounts.firstOrNull { it.id == importState.accountId }
                ?: snapshot.accounts.firstOrNull()
        )
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val acc = selectedAccount ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            var fileName = "statement.csv"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIdx) ?: fileName
                }
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                onParseFile(fileName, bytes, acc)
            }
        }
    }

    val importCount = importState.stagingRows.count { it.action == StagingAction.IMPORT }
    val skipCount = importState.stagingRows.size - importCount
    val reviewCount = importState.stagingRows.count { it.needsReview }
    val dupCount = importState.stagingRows.count { it.duplicateFlag != DuplicateFlag.NONE }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
                Column {
                    Text("Statement Import", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "UTF-8/Windows-1252 CSV/TSV • On-device rules & regex • Dedup guard",
                        style = MaterialTheme.typography.bodySmall,
                        color = WealthTheme.colors.textSecondary
                    )
                }
            }
        }

        // Upload card
        item {
            WealthCard {
                if (snapshot.accounts.isEmpty()) {
                    Text(
                        "Create at least one bank account in More → Accounts before importing a statement.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WealthTheme.colors.negative
                    )
                } else {
                    SimpleDropdown(
                        label = "Target Account",
                        items = snapshot.accounts,
                        selected = selectedAccount,
                        itemLabel = { it.name },
                        onSelect = { selectedAccount = it }
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                filePicker.launch(arrayOf("text/csv", "text/tab-separated-values", "text/comma-separated-values", "text/plain", "*/*"))
                            },
                            enabled = selectedAccount != null && importState.status != ImportPipelineStatus.PARSING,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("import_pick_file_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Choose CSV/TSV")
                        }
                        OutlinedButton(
                            onClick = {
                                val acc = selectedAccount ?: return@OutlinedButton
                                onParseFile("hdfc_sample_dec2026.csv", StatementParser.sampleHdfcCsvBytes(), acc)
                            },
                            enabled = selectedAccount != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("import_sample_button")
                        ) {
                            Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sample")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "100% offline: parses CSV/TSV statements up to 15 MB locally on your device using your Tier-1 rules and built-in Indian merchant patterns.",
                        style = MaterialTheme.typography.labelSmall,
                        color = WealthTheme.colors.textSecondary
                    )
                }
            }
        }

        // Pipeline Status banner
        if (importState.status != ImportPipelineStatus.IDLE) {
            item {
                WealthCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (importState.status == ImportPipelineStatus.PARSING || importState.status == ImportPipelineStatus.CATEGORIZING) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(importState.fileName.ifBlank { "Statement" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        StatusPill(
                            text = importState.status.label.uppercase(),
                            containerColor = when (importState.status) {
                                ImportPipelineStatus.COMMITTED -> WealthTheme.colors.positiveContainer
                                ImportPipelineStatus.FAILED -> WealthTheme.colors.negativeContainer
                                else -> WealthTheme.colors.goldContainer
                            },
                            contentColor = when (importState.status) {
                                ImportPipelineStatus.COMMITTED -> WealthTheme.colors.positive
                                ImportPipelineStatus.FAILED -> WealthTheme.colors.negative
                                else -> WealthTheme.colors.onGoldContainer
                            }
                        )
                    }
                    importState.message?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                    }
                    importState.error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.negative)
                    }
                    if (importState.stagingRows.isNotEmpty() && importState.status == ImportPipelineStatus.STAGED) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("$importCount Import", WealthTheme.colors.positiveContainer, WealthTheme.colors.positive)
                            StatusPill("$skipCount Skip", MaterialTheme.colorScheme.surface, WealthTheme.colors.textSecondary)
                            if (dupCount > 0) StatusPill("$dupCount Dup", WealthTheme.colors.negativeContainer, WealthTheme.colors.negative)
                            if (reviewCount > 0) StatusPill("$reviewCount Review", WealthTheme.colors.warningContainer, WealthTheme.colors.warning)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (reviewCount > 0) {
                                OutlinedButton(
                                    onClick = onRerunRules,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("import_rerun_rules_button")
                                ) {
                                    Icon(Icons.Rounded.Rule, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Re-run Rules")
                                }
                            }
                            Button(
                                onClick = { selectedAccount?.let(onCommitImport) },
                                enabled = importCount > 0 && selectedAccount != null,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("import_commit_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Commit ($importCount)")
                            }
                        }
                    }
                    if (importState.status == ImportPipelineStatus.COMMITTED || importState.status == ImportPipelineStatus.FAILED) {
                        TextButton(onClick = onClear) { Text("Reset Importer") }
                    }
                }
            }
        }

        // Staging Preview Rows
        if (importState.stagingRows.isNotEmpty() && importState.status != ImportPipelineStatus.COMMITTED) {
            items(importState.stagingRows, key = { it.rowId }) { row ->
                var catMenuExpanded by remember { mutableStateOf(false) }
                WealthCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.merchantName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${row.txDate} • ${row.rawNarration}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WealthTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!row.utrRrn.isNullOrBlank()) {
                                Text(
                                    "UTR ${row.utrRrn}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = WealthTheme.colors.textSecondary
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            InrFormatter.formatPaise(row.amountPaise, snapshot.hideAmounts, signed = true),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (row.amountPaise >= 0) WealthTheme.colors.positive else WealthTheme.colors.negative
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { catMenuExpanded = true }
                            ) {
                                Text(
                                    "${row.categoryName} ▾",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            DropdownMenu(expanded = catMenuExpanded, onDismissRequest = { catMenuExpanded = false }) {
                                snapshot.categories.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text(c.name) },
                                        onClick = {
                                            onOverrideCategory(row.rowId, c)
                                            catMenuExpanded = false
                                        }
                                    )
                                }
                            }
                            StatusPill(
                                text = "${row.tier.label} ${(row.confidence * 100).toInt()}%",
                                containerColor = when {
                                    row.needsReview -> WealthTheme.colors.warningContainer
                                    row.tier == CategorizationTier.TIER_3_AI -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = when {
                                    row.needsReview -> WealthTheme.colors.warning
                                    row.tier == CategorizationTier.TIER_3_AI -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                            if (row.duplicateFlag != DuplicateFlag.NONE) {
                                StatusPill(row.duplicateFlag.label, WealthTheme.colors.negativeContainer, WealthTheme.colors.negative)
                            }
                        }
                        FilterChip(
                            selected = row.action == StagingAction.IMPORT,
                            onClick = { onToggleRowAction(row.rowId) },
                            label = { Text(if (row.action == StagingAction.IMPORT) "IMPORT" else "SKIP", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }
}
