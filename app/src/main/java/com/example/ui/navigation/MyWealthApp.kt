package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppDatabase
import com.example.data.local.LOCAL_VAULT_USER_ID
import com.example.data.model.Account
import com.example.data.model.Budget
import com.example.data.model.CounterpartyEntry
import com.example.data.model.Holding
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.SubscriptionItem
import com.example.data.model.TransactionRecord
import com.example.data.repository.Phase5Repository
import com.example.data.repository.WealthRepository
import com.example.ui.components.AccountFormDialog
import com.example.ui.components.BudgetFormDialog
import com.example.ui.components.CashflowFormDialog
import com.example.ui.components.CounterpartyEntryDialog
import com.example.ui.components.HoldingFormDialog
import com.example.ui.components.IncomeSourceFormDialog
import com.example.ui.components.LoanFormDialog
import com.example.ui.components.RecordCommitmentPaymentDialog
import com.example.ui.components.ReminderFormDialog
import com.example.ui.components.RuleFormDialog
import com.example.ui.components.SettlePaymentDialog
import com.example.ui.components.SubscriptionFormDialog
import com.example.ui.components.TransactionFormDialog
import com.example.ui.components.TransferFormDialog
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GoalsScreen
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.Phase5HubScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.screens.ReceivePayScreen
import com.example.ui.security.AppLockScreen
import com.example.ui.theme.MyWealthTheme
import com.example.ui.viewmodel.Phase5ViewModel
import com.example.ui.viewmodel.WealthViewModel

object WealthRoutes {
    const val DASHBOARD = "dashboard"
    const val LEDGER = "ledger"
    const val BUDGETS = "budgets"
    const val PORTFOLIO = "portfolio"
    const val MORE = "more"
    const val IMPORT = "import"
    const val RECEIVE_PAY = "receive_pay"
    const val PHASE5_HUB = "commitments"
    const val GOALS = "goals"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val PrimaryTabs = listOf(
    NavTab(WealthRoutes.DASHBOARD, "Home", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    NavTab(WealthRoutes.LEDGER, "Ledger", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    NavTab(WealthRoutes.BUDGETS, "Budgets", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavTab(WealthRoutes.PORTFOLIO, "Portfolio", Icons.Rounded.PieChart, Icons.Outlined.PieChartOutline),
    NavTab(WealthRoutes.MORE, "More", Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun MyWealthApp() {
    OfflineWealthShell()
}

@Composable
private fun OfflineWealthShell() {
    val vm: WealthViewModel = viewModel(
        key = LOCAL_VAULT_USER_ID,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = AppDatabase.getInstance(app)
                WealthViewModel(
                    repository = WealthRepository(db),
                    currentUserId = LOCAL_VAULT_USER_ID,
                    userDisplayName = "My Wealth Vault",
                    userEmail = ""
                )
            }
        }
    )

    val p5Vm: Phase5ViewModel = viewModel(
        key = "${LOCAL_VAULT_USER_ID}_p5",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = AppDatabase.getInstance(app)
                Phase5ViewModel(
                    repository = Phase5Repository(db),
                    currentUserId = LOCAL_VAULT_USER_ID
                )
            }
        }
    )

    val snapshot by vm.uiState.collectAsStateWithLifecycle()
    val phase5State by p5Vm.uiState.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val isUnlocked by vm.isUnlocked.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: WealthRoutes.DASHBOARD

    // Dialog states
    var showTxnDialog by remember { mutableStateOf(false) }
    var editingTxn by remember { mutableStateOf<TransactionRecord?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<Budget?>(null) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showHoldingDialog by remember { mutableStateOf(false) }
    var editingHolding by remember { mutableStateOf<Holding?>(null) }
    var cashflowHolding by remember { mutableStateOf<Holding?>(null) }
    var showRuleDialog by remember { mutableStateOf(false) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<CounterpartyEntry?>(null) }
    var settlingEntry by remember { mutableStateOf<CounterpartyEntry?>(null) }
    // Phase 5 dialogs
    var showLoanDialog by remember { mutableStateOf(false) }
    var editingLoan by remember { mutableStateOf<LoanItem?>(null) }
    var payingLoan by remember { mutableStateOf<LoanItem?>(null) }
    var showIncomeDialog by remember { mutableStateOf(false) }
    var editingIncome by remember { mutableStateOf<IncomeSource?>(null) }
    var receivingIncome by remember { mutableStateOf<IncomeSource?>(null) }
    var showSubDialog by remember { mutableStateOf(false) }
    var editingSub by remember { mutableStateOf<SubscriptionItem?>(null) }
    var payingSub by remember { mutableStateOf<SubscriptionItem?>(null) }

    LaunchedEffect(Unit) {
        vm.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(Unit) {
        p5Vm.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    MyWealthTheme(themePreference = snapshot.themePreference) {
        if (!isUnlocked && snapshot.profile?.appLockEnabled == true) {
            AppLockScreen(
                biometricEnabled = snapshot.profile?.biometricEnabled == true,
                onVerifyPin = vm::unlockWithPin,
                onBiometricSuccess = vm::markUnlocked
            )
            return@MyWealthTheme
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail && currentRoute != WealthRoutes.IMPORT && currentRoute != WealthRoutes.RECEIVE_PAY && currentRoute != WealthRoutes.PHASE5_HUB) {
                        NavigationBar {
                            PrimaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(WealthRoutes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            PrimaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(WealthRoutes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        if (snapshot.loading) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else {
                            NavHost(
                                navController = navController,
                                startDestination = WealthRoutes.DASHBOARD,
                                modifier = Modifier.widthIn(max = 760.dp)
                            ) {
                                composable(WealthRoutes.DASHBOARD) {
                                    DashboardScreen(
                                        snapshot = snapshot,
                                        onPrevMonth = { vm.shiftMonth(-1) },
                                        onNextMonth = { vm.shiftMonth(1) },
                                        onToggleHideAmounts = vm::toggleHideAmounts,
                                        onQuickAddTxn = {
                                            if (snapshot.accounts.isEmpty()) {
                                                editingAccount = null
                                                showAccountDialog = true
                                            } else {
                                                editingTxn = null
                                                showTxnDialog = true
                                            }
                                        },
                                        onQuickTransfer = {
                                            if (snapshot.accounts.size < 2) {
                                                editingAccount = null
                                                showAccountDialog = true
                                            } else {
                                                showTransferDialog = true
                                            }
                                        },
                                        onQuickImport = { navController.navigate(WealthRoutes.IMPORT) },
                                        onOpenPortfolio = { navController.navigate(WealthRoutes.PORTFOLIO) },
                                        onOpenLedger = { navController.navigate(WealthRoutes.LEDGER) },
                                        onOpenBudgets = { navController.navigate(WealthRoutes.BUDGETS) },
                                        onOpenReceivePay = { navController.navigate(WealthRoutes.RECEIVE_PAY) },
                                        onMarkReminderPaid = { id ->
                                            snapshot.reminders.firstOrNull { it.id == id }?.let(vm::toggleReminderPaid)
                                        },
                                        onLoadSampleWorkspace = vm::loadSampleWorkspace,
                                        onOpenAccounts = {
                                            editingAccount = null
                                            showAccountDialog = true
                                        },
                                        phase5State = phase5State,
                                        onOpenPhase5 = { navController.navigate(WealthRoutes.PHASE5_HUB) }
                                    )
                                }
                                composable(WealthRoutes.LEDGER) {
                                    LedgerScreen(
                                        snapshot = snapshot,
                                        onPrevMonth = { vm.shiftMonth(-1) },
                                        onNextMonth = { vm.shiftMonth(1) },
                                        onAddTxn = {
                                            if (snapshot.accounts.isEmpty()) {
                                                editingAccount = null
                                                showAccountDialog = true
                                            } else {
                                                editingTxn = null
                                                showTxnDialog = true
                                            }
                                        },
                                        onEditTxn = { tx ->
                                            editingTxn = tx
                                            showTxnDialog = true
                                        },
                                        onDeleteTxn = vm::deleteTransaction,
                                        onTransfer = {
                                            if (snapshot.accounts.size < 2) {
                                                editingAccount = null
                                                showAccountDialog = true
                                            } else {
                                                showTransferDialog = true
                                            }
                                        }
                                    )
                                }
                                composable(WealthRoutes.BUDGETS) {
                                    BudgetsScreen(
                                        snapshot = snapshot,
                                        onPrevMonth = { vm.shiftMonth(-1) },
                                        onNextMonth = { vm.shiftMonth(1) },
                                        onAddBudget = {
                                            editingBudget = null
                                            showBudgetDialog = true
                                        },
                                        onEditBudget = { b ->
                                            editingBudget = b
                                            showBudgetDialog = true
                                        },
                                        onDeleteBudget = vm::deleteBudget,
                                        onConfirmRollover = vm::rolloverCurrentMonth
                                    )
                                }
                                composable(WealthRoutes.PORTFOLIO) {
                                    PortfolioScreen(
                                        snapshot = snapshot,
                                        computeXirr = vm::computeXirr,
                                        onAddHolding = {
                                            editingHolding = null
                                            showHoldingDialog = true
                                        },
                                        onEditHolding = { h ->
                                            editingHolding = h
                                            showHoldingDialog = true
                                        },
                                        onDeleteHolding = vm::deleteHolding,
                                        onAddCashflow = { h -> cashflowHolding = h },
                                        onDeleteCashflow = vm::deleteCashflow
                                    )
                                }
                                composable(WealthRoutes.MORE) {
                                    MoreScreen(
                                        snapshot = snapshot,
                                        onOpenImport = { navController.navigate(WealthRoutes.IMPORT) },
                                        onOpenReceivePay = { navController.navigate(WealthRoutes.RECEIVE_PAY) },
                                        onAddAccount = {
                                            editingAccount = null
                                            showAccountDialog = true
                                        },
                                        onEditAccount = { acc ->
                                            editingAccount = acc
                                            showAccountDialog = true
                                        },
                                        onDeleteAccount = vm::deleteAccount,
                                        onAddReminder = { showReminderDialog = true },
                                        onToggleReminderPaid = vm::toggleReminderPaid,
                                        onDeleteReminder = vm::deleteReminder,
                                        onAddRule = { showRuleDialog = true },
                                        onDeleteRule = vm::deleteRule,
                                        onToggleHideAmounts = vm::toggleHideAmounts,
                                        onSetTheme = vm::setThemePreference,
                                        onEnablePinLock = vm::setPinLock,
                                        onDisablePinLock = vm::disableAppLock,
                                        onToggleBiometric = vm::setBiometricEnabled,
                                        onLockNow = vm::lockNow,
                                        onLoadSampleWorkspace = vm::loadSampleWorkspace,
                                        phase5State = phase5State,
                                        onOpenPhase5 = { navController.navigate(WealthRoutes.PHASE5_HUB) },
                                        onOpenGoals = {
                                        navController.navigate(WealthRoutes.GOALS)
                                       }
                                    )
                                }
                                composable(WealthRoutes.GOALS) {
                                GoalsScreen( snapshot = snapshot,vm = vm,onBack = {
                                navController.popBackStack()}
                                   )}
                                composable(WealthRoutes.IMPORT) {
                                    ImportScreen(
                                        snapshot = snapshot,
                                        importState = importState,
                                        onBack = { navController.popBackStack() },
                                        onParseFile = vm::parseStatementBytes,
                                        onRerunRules = vm::rerunLocalCategorizationRules,
                                        onToggleRowAction = vm::toggleStagingRowAction,
                                        onOverrideCategory = vm::overrideStagingRowCategory,
                                        onCommitImport = vm::commitStagedImport,
                                        onClear = vm::clearImportState
                                    )
                                }
                                composable(WealthRoutes.RECEIVE_PAY) {
                                    ReceivePayScreen(
                                        snapshot = snapshot,
                                        onBack = { navController.popBackStack() },
                                        onAddEntry = {
                                            editingEntry = null
                                            showEntryDialog = true
                                        },
                                        onEditEntry = { entry ->
                                            editingEntry = entry
                                            showEntryDialog = true
                                        },
                                        onSettleEntry = { entry ->
                                            settlingEntry = entry
                                        },
                                        onMarkSettled = { entry ->
                                            vm.markEntrySettled(entry, account = null)
                                        },
                                        onDeleteEntry = vm::deleteCounterpartyEntry,
                                        onDeleteSettlement = vm::deleteSettlement,
                                        onLoadSample = vm::loadSampleReceivePayEntries,
                                        phase5State = phase5State
                                    )
                                }
                                composable(WealthRoutes.PHASE5_HUB) {
                                    Phase5HubScreen(
                                        state = phase5State,
                                        hideAmounts = snapshot.hideAmounts,
                                        onBack = { navController.popBackStack() },
                                        onAddLoan = { editingLoan = null; showLoanDialog = true },
                                        onEditLoan = { editingLoan = it; showLoanDialog = true },
                                        onPayLoan = { payingLoan = it },
                                        onDeleteLoan = { p5Vm.deleteLoan(it, snapshot.transactions) },
                                        onAddIncome = { editingIncome = null; showIncomeDialog = true },
                                        onEditIncome = { editingIncome = it; showIncomeDialog = true },
                                        onReceiveIncome = { receivingIncome = it },
                                        onDeleteIncome = { p5Vm.deleteIncomeSource(it, snapshot.transactions) },
                                        onAddSubscription = { editingSub = null; showSubDialog = true },
                                        onEditSubscription = { editingSub = it; showSubDialog = true },
                                        onPaySubscription = { payingSub = it },
                                        onDeleteSubscription = { p5Vm.deleteSubscription(it, snapshot.transactions) },
                                        onDeletePayment = { p5Vm.deletePayment(it, snapshot.transactions) },
                                        onLoadSample = p5Vm::loadSamplePhase5Data
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- Modal Dialogs ----
        if (showTxnDialog && snapshot.accounts.isNotEmpty() && snapshot.categories.isNotEmpty()) {
            TransactionFormDialog(
                existing = editingTxn,
                accounts = snapshot.accounts,
                categories = snapshot.categories,
                onDismiss = { showTxnDialog = false; editingTxn = null },
                onSave = { date, type, paise, acc, cat, merchant, note ->
                    vm.saveTransaction(editingTxn, date, type, paise, acc, cat, merchant, note)
                }
            )
        }
        if (showTransferDialog && snapshot.accounts.size >= 2) {
            TransferFormDialog(
                accounts = snapshot.accounts,
                onDismiss = { showTransferDialog = false },
                onTransfer = vm::createTransfer
            )
        }
        if (showAccountDialog) {
            AccountFormDialog(
                existing = editingAccount,
                onDismiss = { showAccountDialog = false; editingAccount = null },
                onSave = { name, type, inst, last4, bal, liab, colorKey ->
                    vm.saveAccount(editingAccount?.id, name, type, inst, last4, bal, liab, colorKey)
                }
            )
        }
        if (showBudgetDialog && snapshot.categories.isNotEmpty()) {
            BudgetFormDialog(
                existing = editingBudget,
                categories = snapshot.categories,
                onDismiss = { showBudgetDialog = false; editingBudget = null },
                onSave = { cat, base, carry, rec, cfEnabled ->
                    vm.saveBudget(editingBudget?.id, cat, base, carry, rec, cfEnabled)
                }
            )
        }
        if (showReminderDialog) {
            ReminderFormDialog(
                onDismiss = { showReminderDialog = false },
                onSave = { title, kind, amt, due, note ->
                    vm.saveReminder(null, title, kind, amt, due, note)
                }
            )
        }
        if (showHoldingDialog) {
            HoldingFormDialog(
                existing = editingHolding,
                onDismiss = { showHoldingDialog = false; editingHolding = null },
                onSave = { ac, sym, name, qty, avg, curr, mat, rate ->
                    vm.saveHolding(editingHolding?.id, ac, sym, name, qty, avg, curr, mat, rate)
                }
            )
        }
        cashflowHolding?.let { holding ->
            CashflowFormDialog(
                holdingName = holding.name,
                onDismiss = { cashflowHolding = null },
                onSave = { date, type, amt, units, nav, note ->
                    vm.saveCashflow(holding.id, date, type, amt, units, nav, note)
                }
            )
        }
        if (showRuleDialog && snapshot.categories.isNotEmpty()) {
            RuleFormDialog(
                categories = snapshot.categories,
                onDismiss = { showRuleDialog = false },
                onSave = vm::saveRule
            )
        }
        if (showEntryDialog) {
            CounterpartyEntryDialog(
                existing = editingEntry,
                onDismiss = { showEntryDialog = false; editingEntry = null },
                onSave = { dir, name, mobile, txnDate, amt, purpose, due, customRem, r3, rDue, uri, rName ->
                    vm.saveCounterpartyEntry(
                        existing = editingEntry,
                        direction = dir,
                        personName = name,
                        mobileNumber = mobile,
                        txnDate = txnDate,
                        amountPaise = amt,
                        purpose = purpose,
                        expectedDueDate = due,
                        customReminderDate = customRem,
                        autoRemind3Days = r3,
                        autoRemindOnDue = rDue,
                        receiptUri = uri,
                        receiptName = rName
                    )
                }
            )
        }
        settlingEntry?.let { entry ->
            SettlePaymentDialog(
                entry = entry,
                accounts = snapshot.accounts,
                onDismiss = { settlingEntry = null },
                onConfirm = { amt, paymentDate, account, note, uri, rName ->
                    vm.recordSettlement(entry, amt, paymentDate, account, note, uri, rName)
                }
            )
        }
        // Phase 5 Dialogs
        if (showLoanDialog) {
            LoanFormDialog(
                existing = editingLoan,
                accounts = snapshot.accounts,
                onDismiss = { showLoanDialog = false; editingLoan = null },
                onSave = { name, lender, principal, rate, emi, tenure, paid, paidInst, nextDue, remind, accId, note ->
                    p5Vm.saveLoan(editingLoan, name, lender, principal, rate, emi, tenure, paid, paidInst, nextDue, remind, accId, note)
                }
            )
        }
        payingLoan?.let { loan ->
            RecordCommitmentPaymentDialog(
                title = "${loan.loanName} (${loan.lender})",
                subtitle = "EMI #${(loan.paidInstallments + 1).coerceAtMost(loan.tenureMonths)} of ${loan.tenureMonths} • Due ${loan.nextDueDate}",
                defaultAmountPaise = loan.emiAmountPaise,
                defaultAccountId = loan.linkedAccountId,
                accounts = snapshot.accounts,
                isIncome = false,
                onDismiss = { payingLoan = null },
                onConfirm = { amt, date, acc, note ->
                    p5Vm.markLoanEmiPaid(loan, amt, date, acc, note)
                }
            )
        }
        if (showIncomeDialog) {
            IncomeSourceFormDialog(
                existing = editingIncome,
                accounts = snapshot.accounts,
                onDismiss = { showIncomeDialog = false; editingIncome = null },
                onSave = { name, type, amt, freq, acc, nextDate, notes ->
                    p5Vm.saveIncomeSource(editingIncome, name, type, amt, freq, acc, nextDate, notes)
                }
            )
        }
        receivingIncome?.let { src ->
            RecordCommitmentPaymentDialog(
                title = src.sourceName,
                subtitle = "${src.sourceType} • ${src.frequencyEnum.label}",
                defaultAmountPaise = src.amountPaise,
                defaultAccountId = src.accountId,
                accounts = snapshot.accounts,
                isIncome = true,
                onDismiss = { receivingIncome = null },
                onConfirm = { amt, date, acc, note ->
                    p5Vm.markIncomeReceived(src, amt, date, acc, note)
                }
            )
        }
        if (showSubDialog) {
            SubscriptionFormDialog(
                existing = editingSub,
                accounts = snapshot.accounts,
                onDismiss = { showSubDialog = false; editingSub = null },
                onSave = { name, cat, amt, bill, renewal, freq, acc, status, remind, notes ->
                    p5Vm.saveSubscription(editingSub, name, cat, amt, bill, renewal, freq, acc, status, remind, notes)
                }
            )
        }
        payingSub?.let { sub ->
            RecordCommitmentPaymentDialog(
                title = sub.serviceName,
                subtitle = "${sub.category} • Renewal ${sub.renewalDate}",
                defaultAmountPaise = sub.amountPaise,
                defaultAccountId = sub.accountId,
                accounts = snapshot.accounts,
                isIncome = false,
                onDismiss = { payingSub = null },
                onConfirm = { amt, date, acc, note ->
                    p5Vm.markSubscriptionPaid(sub, amt, date, acc, note)
                }
            )
        }
    }
}
