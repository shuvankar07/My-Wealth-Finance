package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import com.example.data.repository.CloudBackupRepository
import java.text.DateFormat
import java.util.Date
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.core.InrFormatter
import com.example.core.GoogleAuthManager
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import com.example.core.SecurityHelper
import com.example.data.model.Account
import com.example.ui.components.SectionHeader
import com.example.ui.components.SetupPinDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.WealthTheme
import com.example.ui.viewmodel.Phase5UiSnapshot
import com.example.ui.viewmodel.WealthUiSnapshot

@Composable
fun MoreScreen(
    snapshot: WealthUiSnapshot,
    onOpenImport: () -> Unit,
    onOpenReceivePay: () -> Unit,
    onAddAccount: () -> Unit,
    onEditAccount: (Account) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onAddReminder: () -> Unit,
    onToggleReminderPaid: (com.example.data.model.Reminder) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onAddRule: () -> Unit,
    onDeleteRule: (String) -> Unit,
    onToggleHideAmounts: () -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onEnablePinLock: (String, Boolean) -> Unit,
    onDisablePinLock: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onLoadSampleWorkspace: () -> Unit,
    phase5State: Phase5UiSnapshot = Phase5UiSnapshot(),
    onOpenPhase5: () -> Unit = {},
    onOpenGoals: () -> Unit = {}
    
    
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { FirebaseAuth.getInstance() }
    var googleUser by remember { mutableStateOf(auth.currentUser) }
    var authBusy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
        val backupRepository = remember(context) {
        CloudBackupRepository(context.applicationContext)
    }

    var backupBusy by remember { mutableStateOf(false) }
    var backupStatus by remember(googleUser?.uid) {
        mutableStateOf("Backup not yet verified")
    }
    var backupFailed by remember(googleUser?.uid) {
        mutableStateOf(false)
    }
    var lastBackup by remember(googleUser?.uid) {
        mutableStateOf<Long?>(null)
    }
    var showBackupDialog by remember {
        mutableStateOf(false)
    }

    var showHistoryDialog by remember(googleUser?.uid) {
        mutableStateOf(false)
    }

    var backupHistory by remember(googleUser?.uid) {
        mutableStateOf<List<CloudBackupRepository.BackupInfo>>(
            emptyList()
        )
    }

    var selectedBackup by remember(googleUser?.uid) {
        mutableStateOf<CloudBackupRepository.BackupInfo?>(null)
    }

    var historyError by remember(googleUser?.uid) {
        mutableStateOf<String?>(null)
    }    
    LaunchedEffect(googleUser?.uid) {
        if (googleUser?.isAnonymous == false) {
            try {
                lastBackup = backupRepository.getLastBackupTime()
                backupStatus = if (lastBackup != null) {
                    "Previous backup found"
                } else {
                    "No cloud backup found"
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                backupStatus = "Unable to verify backup"
                backupFailed = true
            }
        }
    }

    if (showBackupDialog) {
        val selectedUser = googleUser

        AlertDialog(
            onDismissRequest = {
                showBackupDialog = false
            },
            title = {
                Text("Confirm Cloud Backup")
            },
            text = {
                Text(
                    "Confirm that this local vault belongs to you " +
                    "and upload its financial records to:\n\n" +
                    (selectedUser?.email ?: selectedUser?.uid.orEmpty()) +
                   "\n\nPrevious backups can be viewed in Backup History. " +
                    "Do not uninstall the app."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = selectedUser?.isAnonymous == false &&
                        !backupBusy && !authBusy,
                    onClick = {
                        showBackupDialog = false
                        val expectedUid = selectedUser?.uid
                        if (expectedUid != null) {
                            backupBusy = true
                            scope.launch {
                                backupStatus = "Backup in progress..."
                                backupFailed = false

                                try {
                                    backupRepository
                                        .confirmVaultOwner(expectedUid)
                                        .getOrThrow()

                                    backupRepository
                                        .backupToCloud()
                                        .getOrThrow()

                                    check(auth.currentUser?.uid == expectedUid)

                                    lastBackup =
                                        backupRepository.getLastBackupTime()

                                    backupStatus = "Backup Successful"
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    backupFailed = true
                                    backupStatus =
                                        "Backup Unsuccessful: " +
                                        (e.localizedMessage ?: "Unknown error")
                                } finally {
                                    backupBusy = false
                                }
                            }
                        }
                    }
                ) {
                    Text("Confirm & Backup")
                }
            },
           
            dismissButton = {
                TextButton(
                    onClick = { showBackupDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

       if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!backupBusy) showHistoryDialog = false
            },
            title = {
                Text("Backup History")
            },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (backupBusy) {
                        item {
                            CircularProgressIndicator()
                        }
                    } else if (historyError != null) {
                        item {
                            Text(
                                historyError.orEmpty(),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else if (backupHistory.isEmpty()) {
                        item {
                            Text("No cloud backups found")
                        }
                    } else {
                        items(backupHistory) { backup ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp)
                            ) {
                                Text(
                                    DateFormat.getDateTimeInstance()
                                        .format(Date(backup.createdAtMillis)),
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    "Accounts: " +
                                        (backup.recordCounts["accounts"] ?: 0)
                                )

                                Text(
                                    "Transactions: " +
                                        (backup.recordCounts["transactions"] ?: 0)
                                )

                                Text(
                                    "Total records: " +
                                        backup.recordCounts.values.sum()
                                )

                                OutlinedButton(
                                    enabled = !backupBusy && !authBusy,
                                    onClick = {
                                        selectedBackup = backup
                                        showHistoryDialog = false
                                    }
                                ) {
                                    Text("Select Backup")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !backupBusy,
                    onClick = {
                        showHistoryDialog = false
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }

    selectedBackup?.let { backup ->
        val expectedUid = googleUser?.uid

        AlertDialog(
            onDismissRequest = {
                selectedBackup = null
            },
            title = {
                Text("Confirm Cloud Restore")
            },
            text = {
                Text(
                    "Restore backup from:\n" +
                        DateFormat.getDateTimeInstance()
                            .format(Date(backup.createdAtMillis)) +
                        "\n\nGoogle Account: " +
                        googleUser?.email.orEmpty() +
                        "\n\nWARNING: This will replace your current " +
                        "local financial records. This is not a merge. " +
                        "Attachments will not be restored."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = expectedUid != null &&
                        googleUser?.isAnonymous == false &&
                        !backupBusy && !authBusy,
                    onClick = {
                        selectedBackup = null

                        if (expectedUid != null) {
                            backupBusy = true
                            backupFailed = false

                            scope.launch {
                                try {
                                    backupStatus = "Restoring backup..."

                                    check(
                                        auth.currentUser?.uid == expectedUid
                                    )

                                    backupRepository
                                        .confirmVaultOwner(expectedUid)
                                        .getOrThrow()

                                    backupRepository
                                        .restoreFromCloud(backup.backupId)
                                        .getOrThrow()

                                    backupStatus = "Restore Successful"

                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    backupFailed = true
                                    backupStatus =
                                        "Restore Failed: " +
                                        (e.localizedMessage ?: "Unknown error")
                                } finally {
                                    backupBusy = false
                                }
                            }
                        }
                    }
                ) {
                    Text("Confirm & Restore")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        selectedBackup = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    } 
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener {
            googleUser = it.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }
    val canBio = remember(context) { SecurityHelper.canUseBiometrics(context) }
    var showPinDialog by remember { mutableStateOf(false) }
    val profile = snapshot.profile

    if (showPinDialog) {
        SetupPinDialog(
            initialBio = profile?.biometricEnabled ?: true,
            canUseBio = canBio,
            onDismiss = { showPinDialog = false },
            onConfirm = onEnablePinLock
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
    verticalAlignment = Alignment.CenterVertically
) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            "Accounts & Vault",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            "Offline vault • Cloud Backup",
            style = MaterialTheme.typography.bodySmall,
            color = WealthTheme.colors.textSecondary
        )
    }

    IconButton(
        enabled = googleUser?.isAnonymous == false &&
            !backupBusy && !authBusy,
        onClick = {
            showBackupDialog = true
        }
    ) {
        if (backupBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                Icons.Rounded.CloudUpload,
                contentDescription = "Cloud Backup"
            )
        }
    }
    }
        }

        item {
            WealthCard {
                Text(
                    "Google Account",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))

                if (googleUser != null) {
                    Text(googleUser?.displayName ?: "Google User")
                    Text(googleUser?.email.orEmpty())
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            authBusy = true
                            authError = null
                            try {
                                if (googleUser == null) {
                                    GoogleAuthManager.signIn(context)
                                } else {
                                    GoogleAuthManager.signOut(context)
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                authError = e.localizedMessage
                                    ?: "Authentication failed"
                            } finally {
                                authBusy = false
                            }
                        }
                    },
                    enabled = !authBusy && !backupBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            authBusy -> "Please wait..."
                            googleUser != null -> "Logout"
                            else -> "Sign in with Google"
                        }
                    )
                }

                authError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }  
        item {
    WealthCard {
        Text(
            "Cloud Backup Status",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(Modifier.height(8.dp))

        Text(
            if (googleUser == null) {
                "Sign in with Google to enable backup"
            } else {
                backupStatus
            },
            color = if (backupFailed) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )

        Spacer(Modifier.height(6.dp))

        Text(
            "Last Backup: " +
                (lastBackup?.let {
                    DateFormat.getDateTimeInstance()
                        .format(Date(it))
                } ?: "Not verified"),
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(8.dp))

        OutlinedButton(
    enabled = googleUser?.isAnonymous == false &&
        !backupBusy && !authBusy,
    modifier = Modifier.fillMaxWidth(),
    onClick = {
        backupHistory = emptyList()
        historyError = null
        showHistoryDialog = true
        backupBusy = true

        scope.launch {
            try {
                backupHistory = backupRepository
                    .getBackupHistory()
                    .getOrThrow()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                historyError = e.localizedMessage
                    ?: "Unable to load backup history"
            } finally {
                backupBusy = false
            }
        }
    }
) {
    Text("View Backup History & Restore")
}

Text(
    "Do not uninstall or clear app data until restore has been verified.",
    color = WealthTheme.colors.warning,
    style = MaterialTheme.typography.bodySmall
)
    }
}
        // Quick action to open Bank Statement Import
        item {
            WealthCard(
                modifier = Modifier.clickable(onClick = onOpenImport).testTag("more_open_import_card"),
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Import Bank Statement", style = MaterialTheme.typography.titleMedium)
                            Text("CSV/TSV parser, duplicates & local rule categorization", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                        }
                    }
                    StatusPill("${snapshot.importBatches.size} runs", MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.secondary)
                }
            }
        }

        // Quick action to open Money to Receive & Pay (Phase 4)
        item {
            val rp = snapshot.receivePaySummary
            WealthCard(
                modifier = Modifier.clickable(onClick = onOpenReceivePay).testTag("more_open_receive_pay_card"),
                containerColor = WealthTheme.colors.goldContainer.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PeopleOutline, contentDescription = null, tint = WealthTheme.colors.onGoldContainer)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Money to Receive & Pay", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Lent money, bills paid for others & settlement reminders",
                                style = MaterialTheme.typography.bodySmall,
                                color = WealthTheme.colors.textSecondary
                            )
                        }
                    }
                    StatusPill(
                        text = if (rp.overdueCount > 0) "${rp.overdueCount} due" else "${snapshot.counterpartyEntries.size}",
                        containerColor = if (rp.overdueCount > 0) WealthTheme.colors.negativeContainer else MaterialTheme.colorScheme.surface,
                        contentColor = if (rp.overdueCount > 0) WealthTheme.colors.negative else WealthTheme.colors.onGoldContainer
                    )
                }
            }
        }

        // Quick action to open Phase 5: Loans, Income & Subscriptions
        item {
            val p5 = phase5State.summary
            val totalItems = phase5State.loans.size + phase5State.incomeSources.size + phase5State.subscriptions.size
            WealthCard(
                modifier = Modifier.clickable(onClick = onOpenPhase5).testTag("more_open_phase5_card"),
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Loans, Income & Subscriptions", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "EMI tracker, custom income streams & recharge renewals",
                                style = MaterialTheme.typography.bodySmall,
                                color = WealthTheme.colors.textSecondary
                            )
                        }
                    }
                    StatusPill(
                        text = if (p5.overdueCount + p5.dueSoonCount > 0) "${p5.overdueCount + p5.dueSoonCount} alerts" else "$totalItems",
                        containerColor = if (p5.overdueCount > 0) WealthTheme.colors.negativeContainer else MaterialTheme.colorScheme.surface,
                        contentColor = if (p5.overdueCount > 0) WealthTheme.colors.negative else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

                // Financial Goals
        item {
            WealthCard(
                modifier = Modifier
                    .clickable(onClick = onOpenGoals)
                    .testTag("more_open_goals_card"),
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Financial Goals",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Savings targets, progress & future planning",
                            style = MaterialTheme.typography.bodySmall,
                            color = WealthTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
        // Accounts section
        item { SectionHeader("Accounts & Liabilities", "Add", onAddAccount) }
        if (snapshot.accounts.isEmpty()) {
            item {
                WealthCard {
                    Text("No accounts yet. Tap Add to register your bank, cash, or credit card.", style = MaterialTheme.typography.bodyMedium, color = WealthTheme.colors.textSecondary)
                }
            }
        } else {
            items(snapshot.accounts, key = { it.id }) { acc ->
                WealthCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Rounded.AccountBalance,
                                contentDescription = null,
                                tint = if (acc.liability) WealthTheme.colors.negative else MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(acc.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${acc.accountType.label}${if (acc.accountLast4.isNotBlank()) " ••${acc.accountLast4}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WealthTheme.colors.textSecondary
                                )
                            }
                        }
                        Text(
                            InrFormatter.formatPaise(acc.balancePaise, snapshot.hideAmounts),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (acc.balancePaise < 0) WealthTheme.colors.negative else MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = { onEditAccount(acc) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit account", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteAccount(acc.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete account", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Reminders section
        item { SectionHeader("Bills, SIPs & Maturities", "Add", onAddReminder) }
        items(snapshot.reminders, key = { it.id }) { rem ->
            WealthCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onToggleReminderPaid(rem) }) {
                        Icon(
                            if (rem.paid) Icons.Rounded.CheckCircle else Icons.Rounded.Notifications,
                            contentDescription = "Toggle paid",
                            tint = if (rem.paid) WealthTheme.colors.positive else WealthTheme.colors.warning
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rem.title, style = MaterialTheme.typography.titleSmall)
                        Text("${rem.reminderKind.label} • Due ${rem.dueDate}", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                    }
                    Text(InrFormatter.formatPaise(rem.amountPaise, snapshot.hideAmounts), style = MaterialTheme.typography.labelLarge)
                    IconButton(onClick = { onDeleteReminder(rem.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Categorization Rules (Tier 1)
        item { SectionHeader("Tier-1 Import Rules", "Add", onAddRule) }
        items(snapshot.rules, key = { it.id }) { rule ->
            WealthCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Rule, contentDescription = null, tint = WealthTheme.colors.gold)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("\"${rule.pattern}\"", style = MaterialTheme.typography.titleSmall)
                            Text("${rule.parsedMatchType.label} → ${rule.categoryName} (P${rule.priority})", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                        }
                    }
                    IconButton(onClick = { onDeleteRule(rule.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rule", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Import history
        if (snapshot.importBatches.isNotEmpty()) {
            item { SectionHeader("Recent Import History") }
            items(snapshot.importBatches.take(5), key = { it.id }) { b ->
                WealthCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.fileName, style = MaterialTheme.typography.titleSmall)
                            Text("${b.accountName} • ${b.importedRows} imported, ${b.skippedRows} skipped", style = MaterialTheme.typography.bodySmall, color = WealthTheme.colors.textSecondary)
                        }
                        StatusPill(b.status, WealthTheme.colors.positiveContainer, WealthTheme.colors.positive)
                    }
                }
            }
        }

        // Appearance, Privacy & Security
        item { SectionHeader("Security & Preferences") }
        item {
            WealthCard {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = snapshot.themePreference == pref,
                            onClick = { onSetTheme(pref) },
                            label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Mask INR Amounts", style = MaterialTheme.typography.bodyLarge)
                    }
                    Switch(checked = snapshot.hideAmounts, onCheckedChange = { onToggleHideAmounts() })
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Vault PIN Lock", style = MaterialTheme.typography.bodyLarge)
                    }
                    Switch(
                        checked = profile?.appLockEnabled == true,
                        onCheckedChange = { enable ->
                            if (enable) showPinDialog = true else onDisablePinLock()
                        }
                    )
                }
                if (profile?.appLockEnabled == true) {
                    if (canBio) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Biometric Unlock", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = profile.biometricEnabled, onCheckedChange = onToggleBiometric)
                        }
                    }
                    OutlinedButton(onClick = onLockNow, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Lock Vault Now")
                    }
                }
            }
        }

        // Sample Data + Offline Privacy Note
        item {
            OutlinedButton(
                onClick = onLoadSampleWorkspace,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("load_sample_workspace_button")
            ) {
                Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Load Sample Data")
            }
        }
        item {
            WealthCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = WealthTheme.colors.positive, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stored Locally on This Device", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Financial data is stored locally. Manual cloud backup is available after account confirmation. Previous backups can be restored from Backup History.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WealthTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
