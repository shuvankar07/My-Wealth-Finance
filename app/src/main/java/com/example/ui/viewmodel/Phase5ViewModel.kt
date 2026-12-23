package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DateHelper
import com.example.data.model.Account
import com.example.data.model.CommitmentPayment
import com.example.data.model.IncomeFrequency
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.Phase5Calculator
import com.example.data.model.Phase5Summary
import com.example.data.model.SubscriptionFrequency
import com.example.data.model.SubscriptionItem
import com.example.data.model.SubscriptionStatus
import com.example.data.model.TransactionRecord
import com.example.data.repository.Phase5Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class Phase5UiSnapshot(
    val loading: Boolean = false,
    val loans: List<LoanItem> = emptyList(),
    val incomeSources: List<IncomeSource> = emptyList(),
    val subscriptions: List<SubscriptionItem> = emptyList(),
    val payments: List<CommitmentPayment> = emptyList()
) {
    val summary: Phase5Summary
        get() = Phase5Calculator.summarize(loans, incomeSources, subscriptions, DateHelper.todayIso())
}

private const val P5_TAG = "Phase5VM"
private const val P5_STOP_MS = 5000L

class Phase5ViewModel(
    private val repository: Phase5Repository,
    private val currentUserId: String
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)

    private fun <T> Flow<T>.unwrapError(label: String, fallback: T): Flow<T> =
        this.catch { error ->
            if (error is CancellationException) throw error
            Log.w(P5_TAG, "Stream error on $label", error)
            emit(fallback)
        }

    val uiState: StateFlow<Phase5UiSnapshot> = combine(
        repository.observeLoans(currentUserId).unwrapError("loans", emptyList()),
        repository.observeIncomeSources(currentUserId).unwrapError("incomeSources", emptyList()),
        repository.observeSubscriptions(currentUserId).unwrapError("subscriptions", emptyList()),
        repository.observeCommitmentPayments(currentUserId).unwrapError("commitmentPayments", emptyList())
    ) { loans, income, subs, payments ->
        Phase5UiSnapshot(
            loading = false,
            loans = loans.sortedWith(compareBy<LoanItem> { it.isPaidOff }.thenBy { it.nextDueDate }),
            incomeSources = income.sortedByDescending { it.monthlyEquivalentPaise },
            subscriptions = subs.sortedWith(
                compareBy<SubscriptionItem> { it.statusEnum == SubscriptionStatus.CANCELLED || it.statusEnum == SubscriptionStatus.PAUSED }
                    .thenBy { it.renewalDate }
            ),
            payments = payments.sortedWith(compareByDescending<CommitmentPayment> { it.paymentDate }.thenByDescending { it.id })
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(P5_STOP_MS),
        initialValue = Phase5UiSnapshot(loading = true)
    )

    private fun emitMsg(msg: String) {
        _events.tryEmit(msg)
    }

    // ---- Loans & EMIs ----
    fun saveLoan(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveLoan(
                existing, loanName, lender, principalPaise, interestRatePct,
                emiAmountPaise, tenureMonths, paidPaise, paidInstallments,
                nextDueDate, autoRemind3Days, linkedAccountId, note
            ).onSuccess {
                emitMsg(if (existing == null) "Loan added" else "Loan updated")
            }.onFailure {
                emitMsg("Failed to save loan: ${it.localizedMessage}")
            }
            _isBusy.value = false
        }
    }

    fun deleteLoan(loan: LoanItem, allTransactions: List<TransactionRecord>) {
        val children = uiState.value.payments.filter { it.itemId == loan.id }
        val txnMap = allTransactions.associateBy { it.id }
        viewModelScope.launch {
            repository.deleteLoan(loan.id, children, txnMap)
                .onSuccess { emitMsg("Loan deleted") }
                .onFailure { emitMsg("Could not delete loan.") }
        }
    }

    fun markLoanEmiPaid(
        loan: LoanItem,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.markLoanEmiPaid(loan, amountPaise, paymentDate, account, note)
                .onSuccess { emitMsg("EMI paid & next due updated") }
                .onFailure { emitMsg("Payment failed: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    // ---- Income Sources ----
    fun saveIncomeSource(
        existing: IncomeSource?,
        sourceName: String,
        sourceType: String,
        amountPaise: Long,
        frequency: IncomeFrequency,
        account: Account?,
        nextDate: String?,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveIncomeSource(
                existing, sourceName, sourceType, amountPaise, frequency, account, nextDate, notes
            ).onSuccess {
                emitMsg(if (existing == null) "Income source added" else "Income source updated")
            }.onFailure {
                emitMsg("Failed to save income source: ${it.localizedMessage}")
            }
            _isBusy.value = false
        }
    }

    fun deleteIncomeSource(source: IncomeSource, allTransactions: List<TransactionRecord>) {
        val children = uiState.value.payments.filter { it.itemId == source.id }
        val txnMap = allTransactions.associateBy { it.id }
        viewModelScope.launch {
            repository.deleteIncomeSource(source.id, children, txnMap)
                .onSuccess { emitMsg("Income source deleted") }
                .onFailure { emitMsg("Could not delete income source.") }
        }
    }

    fun markIncomeReceived(
        source: IncomeSource,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.markIncomeReceived(source, amountPaise, paymentDate, account, note)
                .onSuccess { emitMsg("Income recorded") }
                .onFailure { emitMsg("Failed to record income: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    // ---- Subscriptions & Recharges ----
    fun saveSubscription(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveSubscription(
                existing, serviceName, category, amountPaise, billingDate, renewalDate,
                frequency, account, status, autoRemind3Days, notes
            ).onSuccess {
                emitMsg(if (existing == null) "Subscription saved" else "Subscription updated")
            }.onFailure {
                emitMsg("Failed to save subscription: ${it.localizedMessage}")
            }
            _isBusy.value = false
        }
    }

    fun deleteSubscription(sub: SubscriptionItem, allTransactions: List<TransactionRecord>) {
        val children = uiState.value.payments.filter { it.itemId == sub.id }
        val txnMap = allTransactions.associateBy { it.id }
        viewModelScope.launch {
            repository.deleteSubscription(sub.id, children, txnMap)
                .onSuccess { emitMsg("Subscription deleted") }
                .onFailure { emitMsg("Could not delete subscription.") }
        }
    }

    fun markSubscriptionPaid(
        sub: SubscriptionItem,
        amountPaise: Long,
        paymentDate: String,
        account: Account?,
        note: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.markSubscriptionPaid(sub, amountPaise, paymentDate, account, note)
                .onSuccess { emitMsg("Marked paid & renewal date advanced") }
                .onFailure { emitMsg("Payment failed: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }

    fun deletePayment(payment: CommitmentPayment, allTransactions: List<TransactionRecord>) {
        val parentLoan = uiState.value.loans.firstOrNull { it.id == payment.itemId }
        val linkedTxn = payment.ledgerTxnId?.let { tid -> allTransactions.firstOrNull { it.id == tid } }
        viewModelScope.launch {
            repository.deleteCommitmentPayment(payment, parentLoan, linkedTxn)
                .onSuccess { emitMsg("Payment reversed") }
                .onFailure { emitMsg("Could not reverse payment.") }
        }
    }

    fun loadSamplePhase5Data() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.loadSamplePhase5Data()
                .onSuccess { emitMsg("Loaded sample Loan, Income & Subscriptions") }
                .onFailure { emitMsg("Failed to load samples: ${it.localizedMessage}") }
            _isBusy.value = false
        }
    }
}
