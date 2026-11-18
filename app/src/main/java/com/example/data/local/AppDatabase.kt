package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.IncomeCategory
import com.example.data.model.InvestmentItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ExpenseEntry::class,
        IncomeEntry::class,
        CategoryBudget::class,
        InvestmentItem::class,
        IncomeCategory::class,
        com.example.data.model.DeletedSyncItem::class,
        com.example.data.model.PendingTransaction::class,
        com.example.data.model.CardPayment::class,
        com.example.data.model.CardInfo::class,
        com.example.data.model.SavingsGoal::class,
        com.example.data.model.SavingsSettingsRow::class,
        com.example.data.model.InvHolding::class,
        com.example.data.model.InvTxn::class,
        com.example.data.model.InvSip::class
    ],
    version = 18,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun expenseDao(): ExpenseDao
    abstract fun deletedSyncItemDao(): DeletedSyncItemDao
    abstract fun pendingTransactionDao(): PendingTransactionDao
    abstract fun investDao(): InvestDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * 8 -> 9 (data-preserving):
         *  - converts legacy "hh:mm AM/PM" times to sortable 24-hour "HH:mm"
         *  - removes rows that share a syncId (keeps the oldest) and enforces uniqueness
         *  - adds updatedAt (0 = legacy row) used for cloud-sync conflict resolution
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("expenses", "incomes")) {
                    db.execSQL(
                        "UPDATE $table SET time = printf('%02d:%s', (CAST(substr(time,1,2) AS INTEGER) % 12) + " +
                            "CASE WHEN upper(substr(time,7,2)) = 'PM' THEN 12 ELSE 0 END, substr(time,4,2)) " +
                            "WHERE time LIKE '__:__ _M'"
                    )
                    db.execSQL("DELETE FROM $table WHERE id NOT IN (SELECT MIN(id) FROM $table GROUP BY syncId)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_${table}_syncId` ON `$table` (`syncId`)")
                    db.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL("ALTER TABLE tasks ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 9 -> 10 (data-preserving): budgets and income categories get updatedAt
         * (0 = legacy row) so the web app's edits and deletes sync like expenses do.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE category_budgets ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE income_categories ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 10 -> 11 (data-preserving): adds the table that holds bank-SMS transactions waiting for confirmation.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`dedupeKey` TEXT NOT NULL, `type` TEXT NOT NULL, `amount` REAL NOT NULL, `merchant` TEXT NOT NULL, " +
                        "`date` TEXT NOT NULL, `time` TEXT NOT NULL, `account` TEXT NOT NULL, `bank` TEXT, `accountLast4` TEXT, " +
                        "`reference` TEXT, `confidence` TEXT NOT NULL, `suggestedCategory` TEXT NOT NULL, `rawText` TEXT, " +
                        "`sender` TEXT NOT NULL, `status` TEXT NOT NULL, `receivedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_transactions_dedupeKey` ON `pending_transactions` (`dedupeKey`)")
            }
        }

        /**
         * 11 -> 12 (data-preserving): adds the table that holds credit card bill payments.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `card_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`date` TEXT NOT NULL, `month` TEXT NOT NULL, `year` INTEGER NOT NULL, `time` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, `note` TEXT NOT NULL, `syncId` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_card_payments_syncId` ON `card_payments` (`syncId`)")
            }
        }

        /**
         * 12 -> 13 (data-preserving): adds the cards table and records which card each bill payment went to.
         */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`last4` TEXT NOT NULL, `source` TEXT NOT NULL, `creditLimit` REAL NOT NULL, `statementDay` INTEGER NOT NULL, " +
                        "`dueDay` INTEGER NOT NULL, `monthlyBudget` REAL NOT NULL, `syncId` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cards_syncId` ON `cards` (`syncId`)")
                db.execSQL("ALTER TABLE card_payments ADD COLUMN source TEXT NOT NULL DEFAULT 'Credit Card'")
            }
        }

        /**
         * 13 -> 14 (data-preserving): tasks get an optional due time ("HH:mm", blank = any time that day).
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN dueTime TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * 14 -> 15 (data-preserving): adds the Savings goals and the Savings settings tables.
         */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `savings_goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`target` REAL NOT NULL, `targetDate` TEXT NOT NULL, `createdAt` TEXT NOT NULL, `lockUntil` TEXT NOT NULL, " +
                        "`coolDown` INTEGER NOT NULL, `wdAmount` REAL NOT NULL, `wdAt` TEXT NOT NULL, `syncId` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_savings_goals_syncId` ON `savings_goals` (`syncId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `savings_settings` (`key` TEXT NOT NULL, `autoOn` INTEGER NOT NULL, `percent` INTEGER NOT NULL, " +
                        "`source` TEXT NOT NULL, `buffer` REAL NOT NULL, `lastAutoMonth` TEXT NOT NULL, `roundOn` INTEGER NOT NULL, " +
                        "`roundTo` INTEGER NOT NULL, `roundSince` TEXT NOT NULL, `rulesJson` TEXT NOT NULL, `smtOn` INTEGER NOT NULL, " +
                        "`smtStep` INTEGER NOT NULL, `smtNext` TEXT NOT NULL, `dismissedJson` TEXT NOT NULL, `challengeSince` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))"
                )
            }
        }

        /**
         * 15 -> 16 (data-preserving): the Tasks feature was removed. Nothing is changed on disk: the old `tasks`
         * table simply stays where it is, unused, so no task is deleted by this update.
         */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) { }
        }

        /**
         * 16 -> 17 (data-preserving): adds the three Investments tables (holdings, their purchases and sales, and SIPs).
         * The statements are exactly the ones Room generates for the entities, so the schema check passes.
         */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `inv_holdings` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, `code` TEXT NOT NULL, `price` REAL NOT NULL, `prevPrice` REAL NOT NULL, `priceDate` TEXT NOT NULL, " +
                        "`syncId` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inv_holdings_syncId` ON `inv_holdings` (`syncId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `inv_txns` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `holdingId` TEXT NOT NULL, " +
                        "`date` TEXT NOT NULL, `amount` REAL NOT NULL, `units` REAL NOT NULL, `kind` TEXT NOT NULL, `sipId` TEXT NOT NULL, " +
                        "`linkId` TEXT NOT NULL, `estimated` INTEGER NOT NULL, `syncId` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inv_txns_syncId` ON `inv_txns` (`syncId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `inv_sips` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `holdingId` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, `day` INTEGER NOT NULL, `active` INTEGER NOT NULL, `skipMonth` TEXT NOT NULL, " +
                        "`createdAt` TEXT NOT NULL, `syncId` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inv_sips_syncId` ON `inv_sips` (`syncId`)")
            }
        }

        /** 17 -> 18 (data-preserving): lock type, the waiting claim or lock-break request, and the day a lock was ended early. */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("lockMode", "reqKind", "reqRef", "reqAt", "brokenAt").forEach { db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `$it` TEXT NOT NULL DEFAULT ''") }
            }
        }

        fun getDatabase(context: Context, scope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "expense_manager_db"
                )
                    .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18)
                    .fallbackToDestructiveMigration()
                    .addCallback(AppDatabaseCallback(scope))
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class AppDatabaseCallback(
        private val scope: CoroutineScope
    ) : RoomDatabase.Callback() {

        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            INSTANCE?.let { database ->
                scope.launch(Dispatchers.IO) {
                    populateDatabase(database.expenseDao())
                }
            }
        }

        suspend fun populateDatabase(dao: ExpenseDao) {
            // No pre-population of test data for a fresh experience.
            // Keeping default categories only.
            val defaultBudgets = listOf(
                CategoryBudget("Rent", 0.0, false),
                CategoryBudget("Food", 0.0, true),
                CategoryBudget("Traveling Costs", 0.0, true),
                CategoryBudget("Others", 0.0, true)
            )
            dao.insertCategoryBudgets(defaultBudgets)

            val defaultIncomeCategories = listOf(
                IncomeCategory("Salary"),
                IncomeCategory("Others")
            )
            dao.insertIncomeCategories(defaultIncomeCategories)
        }
    }
}
