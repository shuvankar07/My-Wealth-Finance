package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.CommitmentPayment
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.SubscriptionItem
import kotlinx.coroutines.flow.Flow

@Dao
interface Phase5Dao {

    // ---- Loans & EMIs ----
    @Query("SELECT * FROM loans WHERE userId = :userId")
    fun observeLoans(userId: String): Flow<List<LoanItem>>

    @Query("SELECT * FROM loans WHERE id = :id LIMIT 1")
    suspend fun getLoanById(id: String): LoanItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoan(loan: LoanItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoans(loans: List<LoanItem>)

    @Query("DELETE FROM loans WHERE id = :loanId")
    suspend fun deleteLoanById(loanId: String)

    // ---- Income Sources ----
    @Query("SELECT * FROM income_sources WHERE userId = :userId")
    fun observeIncomeSources(userId: String): Flow<List<IncomeSource>>

    @Query("SELECT * FROM income_sources WHERE id = :id LIMIT 1")
    suspend fun getIncomeSourceById(id: String): IncomeSource?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeSource(source: IncomeSource)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeSources(sources: List<IncomeSource>)

    @Query("DELETE FROM income_sources WHERE id = :sourceId")
    suspend fun deleteIncomeSourceById(sourceId: String)

    // ---- Subscriptions & Recharges ----
    @Query("SELECT * FROM subscriptions WHERE userId = :userId")
    fun observeSubscriptions(userId: String): Flow<List<SubscriptionItem>>

    @Query("SELECT * FROM subscriptions WHERE id = :id LIMIT 1")
    suspend fun getSubscriptionById(id: String): SubscriptionItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscription(sub: SubscriptionItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscriptions(subs: List<SubscriptionItem>)

    @Query("DELETE FROM subscriptions WHERE id = :subId")
    suspend fun deleteSubscriptionById(subId: String)

    // ---- Commitment Payments ----
    @Query("SELECT * FROM commitment_payments WHERE userId = :userId")
    fun observeCommitmentPayments(userId: String): Flow<List<CommitmentPayment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(payment: CommitmentPayment)

    @Query("DELETE FROM commitment_payments WHERE id = :paymentId")
    suspend fun deletePaymentById(paymentId: String)

    @Query("DELETE FROM commitment_payments WHERE itemId = :itemId")
    suspend fun deletePaymentsForItem(itemId: String)
}
