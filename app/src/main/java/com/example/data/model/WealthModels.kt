package com.example.data.model

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.core.DateHelper

enum class AccountType(val label: String, val defaultLiability: Boolean) {
    BANK("Bank Account", false),
    SAVINGS("Savings", false),
    CASH("Cash", false),
    WALLET("Wallet / UPI", false),
    CREDIT_CARD("Credit Card", true),
    LOAN("Loan / EMI", true);

    companion object {
        fun safeValueOf(raw: String?): AccountType =
            entries.firstOrNull { it.name == raw } ?: BANK
    }
}

enum class CategoryKind(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
    TRANSFER("Transfer");

    companion object {
        fun safeValueOf(raw: String?): CategoryKind =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class TxnType(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
    TRANSFER("Transfer");

    companion object {
        fun safeValueOf(raw: String?): TxnType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class ReminderKind(val label: String) {
    BILL("Bill"),
    SIP("SIP"),
    FD_MATURITY("FD Maturity"),
    EMI("EMI"),
    TAX("Tax"),
    OTHER("Other");

    companion object {
        fun safeValueOf(raw: String?): ReminderKind =
            entries.firstOrNull { it.name == raw } ?: BILL
    }
}

enum class AssetClass(val label: String, val shortLabel: String) {
    STOCK("Equity Stocks", "Stocks"),
    MUTUAL_FUND("Mutual Funds", "MF"),
    FIXED_DEPOSIT("Fixed Deposits", "FD"),
    PPF("Public Provident Fund", "PPF"),
    GOLD("Gold (SGB / ETF / Physical)", "Gold");

    companion object {
        fun safeValueOf(raw: String?): AssetClass =
            entries.firstOrNull { it.name == raw } ?: MUTUAL_FUND
    }
}

enum class CashflowType(val label: String, val defaultOutflow: Boolean) {
    BUY("Buy", true),
    SIP("SIP", true),
    DEPOSIT("Deposit", true),
    SELL("Sell", false),
    DIVIDEND("Dividend", false),
    INTEREST("Interest", false),
    REDEMPTION("Redemption", false),
    MATURITY("Maturity", false);

    companion object {
        fun safeValueOf(raw: String?): CashflowType =
            entries.firstOrNull { it.name == raw } ?: BUY
    }
}

enum class RuleMatchType(val label: String) {
    EXACT("Exact"),
    CONTAINS("Contains"),
    REGEX("Regex");

    companion object {
        fun safeValueOf(raw: String?): RuleMatchType =
            entries.firstOrNull { it.name == raw } ?: CONTAINS
    }
}

@Keep
@Entity(tableName = "user_profiles")
data class UserProfile(
    @PrimaryKey val id: String = "local_vault",
    val userId: String = "local_vault",
    val displayName: String = "Local Vault",
    val email: String = "",
    val hideAmounts: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val darkMode: String = "SYSTEM",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Keep
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val name: String = "",
    val type: String = AccountType.BANK.name,
    val institution: String = "",
    val accountLast4: String = "",
    val balancePaise: Long = 0L,
    val liability: Boolean = false,
    val colorKey: String = "navy",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val accountType: AccountType get() = AccountType.safeValueOf(type)
}

@Keep
@Entity(tableName = "categories")
data class Category(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val name: String = "",
    val kind: String = CategoryKind.EXPENSE.name,
    val iconKey: String = "category",
    val colorHex: String = "#0D9488",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val categoryKind: CategoryKind get() = CategoryKind.safeValueOf(kind)
}

@Keep
@Entity(tableName = "transactions")
data class TransactionRecord(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val txnDate: String = "",
    val monthKey: String = "",
    val type: String = TxnType.EXPENSE.name,
    val amountPaise: Long = 0L,
    val accountId: String = "",
    val accountName: String = "",
    val toAccountId: String? = null,
    val toAccountName: String? = null,
    val transferGroupId: String? = null,
    val transferSide: String? = null,
    val categoryId: String = "",
    val categoryName: String = "",
    val merchant: String = "",
    val note: String = "",
    val utrRrn: String? = null,
    val importBatchId: String? = null,
    val dedupHash: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val txnType: TxnType get() = TxnType.safeValueOf(type)
}

@Keep
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val monthKey: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val baseLimitPaise: Long = 0L,
    val carryForwardPaise: Long = 0L,
    val recurring: Boolean = true,
    val carryForwardEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val effectiveLimitPaise: Long
        get() = (baseLimitPaise + carryForwardPaise).coerceAtLeast(0L)
}

@Keep
@Entity(tableName = "monthly_archives")
data class MonthlyArchive(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val monthKey: String = "",
    val incomePaise: Long = 0L,
    val expensePaise: Long = 0L,
    val netSavingsPaise: Long = 0L,
    val savingsRatePct: Double = 0.0,
    val netWorthPaise: Long = 0L,
    val totalBudgetedPaise: Long = 0L,
    val totalSpentPaise: Long = 0L,
    val totalCarryForwardNextPaise: Long = 0L,
    val budgetCount: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Keep
@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val title: String = "",
    val kind: String = ReminderKind.BILL.name,
    val amountPaise: Long = 0L,
    val dueDate: String = "",
    val paid: Boolean = false,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val reminderKind: ReminderKind get() = ReminderKind.safeValueOf(kind)
}

@Keep
@Entity(tableName = "holdings")
data class Holding(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val assetClass: String = AssetClass.MUTUAL_FUND.name,
    val symbolOrIsin: String = "",
    val name: String = "",
    val quantity: Double = 0.0,
    val avgCostPaise: Long = 0L,
    val currentValuePaise: Long = 0L,
    val maturityDate: String? = null,
    val interestRateBps: Long = 0L,
    val lastValuedDate: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val parsedAssetClass: AssetClass get() = AssetClass.safeValueOf(assetClass)
    val interestRatePct: Double get() = interestRateBps / 100.0
}

@Keep
@Entity(tableName = "cashflows")
data class Cashflow(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val holdingId: String = "",
    val flowDate: String = "",
    val flowType: String = CashflowType.BUY.name,
    val amountPaise: Long = 0L,
    val units: Double = 0.0,
    val navOrPricePaise: Long = 0L,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val parsedFlowType: CashflowType get() = CashflowType.safeValueOf(flowType)
}

@Keep
@Entity(tableName = "categorization_rules")
data class CategorizationRule(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val pattern: String = "",
    val matchType: String = RuleMatchType.CONTAINS.name,
    val categoryId: String = "",
    val categoryName: String = "",
    val priority: Long = 100L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val parsedMatchType: RuleMatchType get() = RuleMatchType.safeValueOf(matchType)
}

@Keep
@Entity(tableName = "import_batches")
data class ImportBatch(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val fileName: String = "",
    val fileFormat: String = "CSV",
    val accountId: String = "",
    val accountName: String = "",
    val status: String = "COMMITTED",
    val totalRows: Long = 0L,
    val importedRows: Long = 0L,
    val skippedRows: Long = 0L,
    val reviewRows: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

// Computed UI Models
data class BudgetProgress(
    val budget: Budget,
    val spentPaise: Long
) {
    val effectiveLimitPaise: Long get() = budget.effectiveLimitPaise
    val remainingPaise: Long get() = effectiveLimitPaise - spentPaise
    val ratio: Float
        get() = if (effectiveLimitPaise <= 0L) {
            if (spentPaise > 0L) 1f else 0f
        } else {
            (spentPaise.toDouble() / effectiveLimitPaise.toDouble()).toFloat()
        }
    val pct: Double
        get() = if (effectiveLimitPaise <= 0L) {
            if (spentPaise > 0L) 100.0 else 0.0
        } else {
            (spentPaise.toDouble() / effectiveLimitPaise.toDouble()) * 100.0
        }
    val isExceeded: Boolean get() = effectiveLimitPaise > 0L && spentPaise > effectiveLimitPaise
    val isWarning: Boolean get() = !isExceeded && ratio >= 0.80f
}

data class DashboardSummary(
    val monthKey: String,
    val netWorthPaise: Long,
    val liquidCashPaise: Long,
    val investmentsValuePaise: Long,
    val liabilitiesPaise: Long,
    val monthlyIncomePaise: Long,
    val monthlyExpensePaise: Long,
    val netSavingsPaise: Long,
    val savingsRatePct: Double,
    val urgentReminders: List<Reminder>,
    val budgetAlerts: List<BudgetProgress>,
    val latestTransactions: List<TransactionRecord>
)

// ---- Phase 4: Money to Receive & Pay ----
enum class EntryDirection(val label: String, val shortLabel: String) {
    RECEIVABLE("Money to Receive", "Receive"),
    PAYABLE("Money to Pay", "Pay");

    companion object {
        fun safeValueOf(raw: String?): EntryDirection =
            entries.firstOrNull { it.name == raw } ?: RECEIVABLE
    }
}

enum class EntryStatus(val label: String) {
    PENDING("Pending"),
    PARTIALLY_SETTLED("Partially Settled"),
    SETTLED("Settled"),
    OVERDUE("Overdue");

    companion object {
        fun safeValueOf(raw: String?): EntryStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ReceivePayAlertType(val label: String, val priority: Int) {
    OVERDUE("Overdue", 0),
    DUE_TODAY("Due Today", 1),
    CUSTOM_REMINDER("Reminder Today", 2),
    DUE_IN_3_DAYS("Due in 3 Days", 3)
}

@Keep
@Entity(tableName = "counterparty_entries")
data class CounterpartyEntry(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val direction: String = EntryDirection.RECEIVABLE.name,
    val personName: String = "",
    val mobileNumber: String? = null,
    val txnDate: String = "",
    val amountPaise: Long = 0L,
    val settledPaise: Long = 0L,
    val purpose: String = "",
    val expectedDueDate: String = "",
    val customReminderDate: String? = null,
    val autoRemind3Days: Boolean = true,
    val autoRemindOnDue: Boolean = true,
    val status: String = EntryStatus.PENDING.name,
    val receiptUri: String? = null,
    val receiptName: String? = null,
    val linkedAccountId: String? = null,
    val ledgerSynced: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val directionEnum: EntryDirection get() = EntryDirection.safeValueOf(direction)
    val isReceivable: Boolean get() = directionEnum == EntryDirection.RECEIVABLE
    val statusEnum: EntryStatus get() = EntryStatus.safeValueOf(status)
    val remainingPaise: Long get() = (amountPaise - settledPaise).coerceAtLeast(0L)
    val settlementProgress: Float
        get() = if (amountPaise <= 0L) 0f else (settledPaise.toDouble() / amountPaise.toDouble()).toFloat().coerceIn(0f, 1f)

    fun effectiveStatus(todayIso: String): EntryStatus =
        ReceivePayCalculator.computeStatus(
            amountPaise = amountPaise,
            settledPaise = settledPaise,
            expectedDueDate = expectedDueDate,
            todayIso = todayIso
        )
}

@Keep
@Entity(tableName = "settlements")
data class Settlement(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val entryId: String = "",
    val direction: String = EntryDirection.RECEIVABLE.name,
    val personName: String = "",
    val amountPaise: Long = 0L,
    val paymentDate: String = "",
    val accountId: String? = null,
    val accountName: String? = null,
    val note: String = "",
    val receiptUri: String? = null,
    val receiptName: String? = null,
    val ledgerTxnId: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val directionEnum: EntryDirection get() = EntryDirection.safeValueOf(direction)
    val isReceivable: Boolean get() = directionEnum == EntryDirection.RECEIVABLE
}

data class ReceivePayAlert(
    val entry: CounterpartyEntry,
    val type: ReceivePayAlertType,
    val triggerLabel: String,
    val triggerDate: String,
    val daysFromDue: Long
)

data class ReceivePaySummary(
    val totalReceivablePaise: Long = 0L,
    val totalPayablePaise: Long = 0L,
    val netOutstandingPaise: Long = 0L,
    val upcomingCount: Int = 0,
    val overdueCount: Int = 0,
    val settledCount: Int = 0,
    val alerts: List<ReceivePayAlert> = emptyList(),
    val upcomingEntries: List<CounterpartyEntry> = emptyList(),
    val overdueEntries: List<CounterpartyEntry> = emptyList()
)

object ReceivePayCalculator {
    fun computeStatus(
        amountPaise: Long,
        settledPaise: Long,
        expectedDueDate: String,
        todayIso: String
    ): EntryStatus {
        val remaining = (amountPaise - settledPaise).coerceAtLeast(0L)
        if (amountPaise > 0L && remaining == 0L) return EntryStatus.SETTLED
        val daysToDue = DateHelper.daysBetweenIso(todayIso, expectedDueDate)
        if (daysToDue != null && daysToDue < 0L) return EntryStatus.OVERDUE
        if (settledPaise > 0L) return EntryStatus.PARTIALLY_SETTLED
        return EntryStatus.PENDING
    }

    fun evaluateAlerts(
        entries: List<CounterpartyEntry>,
        todayIso: String
    ): List<ReceivePayAlert> {
        val results = mutableListOf<ReceivePayAlert>()
        entries.forEach { entry ->
            if (entry.remainingPaise <= 0L) return@forEach
            val daysToDue = DateHelper.daysBetweenIso(todayIso, entry.expectedDueDate)
            val customDays = entry.customReminderDate
                ?.takeIf { DateHelper.isValidIsoDate(it) }
                ?.let { DateHelper.daysBetweenIso(todayIso, it) }

            when {
                daysToDue != null && daysToDue < 0L -> {
                    val overdueDays = -daysToDue
                    results.add(
                        ReceivePayAlert(
                            entry = entry,
                            type = ReceivePayAlertType.OVERDUE,
                            triggerLabel = "Overdue ${overdueDays}d",
                            triggerDate = entry.expectedDueDate,
                            daysFromDue = daysToDue
                        )
                    )
                }
                entry.autoRemindOnDue && daysToDue == 0L -> {
                    results.add(
                        ReceivePayAlert(
                            entry = entry,
                            type = ReceivePayAlertType.DUE_TODAY,
                            triggerLabel = "Due Today",
                            triggerDate = entry.expectedDueDate,
                            daysFromDue = 0L
                        )
                    )
                }
                entry.autoRemind3Days && daysToDue != null && daysToDue in 1L..3L -> {
                    results.add(
                        ReceivePayAlert(
                            entry = entry,
                            type = ReceivePayAlertType.DUE_IN_3_DAYS,
                            triggerLabel = if (daysToDue == 3L) "Due in 3 days" else "Due in ${daysToDue}d",
                            triggerDate = entry.expectedDueDate,
                            daysFromDue = daysToDue
                        )
                    )
                }
            }

            if (customDays != null && customDays == 0L) {
                val alreadyHasDueToday = daysToDue == 0L && entry.autoRemindOnDue
                if (!alreadyHasDueToday) {
                    results.add(
                        ReceivePayAlert(
                            entry = entry,
                            type = ReceivePayAlertType.CUSTOM_REMINDER,
                            triggerLabel = "Custom Reminder",
                            triggerDate = entry.customReminderDate.orEmpty(),
                            daysFromDue = daysToDue ?: 0L
                        )
                    )
                }
            }
        }
        return results.sortedWith(
            compareBy<ReceivePayAlert> { it.type.priority }
                .thenBy { it.daysFromDue }
                .thenByDescending { it.entry.remainingPaise }
        )
    }

    fun summarize(
        entries: List<CounterpartyEntry>,
        todayIso: String
    ): ReceivePaySummary {
        var totalRec = 0L
        var totalPay = 0L
        val upcoming = mutableListOf<CounterpartyEntry>()
        val overdue = mutableListOf<CounterpartyEntry>()
        var settledCount = 0

        entries.forEach { entry ->
            val rem = entry.remainingPaise
            if (rem <= 0L) {
                settledCount++
                return@forEach
            }
            if (entry.isReceivable) totalRec += rem else totalPay += rem
            val daysToDue = DateHelper.daysBetweenIso(todayIso, entry.expectedDueDate)
            when {
                daysToDue != null && daysToDue < 0L -> overdue.add(entry)
                daysToDue != null && daysToDue in 0L..7L -> upcoming.add(entry)
            }
        }

        val alerts = evaluateAlerts(entries, todayIso)
        return ReceivePaySummary(
            totalReceivablePaise = totalRec,
            totalPayablePaise = totalPay,
            netOutstandingPaise = totalRec - totalPay,
            upcomingCount = upcoming.size,
            overdueCount = overdue.size,
            settledCount = settledCount,
            alerts = alerts,
            upcomingEntries = upcoming.sortedBy { it.expectedDueDate },
            overdueEntries = overdue.sortedBy { it.expectedDueDate }
        )
    }
}

