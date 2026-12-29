package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.LOCAL_VAULT_USER_ID
import com.example.data.model.FinancialGoal
import com.example.data.model.GoalTransfer
import kotlinx.coroutines.CancellationException
import java.util.UUID

class GoalRepository(
    private val db: AppDatabase,
    private val userId: String = LOCAL_VAULT_USER_ID
) {

    constructor(context: Context) :
        this(AppDatabase.getInstance(context))

    private val goalDao = db.goalDao()
    private val wealthDao = db.wealthDao()

    private fun newId(): String =
        UUID.randomUUID().toString()

    fun observeGoals() =
        goalDao.observeGoals(userId)

    fun observeTransfers(goalId: String) =
        goalDao.observeTransfers(goalId)

    fun observeAllTransfers() =
        goalDao.observeAllTransfers(userId)

    fun observeGoalNetWorth() =
        goalDao.observeGoalNetWorth(userId)

    suspend fun createGoal(
        name: String,
        targetAmountPaise: Long,
        targetDateMillis: Long? = null,
        includeInNetWorth: Boolean = true,
        reminderEnabled: Boolean = false
    ): Result<Unit> = execute {
        require(name.isNotBlank())
        require(targetAmountPaise > 0)

        goalDao.insertGoal(
            FinancialGoal(
                id = newId(),
                userId = userId,
                name = name.trim(),
                targetAmountPaise = targetAmountPaise,
                targetDateMillis = targetDateMillis,
                includeInNetWorth = includeInNetWorth,
                reminderEnabled = reminderEnabled
            )
        )
    }

    suspend fun updateGoal(
        goalId: String,
        name: String,
        targetAmountPaise: Long,
        targetDateMillis: Long? = null,
        includeInNetWorth: Boolean = true,
        reminderEnabled: Boolean = false
    ): Result<Unit> = execute {
        require(name.isNotBlank())
        require(targetAmountPaise > 0)

        db.withTransaction {
            val goal = requireNotNull(
                goalDao.getGoalById(goalId)
            )

            require(goal.userId == userId)

            goalDao.updateGoal(
                goal.copy(
                    name = name.trim(),
                    targetAmountPaise = targetAmountPaise,
                    targetDateMillis = targetDateMillis,
                    includeInNetWorth = includeInNetWorth,
                    reminderEnabled = reminderEnabled,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteGoal(
        goalId: String
    ): Result<Unit> = execute {
        db.withTransaction {
            val goal = requireNotNull(
                goalDao.getGoalById(goalId)
            )

            require(goal.userId == userId)

            require(goal.savedAmountPaise == 0L) {
                "Withdraw the saved amount first."
            }

            check(goalDao.deleteGoal(goalId) == 1) {
                "Goal has transfer history and cannot be deleted."
            }
        }
    }

    suspend fun deposit(
        goalId: String,
        accountId: String,
        amountPaise: Long,
        note: String = ""
    ): Result<Unit> = transfer(
        goalId,
        accountId,
        amountPaise,
        true,
        note
    )

    suspend fun withdraw(
        goalId: String,
        accountId: String,
        amountPaise: Long,
        note: String = ""
    ): Result<Unit> = transfer(
        goalId,
        accountId,
        amountPaise,
        false,
        note
    )

    private suspend fun transfer(
        goalId: String,
        accountId: String,
        amountPaise: Long,
        isDeposit: Boolean,
        note: String
    ): Result<Unit> = execute {

        require(amountPaise > 0)

        db.withTransaction {

            val goal = requireNotNull(
                goalDao.getGoalById(goalId)
            ) {
                "Goal not found."
            }

            val account = requireNotNull(
                wealthDao.getAccountById(accountId)
            ) {
                "Account not found."
            }

            require(goal.userId == userId)
            require(account.userId == userId)

            val now = System.currentTimeMillis()

            val accountDelta: Long
            val goalDelta: Long

            if (isDeposit) {

                require(
                    account.balancePaise >= amountPaise
                ) {
                    "Insufficient account balance."
                }

                require(
                    goal.savedAmountPaise <=
                        Long.MAX_VALUE - amountPaise
                )

                accountDelta = -amountPaise
                goalDelta = amountPaise

            } else {

                require(
                    goal.savedAmountPaise >= amountPaise
                ) {
                    "Insufficient goal balance."
                }

                require(
                    account.balancePaise <=
                        Long.MAX_VALUE - amountPaise
                )

                accountDelta = amountPaise
                goalDelta = -amountPaise
            }

            wealthDao.incrementAccountBalance(
                accountId,
                accountDelta,
                now
            )

            goalDao.updateGoal(
                goal.copy(
                    savedAmountPaise =
                        goal.savedAmountPaise + goalDelta,
                    updatedAtMillis = now
                )
            )

            goalDao.insertTransfer(
                GoalTransfer(
                    id = newId(),
                    userId = userId,
                    goalId = goalId,
                    accountId = accountId,
                    amountPaise = amountPaise,
                    direction = if (isDeposit)
                        "DEPOSIT"
                    else
                        "WITHDRAW",
                    dateMillis = now,
                    note = note.trim()
                )
            )
        }
    }

    private suspend fun execute(
        block: suspend () -> Unit
    ): Result<Unit> {
        return try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
