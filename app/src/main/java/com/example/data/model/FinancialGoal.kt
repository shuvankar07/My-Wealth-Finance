
package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "financial_goals")
data class FinancialGoal(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val targetAmountPaise: Long,
    val savedAmountPaise: Long = 0,
    val targetDateMillis: Long? = null,
    val includeInNetWorth: Boolean = true,
    val reminderEnabled: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "goal_transfers")
data class GoalTransfer(
    @PrimaryKey val id: String,
    val userId: String,
    val goalId: String,
    val accountId: String,
    val amountPaise: Long,
    val direction: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val note: String = ""
)
