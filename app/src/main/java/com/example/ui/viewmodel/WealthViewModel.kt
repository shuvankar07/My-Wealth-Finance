package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DateHelper
import com.example.core.SecurityHelper
import com.example.data.local.LOCAL_VAULT_USER_ID
import com.example.data.model.Account
import com.example.data.model.AccountType
import com.example.data.model.AssetClass
import com.example.data.model.Budget
import com.example.data.model.BudgetProgress
import com.example.data.model.Cashflow
import com.example.data.model.CashflowType
import com.example.data.model.CategorizationRule
import com.example.data.model.Category
import com.example.data.model.CounterpartyEntry
import com.example.data.model.DashboardSummary
import com.example.data.model.EntryDirection
import com.example.data.model.Holding
import com.example.data.model.ImportBatch
import com.example.data.model.MonthlyArchive
import com.example.data.model.ReceivePayCalculator
import com.example.data.model.ReceivePaySummary
import com.example.data.model.Reminder
import com.example.data.model.ReminderKind
import com.example.data.model.RuleMatchType
import com.example.data.model.Settlement
import com.example.data.model.TransactionRecord
import com.example.data.model.TxnType
import com.example.data.model.UserProfile
import com.example.data.repository.WealthRepository
import com.example.data.repository.GoalRepository
import com.example.data.model.FinancialGoal
import com.example.domain.CategorizationTier
import com.example.domain.StagingAction
import com.example.domain.StagingRow
import com.example.domain.StatementParser
import com.example.domain.XirrCashflowPoint
import com.example.domain.XirrResult
import com.example.domain.XirrScope
import com.example.domain.XirrSolver
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ImportPipelineStatus(val label: String) {
    IDLE("Ready"),
    PENDING("Pending"),
    PARSING("Parsing"),
    CATEGORIZING("Rules"),
    STAGED("Staged"),
    COMMITTED("Committed"),
    FAILED("Failed")
}

data class ImportUiState(
    val status: ImportPipelineStatus = ImportPipelineStatus.IDLE,
    val fileName: String = "",
    val fileFormat: String = "CSV",
    val encoding: String = "",
    val accountId: String = "",
    val stagingRows: List<StagingRow> = emptyList(),
    val message: String? = null,
    val error: String? = null
)

data class WealthUiSnapshot(
    val loading: Boolean = true,
    val errorMessage: String? = null,
    val profile: UserProfile? = null,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val transactions: List<TransactionRecord> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val archives: List<MonthlyArchive> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val holdings: List<Holding> = emptyList(),
    val cashflows: List<Cashflow> = emptyList(),
    val rules: List<CategorizationRule> = emptyList(),
    val importBatches: List<ImportBatch> = emptyList(),
    val counterpartyEntries: List<CounterpartyEntry> = emptyList(),
    val settlements: List<Settlement> = emptyList(),
    val selectedMonth: String = DateHelper.currentMonthKey(),
    val goals: List<FinancialGoal> = emptyList()
) {
    val receivePaySummary: ReceivePaySummary
        get() = ReceivePayCalculator.summarize(counterpartyEntries, DateHelper.todayIso())
    val hideAmounts: Boolean get() = profile?.hideAmounts ?: false
    val themePreference: ThemePreference
        get() = ThemePreference.entries.firstOrNull { it.name == profile?.darkMode } ?: ThemePreference.SYSTEM

    val liquidCashPaise: Long
        get() = accounts.filter { !it.liability }.sumOf { it.balancePaise }

    val liabilitiesPaise: Long
        get() = accounts.filter { it.liability }.sumOf { kotlin.math.abs(it.balancePaise) }

    val investmentsValuePaise: Long
        get() = holdings.sumOf { it.currentValuePaise }

    val netWorthPaise: Long
        get() = liquidCashPaise + investmentsValuePaise - liabilitiesPaise +
    goals.filter { it.includeInNetWorth }.sumOf { it.savedAmountPaise }

    val monthTransactions: List<TransactionRecord>
        get() = transactions
            .filter { it.monthKey == selectedMonth }
            .sortedWith(compareByDescending<TransactionRecord> { it.txnDate }.thenByDescending { it.id })

    val allTransactionsSorted: List<TransactionRecord>
        get() = transactions.sortedWith(compareByDescending<TransactionRecord> { it.txnDate }.thenByDescending { it.id })

    val monthBudgetProgress: List<BudgetProgress>
        get() {
            val spentByCategory = monthTransactions
                .filter { it.txnType == TxnType.EXPENSE }
                .groupBy { it.categoryId }
                .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            return budgets
                .filter { it.monthKey == selectedMonth }
                .sortedByDescending { it.effectiveLimitPaise }
                .map { b -> BudgetProgress(b, spentByCategory[b.categoryId] ?: 0L) }
        }

    val dashboardSummary: DashboardSummary
        get() {
            val income = monthTransactions.filter { it.txnType == TxnType.INCOME }.sumOf { it.amountPaise }
            val expense = monthTransactions.filter { it.txnType == TxnType.EXPENSE }.sumOf { it.amountPaise }
            val savings = income - expense
            val savingsRate = if (income > 0L) (savings.toDouble() / income.toDouble()) * 100.0 else 0.0
            val today = DateHelper.todayIso()
            val urgent = reminders
                .filter { !it.paid }
                .filter { r ->
                    val diff = DateHelper.daysBetweenIso(today, r.dueDate)
                    diff != null && diff <= 7L
                }
                .sortedBy { it.dueDate }
            val alerts = monthBudgetProgress.filter { it.isWarning || it.isExceeded }
            return DashboardSummary(
                monthKey = selectedMonth,
                netWorthPaise = netWorthPaise,
                liquidCashPaise = liquidCashPaise,
                investmentsValuePaise = investmentsValuePaise,
                liabilitiesPaise = liabilitiesPaise,
                monthlyIncomePaise = income,
                monthlyExpensePaise = expense,
                netSavingsPaise = savings,
                savingsRatePct = savingsRate,
                urgentReminders = urgent,
                budgetAlerts = alerts,
                latestTransactions = allTransactionsSorted.take(5)
            )
        }
}

private const val TAG = "WealthVM"
private const val STOP_TIMEOUT_MS = 5000L
private val goalRepository: GoalRepository = repository.goalRepository(),
class WealthViewModel(
    private val repository: WealthRepository,
    
    private val currentUserId: String = LOCAL_VAULT_USER_ID,
    private val userDisplayName: String = "My Wealth Vault",
    private val userEmail: String = ""
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(DateHelper.currentMonthKey())
    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _importState = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isUnlocked = MutableStateFlow(true)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()
    private var lockEvaluatedOnce = false

    private val _streamError = MutableStateFlow<String?>(null)

    private fun <T> Flow<T>.unwrapLocalError(label: String, fallback: T): Flow<T> =
        this.catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Stream error on $label", error)
            _streamError.value = error.message ?: "Failed to read local $label"
            emit(fallback)
        }

    private val coreStreams = combine(
        repository.observeProfile(currentUserId).unwrapLocalError("profile", null),
        repository.observeAccounts(currentUserId).unwrapLocalError("accounts", emptyList()),
        repository.observeCategories(currentUserId).unwrapLocalError("categories", emptyList()),
        repository.observeTransactions(currentUserId).unwrapLocalError("transactions", emptyList()),
        repository.observeBudgets(currentUserId).unwrapLocalError("budgets", emptyList())
    ) { profile, accounts, categories, txns, budgets ->
        CoreBundle(profile, accounts, categories, txns, budgets)
    }

    private val secondaryStreams = combine(
        repository.observeMonthlyArchives(currentUserId).unwrapLocalError("archives", emptyList()),
        repository.observeReminders(currentUserId).unwrapLocalError("reminders", emptyList()),
        repository.observeHoldings(currentUserId).unwrapLocalError("holdings", emptyList()),
        repository.observeCashflows(currentUserId).unwrapLocalError("cashflows", emptyList()),
        combine(
            repository.observeRules(currentUserId).unwrapLocalError("rules", emptyList()),
            repository.observeImportBatches(currentUserId).unwrapLocalError("imports", emptyList()),
            repository.observeCounterpartyEntries(currentUserId).unwrapLocalError("counterpartyEntries", emptyList()),
            repository.observeSettlements(currentUserId).unwrapLocalError("settlements", emptyList())
        ) { rules, batches, cpEntries, settlements ->
            Phase4Extras(rules, batches, cpEntries, settlements)
        }
    ) { archives, reminders, holdings, cashflows, extras ->
        SecondaryBundle(
            archives = archives,
            reminders = reminders,
            holdings = holdings,
            cashflows = cashflows,
            rules = extras.rules,
            batches = extras.batches,
            counterpartyEntries = extras.counterpartyEntries,
            settlements = extras.settlements
        )
    }

    val uiState: StateFlow<WealthUiSnapshot> = combine(
        coreStreams,
        secondaryStreams,
        _selectedMonth,
        _streamError,
        goalRepository.observeGoals()
    ) { core, sec, month, err, goals ->
        if (!lockEvaluatedOnce && core.profile != null) {
            lockEvaluatedOnce = true
            if (core.profile.appLockEnabled && !core.profile.pinHash.isNullOrBlank()) {
                _isUnlocked.value = false
            }
        }
        WealthUiSnapshot(
            loading = false,
            errorMessage = err,
            profile = core.profile,
            accounts = core.accounts.sortedBy { it.name.lowercase() },
            categories = core.categories.sortedBy { it.name.lowercase() },
            transactions = core.txns,
            budgets = core.budgets,
            archives = sec.archives.sortedByDescending { it.monthKey },
            reminders = sec.reminders.sortedBy { it.dueDate },
            holdings = sec.holdings.sortedByDescending { it.currentValuePaise },
            cashflows = sec.cashflows.sortedByDescending { it.flowDate },
            rules = sec.rules.sortedBy { it.priority },
            importBatches = sec.batches.sortedByDescending { it.createdAtMillis },
            counterpartyEntries = sec.counterpartyEntries.sortedWith(
                compareBy<CounterpartyEntry> { it.remainingPaise <= 0L }
                    .thenBy { it.expectedDueDate }
            ),
            settlements = sec.settlements.sortedWith(
                compareByDescending<Settlement> { it.paymentDate }.thenByDescending { it.id }
            ),
            selectedMonth = month,
            goals = goals
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = WealthUiSnapshot(loading = true)
    )

    init {
        viewModelScope.launch {
            repository.ensureProfileAndCategories(userDisplayName, userEmail)
                .onFailure { emitMsg("Could not initialize profile: ${it.localizedMessage}") }
        }
    }

    private fun emitMsg(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun createGoal(
    name: String,
    targetAmountPaise: Long,
    targetDateMillis: Long? = null,
    includeInNetWorth: Boolean = true,
    reminderEnabled: Boolean = false
) {
    viewModelScope.launch {
        goalRepository.createGoal(
            name,
            targetAmountPaise,
            targetDateMillis,
            includeInNetWorth,
            reminderEnabled
        ).onSuccess {
            emitMsg("Goal created successfully.")
        }.onFailure {
            emitMsg(it.message ?: "Failed to create goal.")
        }
    }
}

fun updateGoal(
    goalId: String,
    name: String,
    targetAmountPaise: Long,
    targetDateMillis: Long? = null,
    includeInNetWorth: Boolean = true,
    reminderEnabled: Boolean = false
) {
    viewModelScope.launch {
        goalRepository.updateGoal(
            goalId,
            name,
            targetAmountPaise,
            targetDateMillis,
            includeInNetWorth,
            reminderEnabled
        ).onSuccess {
            emitMsg("Goal updated successfully.")
        }.onFailure {
            emitMsg(it.message ?: "Failed to update goal.")
        }
    }
}

fun deleteGoal(goalId: String) {
    viewModelScope.launch {
        goalRepository.deleteGoal(goalId)
            .onSuccess {
                emitMsg("Goal deleted successfully.")
            }.onFailure {
                emitMsg(it.message ?: "Failed to delete goal.")
            }
    }
}

fun depositToGoal(
    goalId: String,
    accountId: String,
    amountPaise: Long,
    note: String = ""
) {
    viewModelScope.launch {
        goalRepository.deposit(
            goalId,
            accountId,
            amountPaise,
            note
        ).onSuccess {
            emitMsg("Deposit successful.")
        }.onFailure {
            emitMsg(it.message ?: "Deposit failed.")
        }
    }
}

fun withdrawFromGoal(
    goalId: String,
    accountId: String,
    amountPaise: Long,
    note: String = ""
) {
    viewModelScope.launch {
        goalRepository.withdraw(
            goalId,
            accountId,
            amountPaise,
            note
        ).onSuccess {
            emitMsg("Withdrawal successful.")
        }.onFailure {
            emitMsg(it.message ?: "Withdrawal failed.")
        }
    }
}
    fun selectMonth(monthKey: String) {
        _selectedMonth.value = monthKey
    }

    fun shiftMonth(delta: Int) {
        _selectedMonth.value = DateHelper.shiftMonthKey(_selectedMonth.value, delta)
    }

    fun unlockWithPin(pin: String): Boolean {
        val profile = uiState.value.profile ?: return false
        val salt = profile.pinSalt.orEmpty()
        val hash = profile.pinHash.orEmpty()
        val ok = SecurityHelper.verifyPin(pin, salt, hash)
        if (ok) _isUnlocked.value = true
        return ok
    }

    fun markUnlocked() {
        _isUnlocked.value = true
    }

    fun lockNow() {
        if (uiState.value.profile?.appLockEnabled == true) {
            _isUnlocked.value = false
        }
    }

    fun toggleHideAmounts() {
        val next = !(uiState.value.profile?.hideAmounts ?: false)
        viewModelScope.launch {
            repository.updateProfilePreferences { it.copy(hideAmounts = next) }
                .onFailure { emitMsg("Failed to update privacy setting.") }
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch {
            repository.updateProfilePreferences { it.copy(darkMode = pref.name) }
                .onSuccess { emitMsg("Theme set to ${pref.name.lowercase().replaceFirstChar { it.uppercase() }}") }
                .onFailure { emitMsg("Failed to update theme.") }
        }
    }

    fun setPinLock(pin: String, enableBiometric: Boolean) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            emitMsg("PIN must be exactly 4 digits.")
            return
        }
        val salt = SecurityHelper.generateSaltHex()
        val hash = SecurityHelper.sha256Hex("$salt:$pin:mywealth_v1")
        viewModelScope.launch {
            repository.updateProfilePreferences {
                it.copy(
                    appLockEnabled = true,
                    biometricEnabled = enableBiometric,
                    pinSalt = salt,
                    pinHash = hash
                )
            }.onSuccess { emitMsg("App lock enabled.") }
                .onFailure { emitMsg("Could not enable app lock.") }
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            repository.updateProfilePreferences {
                it.copy(appLockEnabled = false, biometricEnabled = false)
            }.onSuccess {
                _isUnlocked.value = true
                emitMsg("App lock disabled.")
            }.onFailure { emitMsg("Could not disable app lock.") }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProfilePreferences { it.copy(biometricEnabled = enabled) }
                .onFailure { emitMsg("Could not update biometric preference.") }
        }
    }

    // ---- Accounts ----
    fun saveAccount(
        existingId: String?,
        name: String,
        type: AccountType,
        institution: String,
        last4: String,
        balancePaise: Long,
        liability: Boolean,
        colorKey: String
    ) {
        if (name.isBlank()) {
            emitMsg("Enter an account name.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveAccount(existingId, name, type, institution, last4, balancePaise, liability, colorKey)
                .onSuccess { emitMsg(if (existingId == null) "Account added" else "Account updated") }
                .onFailure { emitMsg("Failed to save account: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun deleteAccount(accountId: String) {
        viewModelScope.launch {
            repository.deleteAccount(accountId)
                .onSuccess { emitMsg("Account deleted") }
                .onFailure { emitMsg("Could not delete account.") }
        }
    }

    // ---- Transactions & Transfers ----
    fun saveTransaction(
        existing: TransactionRecord?,
        txnDate: String,
        type: TxnType,
        amountPaise: Long,
        account: Account,
        category: Category,
        merchant: String,
        note: String,
        utrRrn: String? = null
    ) {
        if (amountPaise <= 0L) {
            emitMsg("Enter an amount greater than ₹0.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveTransaction(existing, txnDate, type, amountPaise, account, category, merchant, note, utrRrn)
                .onSuccess { emitMsg(if (existing == null) "Transaction recorded" else "Transaction updated") }
                .onFailure { emitMsg("Failed to save transaction: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun createTransfer(
        txnDate: String,
        amountPaise: Long,
        fromAccount: Account,
        toAccount: Account,
        note: String
    ) {
        if (amountPaise <= 0L || fromAccount.id == toAccount.id) {
            emitMsg("Select two distinct accounts and a positive amount.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.createTransfer(txnDate, amountPaise, fromAccount, toAccount, note)
                .onSuccess { emitMsg("Transfer completed atomically") }
                .onFailure { emitMsg("Transfer failed: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun deleteTransaction(txn: TransactionRecord) {
        val partner = if (!txn.transferGroupId.isNullOrBlank()) {
            uiState.value.transactions.firstOrNull {
                it.transferGroupId == txn.transferGroupId && it.id != txn.id
            }
        } else null
        viewModelScope.launch {
            repository.deleteTransaction(txn, partner)
                .onSuccess { emitMsg("Transaction deleted & balance reversed") }
                .onFailure { emitMsg("Delete failed: ${it.localizedMessage}") }
        }
    }

    // ---- Budgets & Rollover ----
    fun saveBudget(
        existingId: String?,
        category: Category,
        baseLimitPaise: Long,
        carryForwardPaise: Long,
        recurring: Boolean,
        carryForwardEnabled: Boolean
    ) {
        val month = uiState.value.selectedMonth
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveBudget(existingId, month, category, baseLimitPaise, carryForwardPaise, recurring, carryForwardEnabled)
                .onSuccess { emitMsg("Budget saved for ${DateHelper.monthLabel(month)}") }
                .onFailure { emitMsg("Could not save budget: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
                .onSuccess { emitMsg("Budget removed") }
                .onFailure { emitMsg("Failed to remove budget.") }
        }
    }

    fun rolloverCurrentMonth() {
        val snap = uiState.value
        val sourceMonth = snap.selectedMonth
        val nextMonth = DateHelper.shiftMonthKey(sourceMonth, 1)
        val existingNextCats = snap.budgets.filter { it.monthKey == nextMonth }.map { it.categoryId }.toSet()
        val summary = snap.dashboardSummary
        viewModelScope.launch {
            _isBusy.value = true
            repository.rolloverBudgetsToNextMonth(
                sourceMonthKey = sourceMonth,
                budgetProgressList = snap.monthBudgetProgress,
                incomePaise = summary.monthlyIncomePaise,
                expensePaise = summary.monthlyExpensePaise,
                netWorthPaise = summary.netWorthPaise,
                existingNextMonthCategoryIds = existingNextCats
            ).onSuccess { createdMonth ->
                _selectedMonth.value = createdMonth
                emitMsg("Rolled over to ${DateHelper.monthLabel(createdMonth)} & archived ${DateHelper.monthLabel(sourceMonth)}")
            }.onFailure {
                emitMsg("Rollover failed: ${it.localizedMessage}")
            }
            _isBusy.value = false
        }
    }

    // ---- Reminders ----
    fun saveReminder(
        existingId: String?,
        title: String,
        kind: ReminderKind,
        amountPaise: Long,
        dueDate: String,
        note: String
    ) {
        if (title.isBlank() || !DateHelper.isValidIsoDate(dueDate)) {
            emitMsg("Provide a valid title and YYYY-MM-DD due date.")
            return
        }
        viewModelScope.launch {
            repository.saveReminder(existingId, title, kind, amountPaise, dueDate, false, note)
                .onSuccess { emitMsg("Reminder saved") }
                .onFailure { emitMsg("Failed to save reminder.") }
        }
    }

    fun toggleReminderPaid(reminder: Reminder) {
        viewModelScope.launch {
            repository.toggleReminderPaid(reminder.id, !reminder.paid)
                .onFailure { emitMsg("Failed to update reminder.") }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            repository.deleteReminder(reminderId)
                .onSuccess { emitMsg("Reminder deleted") }
                .onFailure { emitMsg("Failed to delete reminder.") }
        }
    }

    // ---- Portfolio & XIRR ----
    fun computeXirr(scope: XirrScope, assetClass: AssetClass?, holdingId: String?): XirrResult {
        val snap = uiState.value
        val scopedHoldings = when (scope) {
            XirrScope.ALL -> snap.holdings
            XirrScope.ASSET_CLASS -> if (assetClass != null) snap.holdings.filter { it.parsedAssetClass == assetClass } else snap.holdings
            XirrScope.HOLDING -> if (holdingId != null) snap.holdings.filter { it.id == holdingId } else emptyList()
        }
        val ids = scopedHoldings.map { it.id }.toSet()
        val scopedCashflows = snap.cashflows
            .filter { it.holdingId in ids }
            .map { XirrCashflowPoint(it.flowDate, it.amountPaise) }
        val currentValue = scopedHoldings.sumOf { it.currentValuePaise }
        return XirrSolver.compute(scopedCashflows, currentValue, DateHelper.todayIso())
    }

    fun saveHolding(
        existingId: String?,
        assetClass: AssetClass,
        symbolOrIsin: String,
        name: String,
        quantity: Double,
        avgCostPaise: Long,
        currentValuePaise: Long,
        maturityDate: String?,
        interestRatePct: Double
    ) {
        if (name.isBlank()) {
            emitMsg("Enter a holding name.")
            return
        }
        val bps = Math.round(interestRatePct * 100.0).coerceIn(0L, 5000L)
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveHolding(
                existingId, assetClass, symbolOrIsin, name, quantity,
                avgCostPaise, currentValuePaise, maturityDate, bps, DateHelper.todayIso()
            ).onSuccess { emitMsg(if (existingId == null) "Holding added" else "Holding updated") }
                .onFailure { emitMsg("Failed to save holding: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun deleteHolding(holding: Holding) {
        val children = uiState.value.cashflows.filter { it.holdingId == holding.id }
        viewModelScope.launch {
            repository.deleteHolding(holding.id, children)
                .onSuccess { emitMsg("Holding deleted") }
                .onFailure { emitMsg("Could not delete holding.") }
        }
    }

    fun saveCashflow(
        holdingId: String,
        flowDate: String,
        flowType: CashflowType,
        amountPaiseMagnitude: Long,
        units: Double,
        navOrPricePaise: Long,
        note: String
    ) {
        if (amountPaiseMagnitude <= 0L || !DateHelper.isValidIsoDate(flowDate)) {
            emitMsg("Enter a valid date (YYYY-MM-DD) and positive amount.")
            return
        }
        val signed = if (flowType.defaultOutflow) -amountPaiseMagnitude else amountPaiseMagnitude
        viewModelScope.launch {
            repository.saveCashflow(null, holdingId, flowDate, flowType, signed, units, navOrPricePaise, note)
                .onSuccess { emitMsg("Cashflow logged — XIRR updated") }
                .onFailure { emitMsg("Failed to save cashflow.") }
        }
    }

    fun deleteCashflow(cashflowId: String) {
        viewModelScope.launch {
            repository.deleteCashflow(cashflowId)
                .onSuccess { emitMsg("Cashflow removed") }
                .onFailure { emitMsg("Failed to remove cashflow.") }
        }
    }

    // ---- Rules ----
    fun saveRule(pattern: String, matchType: RuleMatchType, category: Category, priority: Long) {
        if (pattern.isBlank()) {
            emitMsg("Enter a match pattern.")
            return
        }
        viewModelScope.launch {
            repository.saveRule(null, pattern, matchType, category, priority)
                .onSuccess { emitMsg("Tier-1 rule saved") }
                .onFailure { emitMsg("Failed to save rule.") }
        }
    }

    fun deleteRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteRule(ruleId)
                .onSuccess { emitMsg("Rule deleted") }
                .onFailure { emitMsg("Failed to delete rule.") }
        }
    }

    // ---- Statement Import Pipeline ----
    fun parseStatementBytes(fileName: String, bytes: ByteArray, account: Account) {
        if (bytes.size > 15 * 1024 * 1024) {
            _importState.value = ImportUiState(
                status = ImportPipelineStatus.FAILED,
                fileName = fileName,
                accountId = account.id,
                error = "File exceeds the 15 MB limit."
            )
            return
        }
        _importState.value = ImportUiState(
            status = ImportPipelineStatus.PARSING,
            fileName = fileName,
            accountId = account.id,
            message = "Normalizing dates, paise amounts & checking duplicates..."
        )
        viewModelScope.launch {
            val snap = uiState.value
            val result = StatementParser.parseCsv(
                rawBytes = bytes,
                accountId = account.id,
                categories = snap.categories,
                rules = snap.rules,
                existingTransactions = snap.transactions
            )
            if (result.rows.isEmpty()) {
                _importState.value = ImportUiState(
                    status = ImportPipelineStatus.FAILED,
                    fileName = fileName,
                    accountId = account.id,
                    error = "No valid transaction rows found. Ensure the file is a CSV/TSV bank statement with Date, Narration, and Amount/Debit/Credit columns."
                )
            } else {
                _importState.value = ImportUiState(
                    status = ImportPipelineStatus.STAGED,
                    fileName = fileName,
                    fileFormat = result.fileFormat,
                    encoding = result.detectedEncoding,
                    accountId = account.id,
                    stagingRows = result.rows,
                    message = "Parsed ${result.rows.size} rows (${result.detectedEncoding}, '${if (result.detectedDelimiter == '\t') "TAB" else result.detectedDelimiter}')."
                )
            }
        }
    }

    fun rerunLocalCategorizationRules() {
        val current = _importState.value
        if (current.stagingRows.isEmpty()) {
            emitMsg("Load a statement first.")
            return
        }
        val snap = uiState.value
        _importState.value = current.copy(
            status = ImportPipelineStatus.CATEGORIZING,
            error = null,
            message = "Re-evaluating local Tier-1 rules & Tier-2 patterns..."
        )
        val updatedRows = StatementParser.recategorizeRows(
            rows = current.stagingRows,
            categories = snap.categories,
            rules = snap.rules
        )
        val matchedCount = updatedRows.count { !it.needsReview }
        _importState.value = current.copy(
            status = ImportPipelineStatus.STAGED,
            stagingRows = updatedRows,
            error = null,
            message = "Re-applied local rules: $matchedCount of ${updatedRows.size} row(s) auto-categorized."
        )
    }

    fun toggleStagingRowAction(rowId: String) {
        val current = _importState.value
        _importState.value = current.copy(
            stagingRows = current.stagingRows.map { row ->
                if (row.rowId == rowId) {
                    val next = if (row.action == StagingAction.IMPORT) StagingAction.SKIP else StagingAction.IMPORT
                    row.copy(action = next)
                } else row
            }
        )
    }

    fun overrideStagingRowCategory(rowId: String, category: Category) {
        val current = _importState.value
        _importState.value = current.copy(
            stagingRows = current.stagingRows.map { row ->
                if (row.rowId == rowId) {
                    row.copy(
                        categoryId = category.id,
                        categoryName = category.name,
                        confidence = 1.0,
                        needsReview = false
                    )
                } else row
            }
        )
    }

    fun commitStagedImport(account: Account) {
        val current = _importState.value
        val toImportCount = current.stagingRows.count { it.action == StagingAction.IMPORT }
        if (toImportCount == 0) {
            emitMsg("Mark at least one row to IMPORT.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.commitImportBatch(
                fileName = current.fileName.ifBlank { "statement.csv" },
                fileFormat = current.fileFormat,
                account = account,
                rows = current.stagingRows
            ).onSuccess { count ->
                _importState.value = current.copy(
                    status = ImportPipelineStatus.COMMITTED,
                    message = "Committed $count transaction(s) atomically to ${account.name}.",
                    error = null
                )
                emitMsg("Imported $count transactions")
            }.onFailure { e ->
                _importState.value = current.copy(
                    error = "Commit failed: ${e.localizedMessage}"
                )
            }
            _isBusy.value = false
        }
    }

    fun clearImportState() {
        _importState.value = ImportUiState()
    }

    fun loadSampleWorkspace() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.loadSampleWorkspace()
                .onSuccess { emitMsg("Sample portfolio & accounts loaded") }
                .onFailure { emitMsg("Failed to load sample data: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    // ---- Phase 4: Money to Receive & Pay ----
    fun saveCounterpartyEntry(
        existing: CounterpartyEntry?,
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
    ) {
        if (personName.isBlank() || amountPaise <= 0L || !DateHelper.isValidIsoDate(txnDate) || !DateHelper.isValidIsoDate(expectedDueDate)) {
            emitMsg("Enter a valid name, amount > ₹0, and YYYY-MM-DD dates.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveCounterpartyEntry(
                existing = existing,
                direction = direction,
                personName = personName,
                mobileNumber = mobileNumber,
                txnDate = txnDate,
                amountPaise = amountPaise,
                purpose = purpose,
                expectedDueDate = expectedDueDate,
                customReminderDate = customReminderDate,
                autoRemind3Days = autoRemind3Days,
                autoRemindOnDue = autoRemindOnDue,
                receiptUri = receiptUri,
                receiptName = receiptName
            ).onSuccess {
                emitMsg(if (existing == null) "Entry added" else "Entry updated")
            }.onFailure {
                emitMsg("Failed to save entry: ${it.localizedMessage}")
            }
            _isBusy.value = false
        }
    }

    fun deleteCounterpartyEntry(entry: CounterpartyEntry) {
        val snap = uiState.value
        val children = snap.settlements.filter { it.entryId == entry.id }
        val txnMap = snap.transactions.associateBy { it.id }
        viewModelScope.launch {
            repository.deleteCounterpartyEntry(entry.id, children, txnMap)
                .onSuccess { emitMsg("Entry and payment history deleted") }
                .onFailure { emitMsg("Delete failed: ${it.localizedMessage}") }
        }
    }

    fun recordSettlement(
        entry: CounterpartyEntry,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String,
        receiptUri: String?,
        receiptName: String?
    ) {
        if (amountPaise <= 0L || amountPaise > entry.remainingPaise || !DateHelper.isValidIsoDate(paymentDate)) {
            emitMsg("Enter a valid amount up to remaining balance and YYYY-MM-DD date.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.recordSettlement(entry, amountPaise, paymentDate, account, note, receiptUri, receiptName)
                .onSuccess {
                    val remaining = entry.remainingPaise - amountPaise
                    val msg = if (remaining <= 0L) {
                        "${entry.personName} marked Settled"
                    } else {
                        "Payment recorded" + if (account != null) " & synced to ledger" else ""
                    }
                    emitMsg(msg)
                }
                .onFailure { emitMsg("Settlement failed: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun markEntrySettled(entry: CounterpartyEntry, account: Account? = null) {
        val rem = entry.remainingPaise
        if (rem <= 0L) {
            emitMsg("Already settled.")
            return
        }
        recordSettlement(
            entry = entry,
            amountPaise = rem,
            paymentDate = DateHelper.todayIso(),
            account = account,
            note = "Marked as settled in full",
            receiptUri = null,
            receiptName = null
        )
    }

    fun deleteSettlement(settlement: Settlement) {
        val snap = uiState.value
        val parent = snap.counterpartyEntries.firstOrNull { it.id == settlement.entryId }
        val linkedTxn = settlement.ledgerTxnId?.let { tid -> snap.transactions.firstOrNull { it.id == tid } }
        viewModelScope.launch {
            repository.deleteSettlement(settlement, parent, linkedTxn)
                .onSuccess { emitMsg("Payment reversed & balance restored") }
                .onFailure { emitMsg("Could not reverse payment: ${it.localizedMessage}") }
        }
    }

    fun loadSampleReceivePayEntries() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.loadSampleReceivePayEntries()
                .onSuccess { emitMsg("Loaded Naran ₹2,000 example & sample payable") }
                .onFailure { emitMsg("Could not load examples: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    private data class CoreBundle(
        val profile: UserProfile?,
        val accounts: List<Account>,
        val categories: List<Category>,
        val txns: List<TransactionRecord>,
        val budgets: List<Budget>
    )

    private data class Phase4Extras(
        val rules: List<CategorizationRule>,
        val batches: List<ImportBatch>,
        val counterpartyEntries: List<CounterpartyEntry>,
        val settlements: List<Settlement>
    )

    private data class SecondaryBundle(
        val archives: List<MonthlyArchive>,
        val reminders: List<Reminder>,
        val holdings: List<Holding>,
        val cashflows: List<Cashflow>,
        val rules: List<CategorizationRule>,
        val batches: List<ImportBatch>,
        val counterpartyEntries: List<CounterpartyEntry>,
        val settlements: List<Settlement>
    )
}
