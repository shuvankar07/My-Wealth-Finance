package com.example.data.model

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.core.DateHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class IncomeFrequency(val label: String, val monthlyMultiplier: Double) {
    ONE_TIME("One-Time", 0.0),
    WEEKLY("Weekly", 52.0 / 12.0),
    MONTHLY("Monthly", 1.0),
    QUARTERLY("Quarterly", 1.0 / 3.0),
    YEARLY("Yearly", 1.0 / 12.0);

    companion object {
        fun safeValueOf(raw: String?): IncomeFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class SubscriptionFrequency(val label: String, val monthlyMultiplier: Double) {
    DAYS_28("28 Days", 30.0 / 28.0),
    MONTHLY("Monthly", 1.0),
    DAYS_84("84 Days", 30.0 / 84.0),
    QUARTERLY("Quarterly", 1.0 / 3.0),
    YEARLY("Yearly", 1.0 / 12.0),
    ONE_TIME("One-Time", 0.0);

    companion object {
        fun safeValueOf(raw: String?): SubscriptionFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class SubscriptionStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    EXPIRED("Expired"),
    CANCELLED("Cancelled");

    companion object {
        fun safeValueOf(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class CommitmentPaymentKind(val label: String) {
    LOAN_EMI("Loan EMI"),
    INCOME_SOURCE("Income Received"),
    SUBSCRIPTION("Subscription / Recharge");

    companion object {
        fun safeValueOf(raw: String?): CommitmentPaymentKind =
            entries.firstOrNull { it.name == raw } ?: LOAN_EMI
    }
}

enum class CommitmentAlertType(val label: String, val priority: Int) {
    OVERDUE("Overdue", 0),
    DUE_TODAY("Due Today", 1),
    DUE_IN_3_DAYS("Due in 3 Days", 2)
}

val DefaultIncomeTypes = listOf("Salary", "Business", "Commission", "Interest", "Rental Income", "Freelance", "Other")
val DefaultSubscriptionCategories = listOf("Streaming", "Mobile Recharge", "Broadband", "Cloud", "Fitness", "Utilities", "Software", "Other")

@Keep
@Entity(tableName = "loans")
data class LoanItem(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val loanName: String = "",
    val lender: String = "",
    val principalPaise: Long = 0L,
    val interestRateBps: Long = 0L,
    val emiAmountPaise: Long = 0L,
    val tenureMonths: Long = 12L,
    val paidPaise: Long = 0L,
    val paidInstallments: Long = 0L,
    val nextDueDate: String = "",
    val autoRemind3Days: Boolean = true,
    val linkedAccountId: String? = null,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val interestRatePct: Double get() = interestRateBps / 100.0
    val remainingPaise: Long get() = (principalPaise - paidPaise).coerceAtLeast(0L)
    val installmentsLeft: Long get() = (tenureMonths - paidInstallments).coerceAtLeast(0L)
    val totalRepayablePaise: Long get() = emiAmountPaise * tenureMonths
    val progressRatio: Float
        get() = if (principalPaise <= 0L) 0f
        else (paidPaise.toDouble() / principalPaise.toDouble()).toFloat().coerceIn(0f, 1f)
    val isPaidOff: Boolean get() = remainingPaise <= 0L || (tenureMonths > 0L && paidInstallments >= tenureMonths)
}

@Keep
@Entity(tableName = "income_sources")
data class IncomeSource(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val sourceName: String = "",
    val sourceType: String = "Salary",
    val amountPaise: Long = 0L,
    val frequency: String = IncomeFrequency.MONTHLY.name,
    val accountId: String? = null,
    val accountName: String? = null,
    val nextDate: String? = null,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val frequencyEnum: IncomeFrequency get() = IncomeFrequency.safeValueOf(frequency)
    val monthlyEquivalentPaise: Long
        get() = Math.round(amountPaise * frequencyEnum.monthlyMultiplier)
}

@Keep
@Entity(tableName = "subscriptions")
data class SubscriptionItem(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val serviceName: String = "",
    val category: String = "Streaming",
    val amountPaise: Long = 0L,
    val billingDate: String = "",
    val renewalDate: String = "",
    val frequency: String = SubscriptionFrequency.MONTHLY.name,
    val accountId: String? = null,
    val accountName: String? = null,
    val status: String = SubscriptionStatus.ACTIVE.name,
    val autoRemind3Days: Boolean = true,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val frequencyEnum: SubscriptionFrequency get() = SubscriptionFrequency.safeValueOf(frequency)
    val statusEnum: SubscriptionStatus get() = SubscriptionStatus.safeValueOf(status)
    val monthlyEquivalentPaise: Long
        get() = if (statusEnum == SubscriptionStatus.ACTIVE) {
            Math.round(amountPaise * frequencyEnum.monthlyMultiplier)
        } else 0L

    fun displayStatusLabel(todayIso: String): String {
        if (statusEnum == SubscriptionStatus.PAUSED || statusEnum == SubscriptionStatus.CANCELLED) {
            return statusEnum.label
        }
        val days = DateHelper.daysBetweenIso(todayIso, renewalDate) ?: return statusEnum.label
        return when {
            statusEnum == SubscriptionStatus.EXPIRED || days < 0L -> "Expired"
            days == 0L -> "Due Today"
            days in 1L..3L -> "Due in ${days}d"
            else -> "Active"
        }
    }
}

@Keep
@Entity(tableName = "commitment_payments")
data class CommitmentPayment(
    @PrimaryKey val id: String = "",
    val userId: String = "local_vault",
    val kind: String = CommitmentPaymentKind.LOAN_EMI.name,
    val itemId: String = "",
    val title: String = "",
    val amountPaise: Long = 0L,
    val paymentDate: String = "",
    val accountId: String? = null,
    val accountName: String? = null,
    val ledgerTxnId: String? = null,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val kindEnum: CommitmentPaymentKind get() = CommitmentPaymentKind.safeValueOf(kind)
}

data class CommitmentAlert(
    val key: String,
    val kind: CommitmentPaymentKind,
    val itemId: String,
    val title: String,
    val subtitle: String,
    val dueDate: String,
    val amountPaise: Long,
    val type: CommitmentAlertType,
    val triggerLabel: String,
    val daysFromDue: Long
)

data class Phase5Summary(
    val totalRemainingLoanPaise: Long = 0L,
    val totalMonthlyEmiPaise: Long = 0L,
    val totalMonthlyIncomeRunRatePaise: Long = 0L,
    val totalMonthlySubRunRatePaise: Long = 0L,
    val dueSoonCount: Int = 0,
    val overdueCount: Int = 0,
    val alerts: List<CommitmentAlert> = emptyList()
)

object Phase5Calculator {
    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    fun advanceDateByMonths(isoDate: String, months: Int): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istZone }
        val base = try { fmt.parse(isoDate) } catch (_: Exception) { null } ?: return isoDate
        val cal = Calendar.getInstance(istZone).apply {
            time = base
            add(Calendar.MONTH, months)
        }
        return fmt.format(cal.time)
    }

    fun advanceIncomeDate(isoDate: String, frequency: IncomeFrequency): String? = when (frequency) {
        IncomeFrequency.ONE_TIME -> null
        IncomeFrequency.WEEKLY -> DateHelper.addDaysIso(isoDate, 7)
        IncomeFrequency.MONTHLY -> advanceDateByMonths(isoDate, 1)
        IncomeFrequency.QUARTERLY -> advanceDateByMonths(isoDate, 3)
        IncomeFrequency.YEARLY -> advanceDateByMonths(isoDate, 12)
    }

    fun advanceSubscriptionDate(isoDate: String, frequency: SubscriptionFrequency): String = when (frequency) {
        SubscriptionFrequency.DAYS_28 -> DateHelper.addDaysIso(isoDate, 28)
        SubscriptionFrequency.MONTHLY -> advanceDateByMonths(isoDate, 1)
        SubscriptionFrequency.DAYS_84 -> DateHelper.addDaysIso(isoDate, 84)
        SubscriptionFrequency.QUARTERLY -> advanceDateByMonths(isoDate, 3)
        SubscriptionFrequency.YEARLY -> advanceDateByMonths(isoDate, 12)
        SubscriptionFrequency.ONE_TIME -> isoDate
    }

    fun evaluateAlerts(
        loans: List<LoanItem>,
        subscriptions: List<SubscriptionItem>,
        todayIso: String
    ): List<CommitmentAlert> {
        val alerts = mutableListOf<CommitmentAlert>()

        loans.forEach { loan ->
            if (loan.isPaidOff || !DateHelper.isValidIsoDate(loan.nextDueDate)) return@forEach
            val days = DateHelper.daysBetweenIso(todayIso, loan.nextDueDate) ?: return@forEach
            val (type, label) = when {
                days < 0L -> CommitmentAlertType.OVERDUE to "Overdue ${-days}d"
                days == 0L -> CommitmentAlertType.DUE_TODAY to "Due Today"
                loan.autoRemind3Days && days in 1L..3L -> CommitmentAlertType.DUE_IN_3_DAYS to if (days == 3L) "Due in 3 days" else "Due in ${days}d"
                else -> return@forEach
            }
            alerts.add(
                CommitmentAlert(
                    key = "loan_${loan.id}",
                    kind = CommitmentPaymentKind.LOAN_EMI,
                    itemId = loan.id,
                    title = loan.loanName,
                    subtitle = "${loan.lender} EMI",
                    dueDate = loan.nextDueDate,
                    amountPaise = loan.emiAmountPaise,
                    type = type,
                    triggerLabel = label,
                    daysFromDue = days
                )
            )
        }

        subscriptions.forEach { sub ->
            if (sub.statusEnum == SubscriptionStatus.PAUSED || sub.statusEnum == SubscriptionStatus.CANCELLED) return@forEach
            if (!DateHelper.isValidIsoDate(sub.renewalDate)) return@forEach
            val days = DateHelper.daysBetweenIso(todayIso, sub.renewalDate) ?: return@forEach
            val (type, label) = when {
                days < 0L -> CommitmentAlertType.OVERDUE to "Expired ${-days}d ago"
                days == 0L -> CommitmentAlertType.DUE_TODAY to "Renews Today"
                sub.autoRemind3Days && days in 1L..3L -> CommitmentAlertType.DUE_IN_3_DAYS to if (days == 3L) "Renews in 3 days" else "Renews in ${days}d"
                else -> return@forEach
            }
            alerts.add(
                CommitmentAlert(
                    key = "sub_${sub.id}",
                    kind = CommitmentPaymentKind.SUBSCRIPTION,
                    itemId = sub.id,
                    title = sub.serviceName,
                    subtitle = sub.category,
                    dueDate = sub.renewalDate,
                    amountPaise = sub.amountPaise,
                    type = type,
                    triggerLabel = label,
                    daysFromDue = days
                )
            )
        }

        return alerts.sortedWith(
            compareBy<CommitmentAlert> { it.type.priority }
                .thenBy { it.daysFromDue }
                .thenByDescending { it.amountPaise }
        )
    }

    fun summarize(
        loans: List<LoanItem>,
        incomeSources: List<IncomeSource>,
        subscriptions: List<SubscriptionItem>,
        todayIso: String
    ): Phase5Summary {
        val activeLoans = loans.filter { !it.isPaidOff }
        val alerts = evaluateAlerts(loans, subscriptions, todayIso)
        return Phase5Summary(
            totalRemainingLoanPaise = activeLoans.sumOf { it.remainingPaise },
            totalMonthlyEmiPaise = activeLoans.sumOf { it.emiAmountPaise },
            totalMonthlyIncomeRunRatePaise = incomeSources.sumOf { it.monthlyEquivalentPaise },
            totalMonthlySubRunRatePaise = subscriptions.sumOf { it.monthlyEquivalentPaise },
            dueSoonCount = alerts.count { it.type == CommitmentAlertType.DUE_IN_3_DAYS || it.type == CommitmentAlertType.DUE_TODAY },
            overdueCount = alerts.count { it.type == CommitmentAlertType.OVERDUE },
            alerts = alerts
        )
    }
}
