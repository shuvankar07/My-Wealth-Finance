
package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.Account
import com.example.data.model.Budget
import com.example.data.model.Cashflow
import com.example.data.model.CategorizationRule
import com.example.data.model.Category
import com.example.data.model.CommitmentPayment
import com.example.data.model.CounterpartyEntry
import com.example.data.model.Holding
import com.example.data.model.ImportBatch
import com.example.data.model.IncomeSource
import com.example.data.model.LoanItem
import com.example.data.model.MonthlyArchive
import com.example.data.model.Reminder
import com.example.data.model.Settlement
import com.example.data.model.SubscriptionItem
import com.example.data.model.TransactionRecord
import com.example.data.model.UserProfile
import com.example.data.model.FinancialGoal
import com.example.data.model.GoalTransfer

const val LOCAL_VAULT_USER_ID = "local_vault"

@Database(
    entities = [
        UserProfile::class,
        Account::class,
        Category::class,
        TransactionRecord::class,
        Budget::class,
        MonthlyArchive::class,
        Reminder::class,
        Holding::class,
        Cashflow::class,
        CategorizationRule::class,
        ImportBatch::class,
        CounterpartyEntry::class,
        Settlement::class,
        LoanItem::class,
        IncomeSource::class,
        SubscriptionItem::class,
        CommitmentPayment::class,
        FinancialGoal::class,
        GoalTransfer::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun wealthDao(): WealthDao
    abstract fun phase5Dao(): Phase5Dao
    abstract fun goalDao(): GoalDao

    companion object {

        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS financial_goals (
                        id TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        targetAmountPaise INTEGER NOT NULL,
                        savedAmountPaise INTEGER NOT NULL,
                        targetDateMillis INTEGER,
                        includeInNetWorth INTEGER NOT NULL,
                        reminderEnabled INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS goal_transfers (
                        id TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        goalId TEXT NOT NULL,
                        accountId TEXT NOT NULL,
                        amountPaise INTEGER NOT NULL,
                        direction TEXT NOT NULL,
                        dateMillis INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "my_wealth_offline.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
