package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Account
import com.example.data.model.Budget
import com.example.data.model.Cashflow
import com.example.data.model.CategorizationRule
import com.example.data.model.Category
import com.example.data.model.CounterpartyEntry
import com.example.data.model.Holding
import com.example.data.model.ImportBatch
import com.example.data.model.MonthlyArchive
import com.example.data.model.Reminder
import com.example.data.model.Settlement
import com.example.data.model.TransactionRecord
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface WealthDao {

    // ---- Profile ----
    @Query("SELECT * FROM user_profiles WHERE id = :userId LIMIT 1")
    fun observeProfile(userId: String): Flow<UserProfile?>

    @Query("SELECT * FROM user_profiles WHERE id = :userId LIMIT 1")
    suspend fun getProfile(userId: String): UserProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfile)

    // ---- Categories ----
    @Query("SELECT * FROM categories WHERE userId = :userId")
    fun observeCategories(userId: String): Flow<List<Category>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<Category>)

    // ---- Accounts ----
    @Query("SELECT * FROM accounts WHERE userId = :userId")
    fun observeAccounts(userId: String): Flow<List<Account>>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: String): Account?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: Account)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(accounts: List<Account>)

    @Query("UPDATE accounts SET balancePaise = balancePaise + :deltaPaise, updatedAtMillis = :updatedAt WHERE id = :accountId")
    suspend fun incrementAccountBalance(accountId: String, deltaPaise: Long, updatedAt: Long)

    @Query("DELETE FROM accounts WHERE id = :accountId")
    suspend fun deleteAccountById(accountId: String)

    // ---- Transactions ----
    @Query("SELECT * FROM transactions WHERE userId = :userId")
    fun observeTransactions(userId: String): Flow<List<TransactionRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(txn: TransactionRecord)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(txns: List<TransactionRecord>)

    @Query("DELETE FROM transactions WHERE id = :txnId")
    suspend fun deleteTransactionById(txnId: String)

    // ---- Budgets ----
    @Query("SELECT * FROM budgets WHERE userId = :userId")
    fun observeBudgets(userId: String): Flow<List<Budget>>

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getBudgetById(id: String): Budget?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: Budget)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgets(budgets: List<Budget>)

    @Query("DELETE FROM budgets WHERE id = :budgetId")
    suspend fun deleteBudgetById(budgetId: String)

    // ---- Monthly Archives ----
    @Query("SELECT * FROM monthly_archives WHERE userId = :userId")
    fun observeMonthlyArchives(userId: String): Flow<List<MonthlyArchive>>

    @Query("SELECT * FROM monthly_archives WHERE id = :id LIMIT 1")
    suspend fun getArchiveById(id: String): MonthlyArchive?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArchive(archive: MonthlyArchive)

    // ---- Reminders ----
    @Query("SELECT * FROM reminders WHERE userId = :userId")
    fun observeReminders(userId: String): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getReminderById(id: String): Reminder?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: Reminder)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminders(reminders: List<Reminder>)

    @Query("UPDATE reminders SET paid = :paid, updatedAtMillis = :updatedAt WHERE id = :reminderId")
    suspend fun updateReminderPaid(reminderId: String, paid: Boolean, updatedAt: Long)

    @Query("DELETE FROM reminders WHERE id = :reminderId")
    suspend fun deleteReminderById(reminderId: String)

    // ---- Holdings ----
    @Query("SELECT * FROM holdings WHERE userId = :userId")
    fun observeHoldings(userId: String): Flow<List<Holding>>

    @Query("SELECT * FROM holdings WHERE id = :id LIMIT 1")
    suspend fun getHoldingById(id: String): Holding?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHolding(holding: Holding)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHoldings(holdings: List<Holding>)

    @Query("DELETE FROM holdings WHERE id = :holdingId")
    suspend fun deleteHoldingById(holdingId: String)

    // ---- Cashflows ----
    @Query("SELECT * FROM cashflows WHERE userId = :userId")
    fun observeCashflows(userId: String): Flow<List<Cashflow>>

    @Query("SELECT * FROM cashflows WHERE id = :id LIMIT 1")
    suspend fun getCashflowById(id: String): Cashflow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashflow(cashflow: Cashflow)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashflows(cashflows: List<Cashflow>)

    @Query("DELETE FROM cashflows WHERE id = :cashflowId")
    suspend fun deleteCashflowById(cashflowId: String)

    @Query("DELETE FROM cashflows WHERE holdingId = :holdingId")
    suspend fun deleteCashflowsForHolding(holdingId: String)

    // ---- Categorization Rules ----
    @Query("SELECT * FROM categorization_rules WHERE userId = :userId")
    fun observeRules(userId: String): Flow<List<CategorizationRule>>

    @Query("SELECT * FROM categorization_rules WHERE id = :id LIMIT 1")
    suspend fun getRuleById(id: String): CategorizationRule?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: CategorizationRule)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRules(rules: List<CategorizationRule>)

    @Query("DELETE FROM categorization_rules WHERE id = :ruleId")
    suspend fun deleteRuleById(ruleId: String)

    // ---- Import Batches ----
    @Query("SELECT * FROM import_batches WHERE userId = :userId")
    fun observeImportBatches(userId: String): Flow<List<ImportBatch>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportBatch(batch: ImportBatch)

    // ---- Counterparty Entries & Settlements ----
    @Query("SELECT * FROM counterparty_entries WHERE userId = :userId")
    fun observeCounterpartyEntries(userId: String): Flow<List<CounterpartyEntry>>

    @Query("SELECT * FROM counterparty_entries WHERE id = :id LIMIT 1")
    suspend fun getCounterpartyEntryById(id: String): CounterpartyEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCounterpartyEntry(entry: CounterpartyEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCounterpartyEntries(entries: List<CounterpartyEntry>)

    @Update
    suspend fun updateCounterpartyEntry(entry: CounterpartyEntry)

    @Query("DELETE FROM counterparty_entries WHERE id = :entryId")
    suspend fun deleteCounterpartyEntryById(entryId: String)

    @Query("SELECT * FROM settlements WHERE userId = :userId")
    fun observeSettlements(userId: String): Flow<List<Settlement>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettlement(settlement: Settlement)

    @Query("DELETE FROM settlements WHERE id = :settlementId")
    suspend fun deleteSettlementById(settlementId: String)

    @Query("DELETE FROM settlements WHERE entryId = :entryId")
    suspend fun deleteSettlementsForEntry(entryId: String)
}
