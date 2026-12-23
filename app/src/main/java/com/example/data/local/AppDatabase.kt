package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
        CommitmentPayment::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wealthDao(): WealthDao
    abstract fun phase5Dao(): Phase5Dao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "my_wealth_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
