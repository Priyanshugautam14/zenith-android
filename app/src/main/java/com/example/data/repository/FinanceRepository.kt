package com.example.data.repository

import com.example.data.model.CardInfo
import com.example.data.model.CardPayment
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.IncomeCategory
import com.example.data.model.InvestmentItem
import com.example.data.model.SavingsGoal
import com.example.data.model.SavingsSettingsRow
import com.example.data.model.Task
import com.example.data.sync.CloudWriter
import com.example.data.sync.Col
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class FinanceRepository(
    private val dao: com.example.data.local.ExpenseDao,
    private val taskDao: com.example.data.local.TaskDao,
    private val deletedSyncItemDao: com.example.data.local.DeletedSyncItemDao,
    val pendingDao: com.example.data.local.PendingTransactionDao
) {

    val allExpenses: Flow<List<ExpenseEntry>> = dao.getAllExpenses()
    val allIncomes: Flow<List<IncomeEntry>> = dao.getAllIncomes()
    val allCategoryBudgets: Flow<List<CategoryBudget>> = dao.getAllCategoryBudgets()
    val allInvestments: Flow<List<InvestmentItem>> = dao.getAllInvestments()
    val allIncomeCategories: Flow<List<IncomeCategory>> = dao.getAllIncomeCategories()
    val allCardPayments: Flow<List<CardPayment>> = dao.getAllCardPayments()
    val allCards: Flow<List<CardInfo>> = dao.getAllCards()
    val allSavingsGoals: Flow<List<SavingsGoal>> = dao.getAllSavingsGoals()
    val savingsSettings: Flow<SavingsSettingsRow?> = dao.getSavingsSettings()
    val allTasks: Flow<List<Task>> = taskDao.getAllTasks()
    val pendingTransactions: Flow<List<com.example.data.model.PendingTransaction>> = pendingDao.observePending()
    val expenseDao get() = dao

    // Every change below is saved locally and sent to the cloud straight away (see data/sync/LiveSync.kt).

    suspend fun insertExpense(expense: ExpenseEntry) {
        dao.insertExpense(expense)
        CloudWriter.expense(expense)
    }

    suspend fun updateExpense(expense: ExpenseEntry) {
        dao.updateExpense(expense)
        CloudWriter.expense(expense)
    }

    suspend fun deleteExpenseById(id: Int) {
        val row = dao.getExpenseById(id)
        dao.deleteExpenseById(id)
        row?.let { CloudWriter.delete(Col.EXPENSES, it.syncId) }
    }

    suspend fun insertIncome(income: IncomeEntry) {
        dao.insertIncome(income)
        CloudWriter.income(income)
    }

    suspend fun updateIncome(income: IncomeEntry) {
        dao.updateIncome(income)
        CloudWriter.income(income)
    }

    suspend fun deleteIncomeById(id: Int) {
        val row = dao.getIncomeById(id)
        dao.deleteIncomeById(id)
        row?.let { CloudWriter.delete(Col.INCOMES, it.syncId) }
    }

    suspend fun insertCardPayment(payment: CardPayment) {
        dao.insertCardPayment(payment)
        CloudWriter.cardPayment(payment)
    }

    suspend fun deleteCardPaymentById(id: Int) {
        val row = dao.getCardPaymentById(id)
        dao.deleteCardPaymentById(id)
        row?.let { CloudWriter.delete(Col.CARD_PAYMENTS, it.syncId) }
    }

    suspend fun saveCard(card: CardInfo) {
        val existing = dao.getCardBySyncId(card.syncId)
        val row = if (existing != null) card.copy(id = existing.id) else card
        dao.insertCard(row)
        CloudWriter.card(row)
    }

    suspend fun deleteCardById(id: Int) {
        val row = dao.getCardById(id)
        dao.deleteCardById(id)
        row?.let { CloudWriter.delete(Col.CARDS, it.syncId) }
    }

    suspend fun cardsOnce(): List<CardInfo> = dao.getAllCardsOnce()

    // --- Savings ---
    suspend fun saveSavingsGoal(goal: SavingsGoal) {
        val existing = dao.getSavingsGoalBySyncId(goal.syncId)
        val row = (if (existing != null) goal.copy(id = existing.id) else goal).copy(updatedAt = System.currentTimeMillis())
        dao.insertSavingsGoal(row)
        CloudWriter.savingsGoal(row)
    }

    suspend fun deleteSavingsGoal(syncId: String) {
        val row = dao.getSavingsGoalBySyncId(syncId) ?: return
        dao.deleteSavingsGoalById(row.id)
        CloudWriter.delete(Col.SAVINGS_GOALS, row.syncId)
    }

    suspend fun saveSavingsSettings(row: SavingsSettingsRow) {
        val r = row.copy(key = "main", updatedAt = System.currentTimeMillis())
        dao.insertSavingsSettings(r)
        CloudWriter.savingsSettings(r)
    }

    suspend fun insertCategoryBudget(budget: CategoryBudget) {
        dao.insertCategoryBudget(budget)
        CloudWriter.budget(budget)
    }

    suspend fun deleteCategoryBudgetByName(category: String) {
        dao.deleteCategoryBudgetByName(category)
        CloudWriter.delete(Col.BUDGETS, category)
    }

    suspend fun updateExpenseCategoryNames(oldCategory: String, newCategory: String) {
        val now = System.currentTimeMillis()
        val affected = dao.getExpensesByCategory(oldCategory)
        dao.updateExpenseCategoryNames(oldCategory, newCategory, now)
        affected.forEach { CloudWriter.expense(it.copy(category = newCategory, updatedAt = now)) }
    }

    suspend fun insertIncomeCategory(category: IncomeCategory) {
        dao.insertIncomeCategory(category)
        CloudWriter.incomeCategory(category)
    }

    suspend fun deleteIncomeCategoryByName(name: String) {
        dao.deleteIncomeCategoryByName(name)
        CloudWriter.delete(Col.INCOME_CATEGORIES, name)
    }

    suspend fun insertInvestment(investment: InvestmentItem) {
        dao.insertInvestment(investment)
        CloudWriter.investment(investment)
    }

    suspend fun deleteInvestmentByName(name: String) {
        dao.deleteInvestmentByName(name)
        CloudWriter.delete(Col.INVESTMENTS, name)
    }

    /** Adds money to a named investment (creating it if needed). Same rule the manual "Investment" expense uses. */
    suspend fun addToInvestment(name: String, amount: Double) {
        val clean = if (name.isBlank()) "General SIP" else name
        val existing = dao.getAllInvestments().first().find { it.name.equals(clean, ignoreCase = true) }
        insertInvestment(
            existing?.copy(investedAmount = existing.investedAmount + amount, currentValue = existing.currentValue + amount)
                ?: InvestmentItem(name = clean, investedAmount = amount, currentValue = amount)
        )
    }

    // --- Tasks ---
    suspend fun insertTask(task: Task) {
        taskDao.insertTask(task)
        CloudWriter.task(task)
    }

    suspend fun updateTask(task: Task) {
        taskDao.updateTask(task)
        CloudWriter.task(task)
    }

    suspend fun deleteTaskById(id: Int) {
        val row = taskDao.getTaskById(id)
        taskDao.deleteTaskById(id)
        row?.let { CloudWriter.delete(Col.TASKS, it.syncId) }
    }

    // --- Deleted Items Tracking ---
    /** Old batch-sync bookkeeping. Deletes now go to the cloud immediately as tombstones, so nothing is recorded. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun recordDeletedItem(syncId: String, type: String) { }

    suspend fun getDeletedItems(): List<com.example.data.model.DeletedSyncItem> {
        return deletedSyncItemDao.getAll()
    }

    suspend fun clearDeletedItems() {
        deletedSyncItemDao.deleteAll()
    }
    
    suspend fun removeDeletedItemRecord(syncId: String) {
        deletedSyncItemDao.deleteBySyncId(syncId)
    }

    suspend fun clearAllData() {
        dao.clearExpenses()
        dao.clearIncomes()
        dao.clearBudgets()
        dao.clearIncomeCategories()
        dao.clearInvestments()
        dao.clearCardPayments()
        dao.clearCards()
        dao.clearSavingsGoals()
        dao.clearSavingsSettings()
        taskDao.clearTasks()
        deletedSyncItemDao.deleteAll()
    }
}
