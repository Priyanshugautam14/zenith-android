package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.CardInfo
import com.example.data.model.CardPayment
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.SavingsGoal
import com.example.data.model.SavingsSettingsRow
import com.example.data.model.IncomeCategory
import com.example.data.model.InvestmentItem
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {

    // --- Expenses ---
    @Query("SELECT * FROM expenses ORDER BY date DESC, time DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntry)

    @Update
    suspend fun updateExpense(expense: ExpenseEntry)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Int)

    // Used to suggest a category for a detected transaction from what the user chose for the same merchant before.
    @Query("SELECT category FROM expenses WHERE description = :description COLLATE NOCASE ORDER BY date DESC, time DESC LIMIT 1")
    suspend fun lastCategoryForDescription(description: String): String?

    @Query("SELECT source FROM incomes WHERE description = :description COLLATE NOCASE ORDER BY date DESC, time DESC LIMIT 1")
    suspend fun lastIncomeSourceForDescription(description: String): String?

    // --- Incomes ---
    @Query("SELECT * FROM incomes ORDER BY date DESC, time DESC")
    fun getAllIncomes(): Flow<List<IncomeEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncome(income: IncomeEntry)

    @Update
    suspend fun updateIncome(income: IncomeEntry)

    @Query("DELETE FROM incomes WHERE id = :id")
    suspend fun deleteIncomeById(id: Int)

    // --- Budgets ---
    @Query("SELECT * FROM category_budgets")
    fun getAllCategoryBudgets(): Flow<List<CategoryBudget>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategoryBudget(budget: CategoryBudget)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategoryBudgets(budgets: List<CategoryBudget>)

    @Query("DELETE FROM category_budgets WHERE category = :category")
    suspend fun deleteCategoryBudgetByName(category: String)

    // updatedAt is bumped so a category rename counts as an edit and wins the next cloud sync.
    @Query("UPDATE expenses SET category = :newCategory, updatedAt = :now WHERE category = :oldCategory")
    suspend fun updateExpenseCategoryNames(oldCategory: String, newCategory: String, now: Long)

    // --- Income Categories ---
    @Query("SELECT * FROM income_categories ORDER BY name ASC")
    fun getAllIncomeCategories(): Flow<List<IncomeCategory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncomeCategory(category: IncomeCategory)

    @Query("DELETE FROM income_categories WHERE name = :name")
    suspend fun deleteIncomeCategoryByName(name: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncomeCategories(categories: List<IncomeCategory>)

    // --- Investments ---
    @Query("SELECT * FROM investments")
    fun getAllInvestments(): Flow<List<InvestmentItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestment(investment: InvestmentItem)

    @Query("DELETE FROM investments WHERE name = :name")
    suspend fun deleteInvestmentByName(name: String)

    // --- One-shot reads used by live sync ---
    @Query("SELECT * FROM expenses WHERE syncId = :syncId LIMIT 1")
    suspend fun getExpenseBySyncId(syncId: String): ExpenseEntry?

    @Query("SELECT * FROM incomes WHERE syncId = :syncId LIMIT 1")
    suspend fun getIncomeBySyncId(syncId: String): IncomeEntry?

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: Int): ExpenseEntry?

    @Query("SELECT * FROM incomes WHERE id = :id LIMIT 1")
    suspend fun getIncomeById(id: Int): IncomeEntry?

    @Query("SELECT * FROM expenses WHERE category = :category")
    suspend fun getExpensesByCategory(category: String): List<ExpenseEntry>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpensesOnce(): List<ExpenseEntry>

    @Query("SELECT * FROM incomes")
    suspend fun getAllIncomesOnce(): List<IncomeEntry>

    @Query("SELECT * FROM category_budgets")
    suspend fun getAllBudgetsOnce(): List<CategoryBudget>

    @Query("SELECT * FROM income_categories")
    suspend fun getAllIncomeCategoriesOnce(): List<IncomeCategory>

    @Query("SELECT * FROM investments")
    suspend fun getAllInvestmentsOnce(): List<InvestmentItem>

    // --- Credit card payments ---
    @Query("SELECT * FROM card_payments ORDER BY date DESC, time DESC")
    fun getAllCardPayments(): Flow<List<CardPayment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCardPayment(payment: CardPayment)

    @Update
    suspend fun updateCardPayment(payment: CardPayment)

    @Query("DELETE FROM card_payments WHERE id = :id")
    suspend fun deleteCardPaymentById(id: Int)

    @Query("SELECT * FROM card_payments WHERE syncId = :syncId LIMIT 1")
    suspend fun getCardPaymentBySyncId(syncId: String): CardPayment?

    @Query("SELECT * FROM card_payments WHERE id = :id LIMIT 1")
    suspend fun getCardPaymentById(id: Int): CardPayment?

    @Query("DELETE FROM card_payments")
    suspend fun clearCardPayments()

    // --- Cards ---
    @Query("SELECT * FROM cards ORDER BY id")
    fun getAllCards(): Flow<List<CardInfo>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: CardInfo)

    @Update
    suspend fun updateCard(card: CardInfo)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun deleteCardById(id: Int)

    @Query("SELECT * FROM cards WHERE syncId = :syncId LIMIT 1")
    suspend fun getCardBySyncId(syncId: String): CardInfo?

    @Query("SELECT * FROM cards")
    suspend fun getAllCardsOnce(): List<CardInfo>

    @Query("SELECT * FROM cards WHERE id = :id LIMIT 1")
    suspend fun getCardById(id: Int): CardInfo?

    @Query("DELETE FROM cards")
    suspend fun clearCards()

    // --- Savings ---
    @Query("SELECT * FROM savings_goals ORDER BY createdAt, name")
    fun getAllSavingsGoals(): Flow<List<SavingsGoal>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavingsGoal(goal: SavingsGoal)

    @Update
    suspend fun updateSavingsGoal(goal: SavingsGoal)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteSavingsGoalById(id: Int)

    @Query("SELECT * FROM savings_goals WHERE syncId = :syncId LIMIT 1")
    suspend fun getSavingsGoalBySyncId(syncId: String): SavingsGoal?

    @Query("SELECT * FROM savings_goals")
    suspend fun getAllSavingsGoalsOnce(): List<SavingsGoal>

    @Query("DELETE FROM savings_goals")
    suspend fun clearSavingsGoals()

    @Query("SELECT * FROM savings_settings WHERE `key` = 'main' LIMIT 1")
    fun getSavingsSettings(): Flow<SavingsSettingsRow?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavingsSettings(row: SavingsSettingsRow)

    @Query("DELETE FROM savings_settings")
    suspend fun clearSavingsSettings()

    // --- Cleanup ---
    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM incomes")
    suspend fun clearIncomes()

    @Query("DELETE FROM category_budgets")
    suspend fun clearBudgets()

    @Query("DELETE FROM income_categories")
    suspend fun clearIncomeCategories()

    @Query("DELETE FROM investments")
    suspend fun clearInvestments()
}
