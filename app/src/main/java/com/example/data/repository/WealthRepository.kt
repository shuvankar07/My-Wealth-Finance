package com.example.data.repository

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.core.DateHelper
import com.example.data.local.AppDatabase
import com.example.data.local.LOCAL_VAULT_USER_ID
import com.example.data.local.WealthDao
import com.example.data.model.Account
import com.example.data.model.AccountType
import com.example.data.model.AssetClass
import com.example.data.model.Budget
import com.example.data.model.BudgetProgress
import com.example.data.model.Cashflow
import com.example.data.model.CashflowType
import com.example.data.model.CategorizationRule
import com.example.data.model.Category
import com.example.data.model.CategoryKind
import com.example.data.model.CounterpartyEntry
import com.example.data.model.EntryDirection
import com.example.data.model.Holding
import com.example.data.model.ImportBatch
import com.example.data.model.MonthlyArchive
import com.example.data.model.ReceivePayCalculator
import com.example.data.model.Reminder
import com.example.data.model.ReminderKind
import com.example.data.model.RuleMatchType
import com.example.data.model.Settlement
import com.example.data.model.TransactionRecord
import com.example.data.model.TxnType
import com.example.data.model.UserProfile
import com.example.domain.StagingAction
import com.example.domain.StagingRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID

private const val TAG = "WealthRepo"

class WealthRepository(
    private val db: AppDatabase,
    private val dao: WealthDao = db.wealthDao(),
    private val localUserId: String = LOCAL_VAULT_USER_ID
) {
    constructor(context: Context) : this(AppDatabase.getInstance(context))

    private fun newId(): String = UUID.randomUUID().toString()
    fun goalRepository(userId: String = localUserId): GoalRepository = GoalRepository(db, userId)

    fun observeProfile(userId: String = localUserId): Flow<UserProfile?> = dao.observeProfile(userId)
    fun observeAccounts(userId: String = localUserId): Flow<List<Account>> = dao.observeAccounts(userId)
    fun observeCategories(userId: String = localUserId): Flow<List<Category>> = dao.observeCategories(userId)
    fun observeTransactions(userId: String = localUserId): Flow<List<TransactionRecord>> = dao.observeTransactions(userId)
    fun observeBudgets(userId: String = localUserId): Flow<List<Budget>> = dao.observeBudgets(userId)
    fun observeMonthlyArchives(userId: String = localUserId): Flow<List<MonthlyArchive>> = dao.observeMonthlyArchives(userId)
    fun observeReminders(userId: String = localUserId): Flow<List<Reminder>> = dao.observeReminders(userId)
    fun observeHoldings(userId: String = localUserId): Flow<List<Holding>> = dao.observeHoldings(userId)
    fun observeCashflows(userId: String = localUserId): Flow<List<Cashflow>> = dao.observeCashflows(userId)
    fun observeRules(userId: String = localUserId): Flow<List<CategorizationRule>> = dao.observeRules(userId)
    fun observeImportBatches(userId: String = localUserId): Flow<List<ImportBatch>> = dao.observeImportBatches(userId)
    fun observeCounterpartyEntries(userId: String = localUserId): Flow<List<CounterpartyEntry>> = dao.observeCounterpartyEntries(userId)
    fun observeSettlements(userId: String = localUserId): Flow<List<Settlement>> = dao.observeSettlements(userId)

    // ---- Profile & Security Bootstrap ----
    suspend fun ensureProfileAndCategories(displayName: String = "My Wealth Vault", email: String = ""): Result<Unit> = runCatchingLogged("bootstrap") {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existing = dao.getProfile(localUserId)
            if (existing == null) {
                dao.upsertProfile(
                    UserProfile(
                        id = localUserId,
                        userId = localUserId,
                        displayName = displayName.ifBlank { "My Wealth Vault" }.take(80),
                        email = email.take(120),
                        hideAmounts = false,
                        appLockEnabled = false,
                        biometricEnabled = false,
                        darkMode = "SYSTEM",
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            }
            // Always ensure default categories exist
            val seeded = defaultCategories().map { (id, name, kind, icon, hex) ->
                Category(
                    id = id,
                    userId = localUserId,
                    name = name,
                    kind = kind.name,
                    iconKey = icon,
                    colorHex = hex,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            }
            dao.upsertCategories(seeded)
        }
    }

    suspend fun updateProfilePreferences(updates: (UserProfile) -> UserProfile): Result<Unit> = runCatchingLogged("updateProfile") {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfile(localUserId) ?: UserProfile(
                id = localUserId,
                userId = localUserId,
                displayName = "My Wealth Vault",
                createdAtMillis = now,
                updatedAtMillis = now
            )
            dao.upsertProfile(updates(current).copy(id = localUserId, userId = localUserId, updatedAtMillis = now))
        }
    }

    // ---- Accounts ----
    suspend fun saveAccount(
        existingId: String?,
        name: String,
        type: AccountType,
        institution: String,
        accountLast4: String,
        balancePaise: Long,
        liability: Boolean,
        colorKey: String
    ): Result<Unit> = runCatchingLogged("saveAccount") {
        val now = System.currentTimeMillis()
        val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
        val existing = existingId?.takeIf { it.isNotBlank() }?.let { dao.getAccountById(it) }
        dao.upsertAccount(
            Account(
                id = id,
                userId = localUserId,
                name = name.trim().take(60),
                type = type.name,
                institution = institution.trim().take(60),
                accountLast4 = accountLast4.filter { it.isDigit() }.takeLast(4),
                balancePaise = balancePaise,
                liability = liability,
                colorKey = colorKey.take(24),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> = runCatchingLogged("deleteAccount") {
        dao.deleteAccountById(accountId)
    }

    // ---- Transactions (atomic balance updates & reversal) ----
    suspend fun saveTransaction(
        existing: TransactionRecord?,
        txnDate: String,
        type: TxnType,
        amountPaise: Long,
        account: Account,
        category: Category,
        merchant: String,
        note: String,
        utrRrn: String? = null
    ): Result<Unit> {
        require(amountPaise > 0L) { "Amount must be greater than zero." }
        return runCatchingLogged("saveTransaction") {
            val now = System.currentTimeMillis()
            val id = existing?.id?.takeIf { it.isNotBlank() } ?: newId()
            val monthKey = txnDate.take(7)

            db.withTransaction {
                if (existing != null && existing.txnType != TxnType.TRANSFER) {
                    val reverseDelta = if (existing.txnType == TxnType.INCOME) -existing.amountPaise else existing.amountPaise
                    dao.incrementAccountBalance(existing.accountId, reverseDelta, now)
                }
                val newDelta = if (type == TxnType.INCOME) amountPaise else -amountPaise
                dao.incrementAccountBalance(account.id, newDelta, now)

                dao.upsertTransaction(
                    TransactionRecord(
                        id = id,
                        userId = localUserId,
                        txnDate = txnDate,
                        monthKey = monthKey,
                        type = type.name,
                        amountPaise = amountPaise,
                        accountId = account.id,
                        accountName = account.name.take(60),
                        categoryId = category.id,
                        categoryName = category.name.take(40),
                        merchant = merchant.trim().take(100),
                        note = note.trim().take(240),
                        utrRrn = utrRrn?.trim()?.takeIf { it.isNotBlank() }?.take(64) ?: existing?.utrRrn,
                        importBatchId = existing?.importBatchId,
                        dedupHash = existing?.dedupHash,
                        createdAtMillis = existing?.createdAtMillis ?: now,
                        updatedAtMillis = now
                    )
                )
            }
        }
    }

    suspend fun createTransfer(
        txnDate: String,
        amountPaise: Long,
        fromAccount: Account,
        toAccount: Account,
        note: String
    ): Result<Unit> {
        require(amountPaise > 0L) { "Amount must be greater than zero." }
        require(fromAccount.id != toAccount.id) { "Choose two different accounts." }
        return runCatchingLogged("createTransfer") {
            val now = System.currentTimeMillis()
            val groupId = "trf_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val monthKey = txnDate.take(7)
            val cleanNote = note.trim().take(240)

            db.withTransaction {
                dao.incrementAccountBalance(fromAccount.id, -amountPaise, now)
                dao.incrementAccountBalance(toAccount.id, amountPaise, now)
                dao.upsertTransactions(
                    listOf(
                        TransactionRecord(
                            id = newId(),
                            userId = localUserId,
                            txnDate = txnDate,
                            monthKey = monthKey,
                            type = TxnType.TRANSFER.name,
                            amountPaise = amountPaise,
                            accountId = fromAccount.id,
                            accountName = fromAccount.name.take(60),
                            toAccountId = toAccount.id,
                            toAccountName = toAccount.name.take(60),
                            transferGroupId = groupId,
                            transferSide = "DEBIT",
                            categoryId = "cat_transfer",
                            categoryName = "Transfer",
                            merchant = "To ${toAccount.name}".take(100),
                            note = cleanNote,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        ),
                        TransactionRecord(
                            id = newId(),
                            userId = localUserId,
                            txnDate = txnDate,
                            monthKey = monthKey,
                            type = TxnType.TRANSFER.name,
                            amountPaise = amountPaise,
                            accountId = toAccount.id,
                            accountName = toAccount.name.take(60),
                            toAccountId = fromAccount.id,
                            toAccountName = fromAccount.name.take(60),
                            transferGroupId = groupId,
                            transferSide = "CREDIT",
                            categoryId = "cat_transfer",
                            categoryName = "Transfer",
                            merchant = "From ${fromAccount.name}".take(100),
                            note = cleanNote,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                )
            }
        }
    }

    suspend fun deleteTransaction(txn: TransactionRecord, linkedPartner: TransactionRecord? = null): Result<Unit> =
        runCatchingLogged("deleteTransaction") {
            val now = System.currentTimeMillis()
            db.withTransaction {
                if (txn.txnType == TxnType.TRANSFER) {
                    val delta = if (txn.transferSide == "DEBIT") txn.amountPaise else -txn.amountPaise
                    dao.incrementAccountBalance(txn.accountId, delta, now)
                    dao.deleteTransactionById(txn.id)
                    if (linkedPartner != null) {
                        val pDelta = if (linkedPartner.transferSide == "DEBIT") linkedPartner.amountPaise else -linkedPartner.amountPaise
                        dao.incrementAccountBalance(linkedPartner.accountId, pDelta, now)
                        dao.deleteTransactionById(linkedPartner.id)
                    }
                } else {
                    val reverseDelta = if (txn.txnType == TxnType.INCOME) -txn.amountPaise else txn.amountPaise
                    dao.incrementAccountBalance(txn.accountId, reverseDelta, now)
                    dao.deleteTransactionById(txn.id)
                }
            }
        }

    // ---- Budgets & Rollover Archives ----
    suspend fun saveBudget(
        existingId: String?,
        monthKey: String,
        category: Category,
        baseLimitPaise: Long,
        carryForwardPaise: Long,
        recurring: Boolean,
        carryForwardEnabled: Boolean
    ): Result<Unit> = runCatchingLogged("saveBudget") {
        val now = System.currentTimeMillis()
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "${monthKey}_${category.id}"
        val existing = dao.getBudgetById(docId)
        dao.upsertBudget(
            Budget(
                id = docId,
                userId = localUserId,
                monthKey = existing?.monthKey ?: monthKey,
                categoryId = existing?.categoryId ?: category.id,
                categoryName = category.name.take(40),
                baseLimitPaise = baseLimitPaise.coerceAtLeast(0L),
                carryForwardPaise = carryForwardPaise,
                recurring = recurring,
                carryForwardEnabled = carryForwardEnabled,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteBudget(budgetId: String): Result<Unit> = runCatchingLogged("deleteBudget") {
        dao.deleteBudgetById(budgetId)
    }

    suspend fun rolloverBudgetsToNextMonth(
        sourceMonthKey: String,
        budgetProgressList: List<BudgetProgress>,
        incomePaise: Long,
        expensePaise: Long,
        netWorthPaise: Long,
        existingNextMonthCategoryIds: Set<String>
    ): Result<String> = runCatchingLogged("rolloverBudgets") {
        val now = System.currentTimeMillis()
        val nextMonthKey = DateHelper.shiftMonthKey(sourceMonthKey, 1)
        val totalBudgeted = budgetProgressList.sumOf { it.effectiveLimitPaise }
        val totalSpent = budgetProgressList.sumOf { it.spentPaise }
        var totalCarryNext = 0L

        db.withTransaction {
            val archiveAlreadyExists = dao.getArchiveById(sourceMonthKey) != null
            val nextBudgets = mutableListOf<Budget>()
            budgetProgressList.filter { it.budget.recurring }.forEach { bp ->
                val carryNext = if (bp.budget.carryForwardEnabled) bp.remainingPaise else 0L
                totalCarryNext += carryNext
                if (bp.budget.categoryId !in existingNextMonthCategoryIds) {
                    nextBudgets.add(
                        Budget(
                            id = "${nextMonthKey}_${bp.budget.categoryId}",
                            userId = localUserId,
                            monthKey = nextMonthKey,
                            categoryId = bp.budget.categoryId,
                            categoryName = bp.budget.categoryName.take(40),
                            baseLimitPaise = bp.budget.baseLimitPaise,
                            carryForwardPaise = carryNext,
                            recurring = true,
                            carryForwardEnabled = bp.budget.carryForwardEnabled,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                }
            }
            if (nextBudgets.isNotEmpty()) dao.upsertBudgets(nextBudgets)

            if (!archiveAlreadyExists) {
                val netSavings = incomePaise - expensePaise
                val savingsRate = if (incomePaise > 0L) (netSavings.toDouble() / incomePaise.toDouble()) * 100.0 else 0.0
                dao.upsertArchive(
                    MonthlyArchive(
                        id = sourceMonthKey,
                        userId = localUserId,
                        monthKey = sourceMonthKey,
                        incomePaise = incomePaise,
                        expensePaise = expensePaise,
                        netSavingsPaise = netSavings,
                        savingsRatePct = savingsRate,
                        netWorthPaise = netWorthPaise,
                        totalBudgetedPaise = totalBudgeted,
                        totalSpentPaise = totalSpent,
                        totalCarryForwardNextPaise = totalCarryNext,
                        budgetCount = budgetProgressList.size.toLong(),
                        createdAtMillis = now
                    )
                )
            }
        }
        nextMonthKey
    }

    // ---- Reminders ----
    suspend fun saveReminder(
        existingId: String?,
        title: String,
        kind: ReminderKind,
        amountPaise: Long,
        dueDate: String,
        paid: Boolean,
        note: String
    ): Result<Unit> = runCatchingLogged("saveReminder") {
        val now = System.currentTimeMillis()
        val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
        val existing = existingId?.takeIf { it.isNotBlank() }?.let { dao.getReminderById(it) }
        dao.upsertReminder(
            Reminder(
                id = id,
                userId = localUserId,
                title = title.trim().take(80),
                kind = kind.name,
                amountPaise = amountPaise.coerceAtLeast(0L),
                dueDate = dueDate,
                paid = paid,
                note = note.trim().take(200),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun toggleReminderPaid(reminderId: String, paid: Boolean): Result<Unit> = runCatchingLogged("toggleReminder") {
        dao.updateReminderPaid(reminderId, paid, System.currentTimeMillis())
    }

    suspend fun deleteReminder(reminderId: String): Result<Unit> = runCatchingLogged("deleteReminder") {
        dao.deleteReminderById(reminderId)
    }

    // ---- Holdings & Cashflows ----
    suspend fun saveHolding(
        existingId: String?,
        assetClass: AssetClass,
        symbolOrIsin: String,
        name: String,
        quantity: Double,
        avgCostPaise: Long,
        currentValuePaise: Long,
        maturityDate: String?,
        interestRateBps: Long,
        lastValuedDate: String
    ): Result<String> = runCatchingLogged("saveHolding") {
        val now = System.currentTimeMillis()
        val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
        val existing = existingId?.takeIf { it.isNotBlank() }?.let { dao.getHoldingById(it) }
        val validMaturity = maturityDate?.trim()?.takeIf { DateHelper.isValidIsoDate(it) }
        dao.upsertHolding(
            Holding(
                id = id,
                userId = localUserId,
                assetClass = assetClass.name,
                symbolOrIsin = symbolOrIsin.trim().take(40),
                name = name.trim().take(80),
                quantity = quantity.coerceAtLeast(0.0),
                avgCostPaise = avgCostPaise.coerceAtLeast(0L),
                currentValuePaise = currentValuePaise.coerceAtLeast(0L),
                maturityDate = validMaturity,
                interestRateBps = interestRateBps.coerceIn(0L, 5000L),
                lastValuedDate = lastValuedDate,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
        id
    }

    suspend fun deleteHolding(holdingId: String, @Suppress("UNUSED_PARAMETER") childCashflows: List<Cashflow>): Result<Unit> =
        runCatchingLogged("deleteHolding") {
            db.withTransaction {
                dao.deleteCashflowsForHolding(holdingId)
                dao.deleteHoldingById(holdingId)
            }
        }

    suspend fun saveCashflow(
        existingId: String?,
        holdingId: String,
        flowDate: String,
        flowType: CashflowType,
        signedAmountPaise: Long,
        units: Double,
        navOrPricePaise: Long,
        note: String
    ): Result<Unit> {
        require(signedAmountPaise != 0L) { "Cashflow amount cannot be zero." }
        return runCatchingLogged("saveCashflow") {
            val now = System.currentTimeMillis()
            val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
            val existing = existingId?.takeIf { it.isNotBlank() }?.let { dao.getCashflowById(it) }
            dao.upsertCashflow(
                Cashflow(
                    id = id,
                    userId = localUserId,
                    holdingId = holdingId,
                    flowDate = flowDate,
                    flowType = flowType.name,
                    amountPaise = signedAmountPaise,
                    units = units.coerceAtLeast(0.0),
                    navOrPricePaise = navOrPricePaise.coerceAtLeast(0L),
                    note = note.trim().take(160),
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun deleteCashflow(cashflowId: String): Result<Unit> = runCatchingLogged("deleteCashflow") {
        dao.deleteCashflowById(cashflowId)
    }

    // ---- Categorization Rules (Tier 1) ----
    suspend fun saveRule(
        existingId: String?,
        pattern: String,
        matchType: RuleMatchType,
        category: Category,
        priority: Long
    ): Result<Unit> = runCatchingLogged("saveRule") {
        val now = System.currentTimeMillis()
        val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
        val existing = existingId?.takeIf { it.isNotBlank() }?.let { dao.getRuleById(it) }
        dao.upsertRule(
            CategorizationRule(
                id = id,
                userId = localUserId,
                pattern = pattern.trim().take(120),
                matchType = matchType.name,
                categoryId = category.id,
                categoryName = category.name.take(40),
                priority = priority.coerceIn(1L, 1000L),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteRule(ruleId: String): Result<Unit> = runCatchingLogged("deleteRule") {
        dao.deleteRuleById(ruleId)
    }

    // ---- Atomic Bank Statement Commit ----
    suspend fun commitImportBatch(
        fileName: String,
        fileFormat: String,
        account: Account,
        rows: List<StagingRow>
    ): Result<Int> = runCatchingLogged("commitImportBatch") {
        val now = System.currentTimeMillis()
        val toImport = rows.filter { it.action == StagingAction.IMPORT && it.amountPaise != 0L }
        val skippedCount = rows.size - toImport.size
        val reviewCount = toImport.count { it.needsReview }
        val batchId = newId()
        val netDeltaPaise = toImport.sumOf { it.amountPaise }

        db.withTransaction {
            dao.upsertImportBatch(
                ImportBatch(
                    id = batchId,
                    userId = localUserId,
                    fileName = fileName.take(140),
                    fileFormat = fileFormat,
                    accountId = account.id,
                    accountName = account.name.take(60),
                    status = "COMMITTED",
                    totalRows = rows.size.toLong(),
                    importedRows = toImport.size.toLong(),
                    skippedRows = skippedCount.toLong(),
                    reviewRows = reviewCount.toLong(),
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            val records = toImport.map { row ->
                val type = if (row.amountPaise >= 0) TxnType.INCOME else TxnType.EXPENSE
                TransactionRecord(
                    id = newId(),
                    userId = localUserId,
                    txnDate = row.txDate,
                    monthKey = row.txDate.take(7),
                    type = type.name,
                    amountPaise = kotlin.math.abs(row.amountPaise),
                    accountId = account.id,
                    accountName = account.name.take(60),
                    categoryId = row.categoryId,
                    categoryName = row.categoryName.take(40),
                    merchant = row.merchantName.take(100),
                    note = row.rawNarration.take(240),
                    utrRrn = row.utrRrn?.take(64),
                    importBatchId = batchId,
                    dedupHash = row.dedupHash.take(64),
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            }
            if (records.isNotEmpty()) dao.upsertTransactions(records)
            if (netDeltaPaise != 0L) {
                dao.incrementAccountBalance(account.id, netDeltaPaise, now)
            }
        }
        toImport.size
    }

    // ---- Phase 4: Money to Receive & Pay ----
    suspend fun saveCounterpartyEntry(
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
    ): Result<String> {
        require(amountPaise > 0L) { "Amount must be greater than zero." }
        return runCatchingLogged("saveCounterpartyEntry") {
            val now = System.currentTimeMillis()
            val id = existing?.id?.takeIf { it.isNotBlank() } ?: newId()
            val today = DateHelper.todayIso()
            val cleanMobile = mobileNumber?.trim()?.takeIf { it.isNotBlank() }?.take(20)
            val cleanCustomDate = customReminderDate?.trim()?.takeIf { DateHelper.isValidIsoDate(it) }
            val cleanReceiptUri = receiptUri?.trim()?.takeIf { it.isNotBlank() }?.take(500)
            val cleanReceiptName = receiptName?.trim()?.takeIf { it.isNotBlank() }?.take(140)
            val settled = existing?.settledPaise?.coerceAtMost(amountPaise) ?: 0L
            val computedStatus = ReceivePayCalculator.computeStatus(
                amountPaise = amountPaise,
                settledPaise = settled,
                expectedDueDate = expectedDueDate,
                todayIso = today
            )

            dao.upsertCounterpartyEntry(
                CounterpartyEntry(
                    id = id,
                    userId = localUserId,
                    direction = direction.name,
                    personName = personName.trim().take(80),
                    mobileNumber = cleanMobile,
                    txnDate = txnDate,
                    amountPaise = amountPaise,
                    settledPaise = settled,
                    purpose = purpose.trim().take(180),
                    expectedDueDate = expectedDueDate,
                    customReminderDate = cleanCustomDate,
                    autoRemind3Days = autoRemind3Days,
                    autoRemindOnDue = autoRemindOnDue,
                    status = computedStatus.name,
                    receiptUri = cleanReceiptUri,
                    receiptName = cleanReceiptName,
                    linkedAccountId = existing?.linkedAccountId,
                    ledgerSynced = existing?.ledgerSynced ?: false,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
            )
            id
        }
    }

    suspend fun deleteCounterpartyEntry(
        entryId: String,
        childSettlements: List<Settlement>,
        linkedLedgerTxns: Map<String, TransactionRecord>
    ): Result<Unit> = runCatchingLogged("deleteCounterpartyEntry") {
        val now = System.currentTimeMillis()
        db.withTransaction {
            childSettlements.forEach { st ->
                val txnId = st.ledgerTxnId
                if (!txnId.isNullOrBlank()) {
                    val txn = linkedLedgerTxns[txnId]
                    if (txn != null) {
                        val reverseDelta = if (txn.transferSide == "CREDIT") -txn.amountPaise else txn.amountPaise
                        dao.incrementAccountBalance(txn.accountId, reverseDelta, now)
                        dao.deleteTransactionById(txn.id)
                    }
                }
            }
            dao.deleteSettlementsForEntry(entryId)
            dao.deleteCounterpartyEntryById(entryId)
        }
    }

    suspend fun recordSettlement(
        entry: CounterpartyEntry,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String,
        receiptUri: String?,
        receiptName: String?
    ): Result<Unit> {
        require(amountPaise > 0L) { "Settlement amount must be greater than zero." }
        require(amountPaise <= entry.remainingPaise) { "Amount exceeds remaining balance." }
        return runCatchingLogged("recordSettlement") {
            val now = System.currentTimeMillis()
            val settlementId = newId()
            val ledgerTxnId = if (account != null) newId() else null
            val newSettledPaise = (entry.settledPaise + amountPaise).coerceAtMost(entry.amountPaise)
            val newStatus = ReceivePayCalculator.computeStatus(
                amountPaise = entry.amountPaise,
                settledPaise = newSettledPaise,
                expectedDueDate = entry.expectedDueDate,
                todayIso = DateHelper.todayIso()
            )
            val cleanReceiptUri = receiptUri?.trim()?.takeIf { it.isNotBlank() }?.take(500)
            val cleanReceiptName = receiptName?.trim()?.takeIf { it.isNotBlank() }?.take(140)

            db.withTransaction {
                if (account != null && ledgerTxnId != null) {
                    val isReceive = entry.isReceivable
                    val balanceDelta = if (isReceive) amountPaise else -amountPaise
                    val transferSide = if (isReceive) "CREDIT" else "DEBIT"
                    val directionNote = if (isReceive) {
                        "Collected from ${entry.personName}"
                    } else {
                        "Paid to ${entry.personName}"
                    }
                    dao.incrementAccountBalance(account.id, balanceDelta, now)
                    dao.upsertTransaction(
                        TransactionRecord(
                            id = ledgerTxnId,
                            userId = localUserId,
                            txnDate = paymentDate,
                            monthKey = paymentDate.take(7),
                            type = TxnType.TRANSFER.name,
                            amountPaise = amountPaise,
                            accountId = account.id,
                            accountName = account.name.take(60),
                            transferGroupId = "stl_${settlementId.take(18)}",
                            transferSide = transferSide,
                            categoryId = "cat_transfer",
                            categoryName = "Settlement",
                            merchant = "Settlement: ${entry.personName}".take(100),
                            note = note.ifBlank { entry.purpose.ifBlank { directionNote } }.take(240),
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                }

                dao.upsertSettlement(
                    Settlement(
                        id = settlementId,
                        userId = localUserId,
                        entryId = entry.id,
                        direction = entry.direction,
                        personName = entry.personName.take(80),
                        amountPaise = amountPaise,
                        paymentDate = paymentDate,
                        accountId = account?.id,
                        accountName = account?.name?.take(60),
                        note = note.trim().take(200),
                        receiptUri = cleanReceiptUri,
                        receiptName = cleanReceiptName,
                        ledgerTxnId = ledgerTxnId,
                        createdAtMillis = now
                    )
                )

                val currentEntry = dao.getCounterpartyEntryById(entry.id) ?: entry
                dao.updateCounterpartyEntry(
                    currentEntry.copy(
                        settledPaise = newSettledPaise,
                        status = newStatus.name,
                        linkedAccountId = account?.id ?: currentEntry.linkedAccountId,
                        ledgerSynced = currentEntry.ledgerSynced || account != null,
                        updatedAtMillis = now
                    )
                )
            }
        }
    }

    suspend fun deleteSettlement(
        settlement: Settlement,
        parentEntry: CounterpartyEntry?,
        linkedTxn: TransactionRecord?
    ): Result<Unit> = runCatchingLogged("deleteSettlement") {
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.deleteSettlementById(settlement.id)
            if (parentEntry != null) {
                val revertedSettled = (parentEntry.settledPaise - settlement.amountPaise).coerceAtLeast(0L)
                val newStatus = ReceivePayCalculator.computeStatus(
                    amountPaise = parentEntry.amountPaise,
                    settledPaise = revertedSettled,
                    expectedDueDate = parentEntry.expectedDueDate,
                    todayIso = DateHelper.todayIso()
                )
                val latest = dao.getCounterpartyEntryById(parentEntry.id) ?: parentEntry
                dao.updateCounterpartyEntry(
                    latest.copy(
                        settledPaise = revertedSettled,
                        status = newStatus.name,
                        updatedAtMillis = now
                    )
                )
            }
            if (linkedTxn != null) {
                val reverseDelta = if (linkedTxn.transferSide == "CREDIT") -linkedTxn.amountPaise else linkedTxn.amountPaise
                dao.incrementAccountBalance(linkedTxn.accountId, reverseDelta, now)
                dao.deleteTransactionById(linkedTxn.id)
            }
        }
    }

    // ---- Explicit user-triggered sample workspace loaders ----
    suspend fun loadSampleWorkspace(): Result<Unit> = runCatchingLogged("loadSampleWorkspace") {
        val now = System.currentTimeMillis()
        val month = DateHelper.currentMonthKey()
        val today = DateHelper.todayIso()

        db.withTransaction {
            dao.upsertAccounts(
                listOf(
                    Account(
                        id = "sample_hdfc", userId = localUserId, name = "HDFC Salary",
                        type = AccountType.BANK.name, institution = "HDFC Bank", accountLast4 = "4821",
                        balancePaise = 42500000L, liability = false, colorKey = "navy",
                        createdAtMillis = now, updatedAtMillis = now
                    ),
                    Account(
                        id = "sample_icici_cc", userId = localUserId, name = "ICICI Amazon Pay",
                        type = AccountType.CREDIT_CARD.name, institution = "ICICI Bank", accountLast4 = "9012",
                        balancePaise = -3420000L, liability = true, colorKey = "coral",
                        createdAtMillis = now, updatedAtMillis = now
                    ),
                    Account(
                        id = "sample_cash", userId = localUserId, name = "Cash Wallet",
                        type = AccountType.CASH.name, institution = "On Hand", accountLast4 = "",
                        balancePaise = 1250000L, liability = false, colorKey = "teal",
                        createdAtMillis = now, updatedAtMillis = now
                    )
                )
            )

            dao.upsertTransactions(
                listOf(
                    TransactionRecord("sample_tx_1", localUserId, "$month-01", month, TxnType.INCOME.name, 18500000L, "sample_hdfc", "HDFC Salary", categoryId = "cat_salary", categoryName = "Salary", merchant = "Acme Tech India", note = "Monthly salary", createdAtMillis = now, updatedAtMillis = now),
                    TransactionRecord("sample_tx_2", localUserId, "$month-03", month, TxnType.EXPENSE.name, 3200000L, "sample_hdfc", "HDFC Salary", categoryId = "cat_rent", categoryName = "Rent", merchant = "Prestige Heights", note = "Flat rent", createdAtMillis = now, updatedAtMillis = now),
                    TransactionRecord("sample_tx_3", localUserId, "$month-07", month, TxnType.EXPENSE.name, 845000L, "sample_hdfc", "HDFC Salary", categoryId = "cat_groceries", categoryName = "Groceries", merchant = "Blinkit & DMart", note = "Monthly pantry", createdAtMillis = now, updatedAtMillis = now),
                    TransactionRecord("sample_tx_4", localUserId, "$month-10", month, TxnType.EXPENSE.name, 420000L, "sample_hdfc", "HDFC Salary", categoryId = "cat_utilities", categoryName = "Utilities", merchant = "BESCOM + ACT", note = "Power & Fiber", createdAtMillis = now, updatedAtMillis = now),
                    TransactionRecord("sample_tx_5", localUserId, "$month-14", month, TxnType.EXPENSE.name, 610000L, "sample_hdfc", "HDFC Salary", categoryId = "cat_dining", categoryName = "Dining", merchant = "Swiggy & Cafe", note = "Team dinner", createdAtMillis = now, updatedAtMillis = now)
                )
            )

            dao.upsertBudgets(
                listOf(
                    Budget("${month}_cat_groceries", localUserId, month, "cat_groceries", "Groceries", 1000000L, 150000L, true, true, now, now),
                    Budget("${month}_cat_dining", localUserId, month, "cat_dining", "Dining", 600000L, -50000L, true, true, now, now),
                    Budget("${month}_cat_utilities", localUserId, month, "cat_utilities", "Utilities", 500000L, 80000L, true, true, now, now),
                    Budget("${month}_cat_rent", localUserId, month, "cat_rent", "Rent", 3200000L, 0L, true, true, now, now)
                )
            )

            dao.upsertReminders(
                listOf(
                    Reminder("sample_rem_1", localUserId, "PPFAS Flexi Cap SIP", ReminderKind.SIP.name, 2500000L, DateHelper.addDaysIso(today, 2), false, "Auto-debit via NACH", now, now),
                    Reminder("sample_rem_2", localUserId, "ICICI Credit Card Bill", ReminderKind.BILL.name, 3420000L, DateHelper.addDaysIso(today, 5), false, "Total due statement", now, now),
                    Reminder("sample_rem_3", localUserId, "SBI 1-Yr FD Maturity", ReminderKind.FD_MATURITY.name, 21450000L, DateHelper.addDaysIso(today, 6), false, "Review renewal rate", now, now)
                )
            )

            dao.upsertHoldings(
                listOf(
                    Holding("sample_h_mf", localUserId, AssetClass.MUTUAL_FUND.name, "INF879O01027", "Parag Parikh Flexi Cap Direct", 812.45, 68000L, 69450000L, null, 0L, today, now, now),
                    Holding("sample_h_eq", localUserId, AssetClass.STOCK.name, "NSE:HDFCBANK", "HDFC Bank Ltd", 120.0, 152500L, 21600000L, null, 0L, today, now, now),
                    Holding("sample_h_ppf", localUserId, AssetClass.PPF.name, "PPF-SBI", "Public Provident Fund", 1.0, 30000000L, 35600000L, null, 710L, today, now, now),
                    Holding("sample_h_gold", localUserId, AssetClass.GOLD.name, "SGB2029", "Sovereign Gold Bond", 20.0, 615000L, 16400000L, null, 250L, today, now, now)
                )
            )

            dao.upsertCashflows(
                listOf(
                    Cashflow("sample_cf_1", localUserId, "sample_h_mf", "2024-06-10", CashflowType.BUY.name, -18000000L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_2", localUserId, "sample_h_mf", "2025-01-10", CashflowType.SIP.name, -18000000L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_3", localUserId, "sample_h_mf", "2025-09-10", CashflowType.SIP.name, -19246600L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_4", localUserId, "sample_h_eq", "2024-08-15", CashflowType.BUY.name, -18300000L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_5", localUserId, "sample_h_eq", "2025-07-20", CashflowType.DIVIDEND.name, 234000L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_6", localUserId, "sample_h_ppf", "2024-04-05", CashflowType.DEPOSIT.name, -15000000L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_7", localUserId, "sample_h_ppf", "2025-04-05", CashflowType.DEPOSIT.name, -15000000L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_8", localUserId, "sample_h_gold", "2024-10-01", CashflowType.BUY.name, -12300000L, 0.0, 0L, "Sample cashflow", now, now),
                    Cashflow("sample_cf_9", localUserId, "sample_h_gold", "2025-10-01", CashflowType.INTEREST.name, 307500L, 0.0, 0L, "Sample cashflow", now, now)
                )
            )

            dao.upsertRule(
                CategorizationRule(
                    id = "sample_rule_1",
                    userId = localUserId,
                    pattern = "BLUE TOKAI",
                    matchType = RuleMatchType.CONTAINS.name,
                    categoryId = "cat_dining",
                    categoryName = "Dining",
                    priority = 10L,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun loadSampleReceivePayEntries(): Result<Unit> = runCatchingLogged("loadSampleReceivePay") {
        val now = System.currentTimeMillis()
        val today = DateHelper.todayIso()
        dao.upsertCounterpartyEntries(
            listOf(
                CounterpartyEntry(
                    id = "sample_rp_naran",
                    userId = localUserId,
                    direction = EntryDirection.RECEIVABLE.name,
                    personName = "Naran",
                    mobileNumber = "+91 9876543210",
                    txnDate = today,
                    amountPaise = 200000L,
                    settledPaise = 0L,
                    purpose = "Electricity Bill",
                    expectedDueDate = DateHelper.addDaysIso(today, 3),
                    customReminderDate = DateHelper.addDaysIso(today, 1),
                    autoRemind3Days = true,
                    autoRemindOnDue = true,
                    status = "PENDING",
                    ledgerSynced = false,
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                CounterpartyEntry(
                    id = "sample_rp_arjun",
                    userId = localUserId,
                    direction = EntryDirection.PAYABLE.name,
                    personName = "Arjun Verma",
                    txnDate = DateHelper.addDaysIso(today, -10),
                    amountPaise = 450000L,
                    settledPaise = 150000L,
                    purpose = "Weekend trip hotel split",
                    expectedDueDate = DateHelper.addDaysIso(today, -2),
                    autoRemind3Days = true,
                    autoRemindOnDue = true,
                    status = "OVERDUE",
                    ledgerSynced = false,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        )
    }

    private suspend inline fun <T> runCatchingLogged(op: String, block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Local DB operation failed: $op", e)
        Result.failure(e)
    }

    private data class SeedCategory(
        val id: String, val name: String, val kind: CategoryKind, val icon: String, val hex: String
    )

    private fun defaultCategories() = listOf(
        SeedCategory("cat_salary", "Salary", CategoryKind.INCOME, "payments", "#10B981"),
        SeedCategory("cat_dividends", "Dividends", CategoryKind.INCOME, "trending_up", "#0D9488"),
        SeedCategory("cat_other_income", "Other Income", CategoryKind.INCOME, "add_card", "#38BDF8"),
        SeedCategory("cat_groceries", "Groceries", CategoryKind.EXPENSE, "shopping_basket", "#0D9488"),
        SeedCategory("cat_dining", "Dining", CategoryKind.EXPENSE, "restaurant", "#E76F51"),
        SeedCategory("cat_utilities", "Utilities", CategoryKind.EXPENSE, "bolt", "#F59E0B"),
        SeedCategory("cat_rent", "Rent", CategoryKind.EXPENSE, "home", "#102B46"),
        SeedCategory("cat_investments", "Investments", CategoryKind.EXPENSE, "savings", "#D8AC67"),
        SeedCategory("cat_transport", "Transport", CategoryKind.EXPENSE, "directions_car", "#3B82F6"),
        SeedCategory("cat_shopping", "Shopping", CategoryKind.EXPENSE, "shopping_bag", "#EC4899"),
        SeedCategory("cat_healthcare", "Healthcare", CategoryKind.EXPENSE, "local_hospital", "#EF4444"),
        SeedCategory("cat_insurance", "Insurance", CategoryKind.EXPENSE, "shield", "#6366F1"),
        SeedCategory("cat_credit_card", "Credit Card", CategoryKind.EXPENSE, "credit_card", "#F97316"),
        SeedCategory("cat_cash", "Cash Withdrawal", CategoryKind.EXPENSE, "atm", "#64748B"),
        SeedCategory("cat_misc", "Miscellaneous", CategoryKind.EXPENSE, "category", "#94A3B8"),
        SeedCategory("cat_transfer", "Transfer", CategoryKind.TRANSFER, "swap_horiz", "#0D9488")
    )
}
