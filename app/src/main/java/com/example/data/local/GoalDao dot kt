
package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Update
import androidx.room.Query
import androidx.room.OnConflictStrategy
import com.example.data.model.FinancialGoal
import com.example.data.model.GoalTransfer
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {

    @Query("SELECT * FROM financial_goals WHERE userId = :userId ORDER BY createdAtMillis DESC")
    fun observeGoals(userId: String): Flow<List<FinancialGoal>>

    @Query("SELECT * FROM financial_goals WHERE id = :goalId LIMIT 1")
    suspend fun getGoalById(goalId: String): FinancialGoal?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoal(goal: FinancialGoal)

    @Update
    suspend fun updateGoal(goal: FinancialGoal)

    @Query("DELETE FROM financial_goals WHERE id = :goalId AND savedAmountPaise = 0 AND NOT EXISTS (SELECT 1 FROM goal_transfers WHERE goalId = :goalId)")
    suspend fun deleteGoal(goalId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransfer(transfer: GoalTransfer)

    @Query("SELECT * FROM goal_transfers WHERE goalId = :goalId ORDER BY dateMillis DESC")
    fun observeTransfers(goalId: String): Flow<List<GoalTransfer>>

    @Query("SELECT * FROM goal_transfers WHERE userId = :userId")
    fun observeAllTransfers(userId: String): Flow<List<GoalTransfer>>

    @Query("SELECT COALESCE(SUM(savedAmountPaise), 0) FROM financial_goals WHERE userId = :userId AND includeInNetWorth = 1")
    fun observeGoalNetWorth(userId: String): Flow<Long>

}
