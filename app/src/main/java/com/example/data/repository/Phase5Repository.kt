package com.example.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.example.core.DateHelper
import com.example.data.local.AppDatabase
import com.example.data.local.LOCAL_VAULT_USER_ID
import com.example.data.local.Phase5Dao
import com.example.data.local.WealthDao
import com.example.data.model.Account
import com.example.data.model.CommitmentPayment
import com.example.data.model.CommitmentPaymentKind
import com.example.data.model.IncomeFrequency
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.Phase5Calculator
import com.example.data.model.SubscriptionFrequency
import com.example.data.model.SubscriptionItem
import com.example.data.model.SubscriptionStatus
import com.example.data.model.TransactionRecord
import com.example.data.model.TxnType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID

private const val P5_TAG = "Phase5Repo"

class Phase5Repository(
    private val db: AppDatabase,
    private val dao: Phase5Dao = db.phase5Dao(),
    private val wealthDao: WealthDao = db.wealthDao(),
    private val localUserId: String = LOCAL_VAULT_USER_ID
) {
    private fun newId(): String = UUID.randomUUID().toString()

    fun observeLoans(userId: String = localUserId): Flow<List<LoanItem>> = dao.observeLoans(userId)
    fun observeIncomeSources(userId: String = localUserId): Flow<List<IncomeSource>> = dao.observeIncomeSources(userId)
    fun observeSubscriptions(userId: String = localUserId): Flow<List<SubscriptionItem>> = dao.observeSubscriptions(userId)
    fun observeCommitmentPayments(userId: String = localUserId): Flow<List<CommitmentPayment>> = dao.observeCommitmentPayments(userId)

    // ---- Loans & EMIs ----
    suspend fun saveLoan(
        existing: LoanItem?,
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
    ): Result<Unit> = runCatchingLogged("saveLoan") {
        val now = System.currentTimeMillis()
        val id = existing?.id?.takeIf { it.isNotBlank() } ?: newId()
        val bps = Math.round(interestRatePct * 100.0).coerceIn(0L, 10000L)
        val cleanAcc = linkedAccountId?.trim()?.takeIf { it.isNotBlank() }?.take(128)
        val safeTenure = tenureMonths.coerceIn(1L, 600L)
        val safePaidInst = paidInstallments.coerceIn(0L, safeTenure)
        val safePaidPaise = paidPaise.coerceAtLeast(0L)

        dao.upsertLoan(
            LoanItem(
                id = id,
                userId = localUserId,
                loanName = loanName.trim().take(80),
                lender = lender.trim().take(80),
                principalPaise = principalPaise,
                interestRateBps = bps,
                emiAmountPaise = emiAmountPaise,
                tenureMonths = safeTenure,
                paidPaise = safePaidPaise,
                paidInstallments = safePaidInst,
                nextDueDate = nextDueDate,
                autoRemind3Days = autoRemind3Days,
                linkedAccountId = cleanAcc,
                note = note.trim().take(200),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteLoan(
        loanId: String,
        childPayments: List<CommitmentPayment>,
        txnMap: Map<String, TransactionRecord>
    ): Result<Unit> = deleteParentWithPayments(loanId, childPayments, txnMap) {
        dao.deleteLoanById(loanId)
    }

    suspend fun markLoanEmiPaid(
        loan: LoanItem,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String
    ): Result<Unit> = runCatchingLogged("markLoanEmiPaid") {
        val now = System.currentTimeMillis()
        val payId = newId()
        val txnId = if (account != null) newId() else null
        val newPaid = (loan.paidPaise + amountPaise).coerceAtLeast(0L)
        val newInstallments = (loan.paidInstallments + 1L).coerceAtMost(loan.tenureMonths)
        val nextDue = Phase5Calculator.advanceDateByMonths(loan.nextDueDate, 1)

        db.withTransaction {
            if (account != null && txnId != null) {
                wealthDao.incrementAccountBalance(account.id, -amountPaise, now)
                wealthDao.upsertTransaction(
                    TransactionRecord(
                        id = txnId,
                        userId = localUserId,
                        txnDate = paymentDate,
                        monthKey = paymentDate.take(7),
                        type = TxnType.EXPENSE.name,
                        amountPaise = amountPaise,
                        accountId = account.id,
                        accountName = account.name.take(60),
                        categoryId = "cat_misc",
                        categoryName = "EMI / Loan",
                        merchant = "${loan.lender} - ${loan.loanName}".take(100),
                        note = note.ifBlank { "EMI installment #$newInstallments" }.take(240),
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            }
            dao.upsertPayment(
                CommitmentPayment(
                    id = payId,
                    userId = localUserId,
                    kind = CommitmentPaymentKind.LOAN_EMI.name,
                    itemId = loan.id,
                    title = loan.loanName.take(80),
                    amountPaise = amountPaise,
                    paymentDate = paymentDate,
                    accountId = account?.id,
                    accountName = account?.name?.take(60),
                    ledgerTxnId = txnId,
                    note = note.ifBlank { "EMI #$newInstallments" }.take(200),
                    createdAtMillis = now
                )
            )
            val currentLoan = dao.getLoanById(loan.id) ?: loan
            dao.upsertLoan(
                currentLoan.copy(
                    paidPaise = newPaid,
                    paidInstallments = newInstallments,
                    nextDueDate = nextDue,
                    linkedAccountId = account?.id ?: currentLoan.linkedAccountId,
                    updatedAtMillis = now
                )
            )
        }
    }

    // ---- Income Sources ----
    suspend fun saveIncomeSource(
        existing: IncomeSource?,
        sourceName: String,
        sourceType: String,
        amountPaise: Long,
        frequency: IncomeFrequency,
        account: Account?,
        nextDate: String?,
        notes: String
    ): Result<Unit> = runCatchingLogged("saveIncomeSource") {
        val now = System.currentTimeMillis()
        val id = existing?.id?.takeIf { it.isNotBlank() } ?: newId()
        val cleanNext = nextDate?.trim()?.takeIf { DateHelper.isValidIsoDate(it) }

        dao.upsertIncomeSource(
            IncomeSource(
                id = id,
                userId = localUserId,
                sourceName = sourceName.trim().take(80),
                sourceType = sourceType.trim().ifBlank { "Other" }.take(40),
                amountPaise = amountPaise,
                frequency = frequency.name,
                accountId = account?.id,
                accountName = account?.name?.take(60),
                nextDate = cleanNext,
                notes = notes.trim().take(200),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteIncomeSource(
        sourceId: String,
        childPayments: List<CommitmentPayment>,
        txnMap: Map<String, TransactionRecord>
    ): Result<Unit> = deleteParentWithPayments(sourceId, childPayments, txnMap) {
        dao.deleteIncomeSourceById(sourceId)
    }

    suspend fun markIncomeReceived(
        source: IncomeSource,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String
    ): Result<Unit> = runCatchingLogged("markIncomeReceived") {
        val now = System.currentTimeMillis()
        val payId = newId()
        val txnId = if (account != null) newId() else null
        val baseDate = source.nextDate?.takeIf { DateHelper.isValidIsoDate(it) } ?: paymentDate
        val nextDue = Phase5Calculator.advanceIncomeDate(baseDate, source.frequencyEnum)

        db.withTransaction {
            if (account != null && txnId != null) {
                wealthDao.incrementAccountBalance(account.id, amountPaise, now)
                wealthDao.upsertTransaction(
                    TransactionRecord(
                        id = txnId,
                        userId = localUserId,
                        txnDate = paymentDate,
                        monthKey = paymentDate.take(7),
                        type = TxnType.INCOME.name,
                        amountPaise = amountPaise,
                        accountId = account.id,
                        accountName = account.name.take(60),
                        categoryId = "cat_other_income",
                        categoryName = source.sourceType.take(40),
                        merchant = source.sourceName.take(100),
                        note = note.ifBlank { source.notes }.take(240),
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            }
            dao.upsertPayment(
                CommitmentPayment(
                    id = payId,
                    userId = localUserId,
                    kind = CommitmentPaymentKind.INCOME_SOURCE.name,
                    itemId = source.id,
                    title = source.sourceName.take(80),
                    amountPaise = amountPaise,
                    paymentDate = paymentDate,
                    accountId = account?.id,
                    accountName = account?.name?.take(60),
                    ledgerTxnId = txnId,
                    note = note.ifBlank { "Income received" }.take(200),
                    createdAtMillis = now
                )
            )
            val currentSrc = dao.getIncomeSourceById(source.id) ?: source
            dao.upsertIncomeSource(
                currentSrc.copy(
                    nextDate = nextDue ?: currentSrc.nextDate,
                    updatedAtMillis = now
                )
            )
        }
    }

    // ---- Subscriptions & Recharges ----
    suspend fun saveSubscription(
        existing: SubscriptionItem?,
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
    ): Result<Unit> = runCatchingLogged("saveSubscription") {
        val now = System.currentTimeMillis()
        val id = existing?.id?.takeIf { it.isNotBlank() } ?: newId()

        dao.upsertSubscription(
            SubscriptionItem(
                id = id,
                userId = localUserId,
                serviceName = serviceName.trim().take(80),
                category = category.trim().ifBlank { "Other" }.take(40),
                amountPaise = amountPaise,
                billingDate = billingDate,
                renewalDate = renewalDate,
                frequency = frequency.name,
                accountId = account?.id,
                accountName = account?.name?.take(60),
                status = status.name,
                autoRemind3Days = autoRemind3Days,
                notes = notes.trim().take(200),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteSubscription(
        subId: String,
        childPayments: List<CommitmentPayment>,
        txnMap: Map<String, TransactionRecord>
    ): Result<Unit> = deleteParentWithPayments(subId, childPayments, txnMap) {
        dao.deleteSubscriptionById(subId)
    }

    suspend fun markSubscriptionPaid(
        sub: SubscriptionItem,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String
    ): Result<Unit> = runCatchingLogged("markSubscriptionPaid") {
        val now = System.currentTimeMillis()
        val payId = newId()
        val txnId = if (account != null) newId() else null
        val base = if (sub.renewalDate > paymentDate) sub.renewalDate else paymentDate
        val nextRenewal = Phase5Calculator.advanceSubscriptionDate(base, sub.frequencyEnum)

        db.withTransaction {
            if (account != null && txnId != null) {
                wealthDao.incrementAccountBalance(account.id, -amountPaise, now)
                wealthDao.upsertTransaction(
                    TransactionRecord(
                        id = txnId,
                        userId = localUserId,
                        txnDate = paymentDate,
                        monthKey = paymentDate.take(7),
                        type = TxnType.EXPENSE.name,
                        amountPaise = amountPaise,
                        accountId = account.id,
                        accountName = account.name.take(60),
                        categoryId = "cat_utilities",
                        categoryName = sub.category.take(40),
                        merchant = sub.serviceName.take(100),
                        note = note.ifBlank { "Renewal / Recharge" }.take(240),
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            }
            dao.upsertPayment(
                CommitmentPayment(
                    id = payId,
                    userId = localUserId,
                    kind = CommitmentPaymentKind.SUBSCRIPTION.name,
                    itemId = sub.id,
                    title = sub.serviceName.take(80),
                    amountPaise = amountPaise,
                    paymentDate = paymentDate,
                    accountId = account?.id,
                    accountName = account?.name?.take(60),
                    ledgerTxnId = txnId,
                    note = note.ifBlank { "Paid / Renewed" }.take(200),
                    createdAtMillis = now
                )
            )
            val currentSub = dao.getSubscriptionById(sub.id) ?: sub
            dao.upsertSubscription(
                currentSub.copy(
                    billingDate = paymentDate,
                    renewalDate = nextRenewal,
                    status = SubscriptionStatus.ACTIVE.name,
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun deleteCommitmentPayment(
        payment: CommitmentPayment,
        parentLoan: LoanItem?,
        linkedTxn: TransactionRecord?
    ): Result<Unit> = runCatchingLogged("deleteCommitmentPayment") {
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.deletePaymentById(payment.id)
            if (payment.kindEnum == CommitmentPaymentKind.LOAN_EMI && parentLoan != null) {
                val latest = dao.getLoanById(parentLoan.id) ?: parentLoan
                val revertedPaid = (latest.paidPaise - payment.amountPaise).coerceAtLeast(0L)
                val revertedInst = (latest.paidInstallments - 1L).coerceAtLeast(0L)
                dao.upsertLoan(
                    latest.copy(
                        paidPaise = revertedPaid,
                        paidInstallments = revertedInst,
                        updatedAtMillis = now
                    )
                )
            }
            if (linkedTxn != null) {
                val delta = if (linkedTxn.txnType == TxnType.INCOME) -linkedTxn.amountPaise else linkedTxn.amountPaise
                wealthDao.incrementAccountBalance(linkedTxn.accountId, delta, now)
                wealthDao.deleteTransactionById(linkedTxn.id)
            }
        }
    }

    private suspend fun deleteParentWithPayments(
        itemId: String,
        childPayments: List<CommitmentPayment>,
        txnMap: Map<String, TransactionRecord>,
        deleteParent: suspend () -> Unit
    ): Result<Unit> = runCatchingLogged("deleteParentWithPayments") {
        val now = System.currentTimeMillis()
        db.withTransaction {
            childPayments.forEach { p ->
                val txn = p.ledgerTxnId?.let { txnMap[it] }
                if (txn != null) {
                    val delta = if (txn.txnType == TxnType.INCOME) -txn.amountPaise else txn.amountPaise
                    wealthDao.incrementAccountBalance(txn.accountId, delta, now)
                    wealthDao.deleteTransactionById(txn.id)
                }
            }
            dao.deletePaymentsForItem(itemId)
            deleteParent()
        }
    }

    suspend fun loadSamplePhase5Data(): Result<Unit> = runCatchingLogged("loadSamplePhase5Data") {
        val now = System.currentTimeMillis()
        val today = DateHelper.todayIso()
        db.withTransaction {
            dao.upsertLoan(
                LoanItem(
                    id = "sample_loan_home",
                    userId = localUserId,
                    loanName = "Home Loan",
                    lender = "HDFC Bank",
                    principalPaise = 350000000L,
                    interestRateBps = 860L,
                    emiAmountPaise = 3060000L,
                    tenureMonths = 240L,
                    paidPaise = 30600000L,
                    paidInstallments = 10L,
                    nextDueDate = DateHelper.addDaysIso(today, 3),
                    autoRemind3Days = true,
                    note = "ECS auto-debit on salary account",
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            dao.upsertIncomeSources(
                listOf(
                    IncomeSource(
                        id = "sample_inc_salary",
                        userId = localUserId,
                        sourceName = "Primary Salary",
                        sourceType = "Salary",
                        amountPaise = 18500000L,
                        frequency = IncomeFrequency.MONTHLY.name,
                        nextDate = DateHelper.addDaysIso(today, 9),
                        notes = "Credited on 1st of month",
                        createdAtMillis = now,
                        updatedAtMillis = now
                    ),
                    IncomeSource(
                        id = "sample_inc_rent",
                        userId = localUserId,
                        sourceName = "2BHK Rental Income",
                        sourceType = "Rental Income",
                        amountPaise = 2400000L,
                        frequency = IncomeFrequency.MONTHLY.name,
                        nextDate = DateHelper.addDaysIso(today, 5),
                        notes = "Monthly tenant NEFT",
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            )
            dao.upsertSubscriptions(
                listOf(
                    SubscriptionItem(
                        id = "sample_sub_jio",
                        userId = localUserId,
                        serviceName = "Jio Prepaid 84-Day Plan",
                        category = "Mobile Recharge",
                        amountPaise = 85900L,
                        billingDate = DateHelper.addDaysIso(today, -81),
                        renewalDate = DateHelper.addDaysIso(today, 3),
                        frequency = SubscriptionFrequency.DAYS_84.name,
                        status = SubscriptionStatus.ACTIVE.name,
                        autoRemind3Days = true,
                        notes = "2GB/day + Unlimited 5G",
                        createdAtMillis = now,
                        updatedAtMillis = now
                    ),
                    SubscriptionItem(
                        id = "sample_sub_netflix",
                        userId = localUserId,
                        serviceName = "Netflix Standard",
                        category = "Streaming",
                        amountPaise = 49900L,
                        billingDate = DateHelper.addDaysIso(today, -28),
                        renewalDate = DateHelper.addDaysIso(today, 2),
                        frequency = SubscriptionFrequency.MONTHLY.name,
                        status = SubscriptionStatus.ACTIVE.name,
                        autoRemind3Days = true,
                        notes = "Auto-pay UPI mandate",
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            )
        }
    }

    private suspend inline fun <T> runCatchingLogged(op: String, block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(P5_TAG, "Local Phase5 DB operation failed: $op", e)
        Result.failure(e)
    }
}
