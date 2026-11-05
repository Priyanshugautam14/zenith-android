package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

object FirebaseService {
    private const val TAG = "FirebaseService"
    
    private var isInitialized = false
    
    val auth: FirebaseAuth?
        get() = if (isInitialized) FirebaseAuth.getInstance() else null
        
    val firestore: FirebaseFirestore?
        get() = if (isInitialized) FirebaseFirestore.getInstance() else null

    private val _currentUserState = MutableStateFlow<FirebaseUser?>(null)
    val currentUserState: StateFlow<FirebaseUser?> = _currentUserState

    fun initialize(context: Context) {
        if (isInitialized) return
        try {
            // First try standard initialization (which works if google-services.json is valid)
            val app = FirebaseApp.initializeApp(context)
            if (app != null) {
                isInitialized = true
                Log.d(TAG, "Firebase initialized successfully with default options")
            } else {
                Log.w(TAG, "Default Firebase initialization returned null (missing google-services.json), trying programmatic fallback")
                initializeProgrammatically(context)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Default Firebase initialization failed, trying programmatic fallbacks", e)
            initializeProgrammatically(context)
        }
        
        // Setup listener for auth changes
        if (isInitialized) {
            auth?.addAuthStateListener { firebaseAuth ->
                _currentUserState.value = firebaseAuth.currentUser
            }
        }
    }

    private fun initializeProgrammatically(context: Context) {
        try {
            val apps = FirebaseApp.getApps(context)
            if (apps.isNotEmpty()) {
                isInitialized = true
                Log.d(TAG, "Firebase already initialized by another provider or call")
                return
            }
            val options = FirebaseOptions.Builder()
                .setApiKey("placeholder-api-key-so-app-does-not-crash")
                .setApplicationId("1:1234567890:android:abcdef")
                .setProjectId("placeholder-project")
                .build()
            // A placeholder app only keeps FirebaseFirestore.getInstance() from crashing elsewhere.
            // It is NOT marked as initialized, so auth/firestore stay null and sync reports
            // "not configured" instead of failing with confusing network errors.
            FirebaseApp.initializeApp(context, options)
            Log.w(TAG, "Firebase is not configured (google-services.json missing/invalid): cloud sync and login are disabled")
        } catch (ex: Exception) {
            Log.e(TAG, "Programmatic Firebase fallback failed", ex)
        }
    }

    suspend fun uploadExpenses(userId: String, expenses: List<ExpenseEntry>) {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        expenses.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { expense ->
            val docRef = db.collection("users").document(userId)
                .collection("expenses").document(expense.syncId)
            val data = mapOf(
                "date" to expense.date,
                "month" to expense.month,
                "year" to expense.year,
                "time" to expense.time,
                "category" to expense.category,
                "amount" to expense.amount,
                "description" to expense.description,
                "source" to expense.source,
                "syncId" to expense.syncId,
                "updatedAt" to expense.updatedAt
            )
            batch.set(docRef, data, SetOptions.merge())
        }
        batch.commit().await()
    }
    }

    suspend fun deleteExpenseFromCloud(userId: String, syncId: String) {
        val db = firestore ?: return
        db.collection("users").document(userId)
            .collection("expenses").document(syncId).delete().await()
    }

    suspend fun uploadIncomes(userId: String, incomes: List<IncomeEntry>) {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        incomes.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { income ->
            val docRef = db.collection("users").document(userId)
                .collection("incomes").document(income.syncId)
            val data = mapOf(
                "date" to income.date,
                "month" to income.month,
                "year" to income.year,
                "time" to income.time,
                "source" to income.source,
                "destination" to income.destination,
                "amount" to income.amount,
                "description" to income.description,
                "syncId" to income.syncId,
                "updatedAt" to income.updatedAt
            )
            batch.set(docRef, data, SetOptions.merge())
        }
        batch.commit().await()
    }
    }

    suspend fun deleteIncomeFromCloud(userId: String, syncId: String) {
        val db = firestore ?: return
        db.collection("users").document(userId)
            .collection("incomes").document(syncId).delete().await()
    }

    suspend fun uploadTasks(userId: String, tasks: List<com.example.data.model.Task>) {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        tasks.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { task ->
            val docRef = db.collection("users").document(userId)
                .collection("tasks").document(task.syncId)
            val data = mapOf(
                "title" to task.title,
                "projectName" to task.projectName,
                "description" to task.description,
                "dueDate" to task.dueDate,
                "dueTime" to task.dueTime,
                "priority" to task.priority,
                "status" to task.status,
                "workspace" to task.workspace,
                "hours" to task.hours,
                "hourlyRate" to task.hourlyRate,
                "syncId" to task.syncId,
                "updatedAt" to task.updatedAt
            )
            batch.set(docRef, data, SetOptions.merge())
        }
        batch.commit().await()
    }
    }

    suspend fun downloadTasks(userId: String): List<com.example.data.model.Task> {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        val snapshot = db.collection("users").document(userId)
            .collection("tasks").get().await()
        return snapshot.documents.mapNotNull { doc ->
            try {
                com.example.data.model.Task(
                    id = 0,
                    title = doc.getString("title") ?: "",
                    projectName = doc.getString("projectName") ?: "",
                    description = doc.getString("description") ?: "",
                    dueDate = doc.getString("dueDate") ?: "",
                    dueTime = doc.getString("dueTime") ?: "",
                    priority = doc.getLong("priority")?.toInt() ?: 0,
                    status = doc.getString("status") ?: "Pending",
                    workspace = doc.getString("workspace") ?: "Personal",
                    hours = doc.getDouble("hours") ?: 0.0,
                    hourlyRate = doc.getDouble("hourlyRate") ?: 500.0,
                    syncId = doc.getString("syncId") ?: doc.id,
                    updatedAt = doc.getLong("updatedAt") ?: 0L
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    suspend fun deleteTaskFromCloud(userId: String, syncId: String) {
        val db = firestore ?: return
        db.collection("users").document(userId)
            .collection("tasks").document(syncId).delete().await()
    }

    suspend fun downloadExpenses(userId: String): List<ExpenseEntry> {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        val snapshot = db.collection("users").document(userId)
            .collection("expenses").get().await()
        return snapshot.documents.mapNotNull { doc ->
            try {
                val amount = doc.getDouble("amount") ?: 0.0
                ExpenseEntry(
                    id = 0,
                    date = doc.getString("date") ?: "",
                    month = doc.getString("month") ?: "",
                    year = doc.getLong("year")?.toInt() ?: 2026,
                    time = doc.getString("time") ?: "",
                    category = doc.getString("category") ?: "",
                    amount = amount,
                    description = doc.getString("description") ?: "",
                    source = doc.getString("source") ?: "",
                    syncId = doc.getString("syncId") ?: doc.id,
                    updatedAt = doc.getLong("updatedAt") ?: 0L
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    suspend fun downloadIncomes(userId: String): List<IncomeEntry> {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        val snapshot = db.collection("users").document(userId)
            .collection("incomes").get().await()
        return snapshot.documents.mapNotNull { doc ->
            try {
                val amount = doc.getDouble("amount") ?: 0.0
                IncomeEntry(
                    id = 0,
                    date = doc.getString("date") ?: "",
                    month = doc.getString("month") ?: "",
                    year = doc.getLong("year")?.toInt() ?: 2026,
                    time = doc.getString("time") ?: "",
                    source = doc.getString("source") ?: "",
                    destination = doc.getString("destination") ?: "",
                    amount = amount,
                    description = doc.getString("description") ?: "",
                    syncId = doc.getString("syncId") ?: doc.id,
                    updatedAt = doc.getLong("updatedAt") ?: 0L
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    suspend fun uploadBudgets(userId: String, budgets: List<CategoryBudget>) {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        budgets.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { budget ->
            val docRef = db.collection("users").document(userId)
                .collection("budgets").document(budget.category)
            val data = mapOf(
                "category" to budget.category,
                "budgetAmount" to budget.budgetAmount,
                "isVariable" to budget.isVariable,
                "updatedAt" to budget.updatedAt
            )
            batch.set(docRef, data, SetOptions.merge())
        }
        batch.commit().await()
    }
    }

    suspend fun deleteBudgetFromCloud(userId: String, category: String) {
        val db = firestore ?: return
        db.collection("users").document(userId)
            .collection("budgets").document(category).delete().await()
    }

    suspend fun deleteIncomeCategoryFromCloud(userId: String, name: String) {
        val db = firestore ?: return
        db.collection("users").document(userId)
            .collection("income_categories").document(name).delete().await()
    }

    suspend fun deleteInvestmentFromCloud(userId: String, name: String) {
        val db = firestore ?: return
        db.collection("users").document(userId)
            .collection("investments").document(name).delete().await()
    }

    suspend fun uploadInvestments(userId: String, investments: List<com.example.data.model.InvestmentItem>) {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        investments.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { inv ->
            val docRef = db.collection("users").document(userId)
                .collection("investments").document(inv.name)
            val data = mapOf(
                "name" to inv.name,
                "investedAmount" to inv.investedAmount,
                "currentValue" to inv.currentValue
            )
            batch.set(docRef, data, SetOptions.merge())
        }
        batch.commit().await()
    }
    }

    suspend fun uploadIncomeCategories(userId: String, categories: List<com.example.data.model.IncomeCategory>) {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        categories.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { cat ->
            val docRef = db.collection("users").document(userId)
                .collection("income_categories").document(cat.name)
            batch.set(docRef, mapOf("name" to cat.name, "updatedAt" to cat.updatedAt), SetOptions.merge())
        }
        batch.commit().await()
    }
    }

    suspend fun downloadBudgets(userId: String): List<CategoryBudget> {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        val snapshot = db.collection("users").document(userId)
            .collection("budgets").get().await()
        return snapshot.documents.mapNotNull { doc ->
            try {
                CategoryBudget(
                    category = doc.getString("category") ?: "",
                    budgetAmount = doc.getDouble("budgetAmount") ?: 0.0,
                    isVariable = doc.getBoolean("isVariable") ?: true,
                    updatedAt = doc.getLong("updatedAt") ?: 0L // missing = legacy doc
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    suspend fun downloadIncomeCategories(userId: String): List<com.example.data.model.IncomeCategory> {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        val snapshot = db.collection("users").document(userId)
            .collection("income_categories").get().await()
        return snapshot.documents.mapNotNull { doc ->
            doc.getString("name")?.let { com.example.data.model.IncomeCategory(it, doc.getLong("updatedAt") ?: 0L) }
        }
    }

    suspend fun downloadInvestments(userId: String): List<com.example.data.model.InvestmentItem> {
        val db = firestore ?: throw Exception("Firestore is not initialized")
        val snapshot = db.collection("users").document(userId)
            .collection("investments").get().await()
        return snapshot.documents.mapNotNull { doc ->
            try {
                com.example.data.model.InvestmentItem(
                    name = doc.getString("name") ?: "",
                    investedAmount = doc.getDouble("investedAmount") ?: 0.0,
                    currentValue = doc.getDouble("currentValue") ?: 0.0
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}
