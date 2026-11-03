package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "expenses", indices = [Index(value = ["syncId"], unique = true)])
data class ExpenseEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String,      // YYYY-MM-DD
    val month: String,     // e.g., "July"
    val year: Int,         // e.g., 2026
    val time: String,      // 24-hour "HH:mm", e.g., "14:35"
    val category: String,  // Dropdown values
    val amount: Double,
    val description: String,
    val source: String,     // "HDFC Bank", "Emergency Fund", "Cash"
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis() // last local edit (epoch ms); 0 = legacy row; used by cloud sync
)

@Entity(tableName = "incomes", indices = [Index(value = ["syncId"], unique = true)])
data class IncomeEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String,      // YYYY-MM-DD
    val month: String,     // e.g., "July"
    val year: Int,         // e.g., 2026
    val time: String,      // 24-hour "HH:mm", e.g., "10:00"
    val source: String,    // Dropdown values (Salary, Gift, etc.)
    val destination: String, // "HDFC Bank", "Emergency Fund", "Cash"
    val amount: Double,
    val description: String,
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis() // last local edit (epoch ms); 0 = legacy row; used by cloud sync
)

/**
 * A credit card. [source] is the account name expenses are logged against ("Credit Card" for the first card,
 * "Credit Card · Name" for others). 0 = not set. Synced as `cards`; the first card always has syncId "primary".
 */
@Entity(tableName = "cards", indices = [Index(value = ["syncId"], unique = true)])
data class CardInfo(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val last4: String = "",
    val source: String,
    val creditLimit: Double = 0.0,
    val statementDay: Int = 0,
    val dueDay: Int = 0,
    val monthlyBudget: Double = 0.0,
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** A bill payment made towards the credit card (reduces the Credit Card Due). Synced as `card_payments`. */
@Entity(tableName = "card_payments", indices = [Index(value = ["syncId"], unique = true)])
data class CardPayment(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String,      // YYYY-MM-DD
    val month: String,     // e.g., "November"
    val year: Int,
    val time: String,      // 24-hour "HH:mm"
    val amount: Double,
    val note: String,
    val source: String = "Credit Card", // the card it was paid to (CardInfo.source)
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "category_budgets")
data class CategoryBudget(
    @PrimaryKey val category: String,
    val budgetAmount: Double,
    val isVariable: Boolean,
    val updatedAt: Long = System.currentTimeMillis() // last local edit (epoch ms); 0 = legacy row; used by cloud sync
)

@Entity(tableName = "income_categories")
data class IncomeCategory(
    @PrimaryKey val name: String,
    val updatedAt: Long = System.currentTimeMillis() // last local edit (epoch ms); 0 = legacy row; used by cloud sync
)

@Entity(tableName = "investments")
data class InvestmentItem(
    @PrimaryKey val name: String,
    val investedAmount: Double,
    val currentValue: Double
)

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val projectName: String = "",
    val description: String = "",
    val dueDate: String = "", // YYYY-MM-DD
    val priority: Int = 0, // 0: Low, 1: Medium, 2: High
    val status: String = "Pending", // "Pending", "In-Progress", "Completed"
    val workspace: String = "Personal", // "Office", "Freelance", "Personal"
    val hours: Double = 0.0,
    val hourlyRate: Double = 500.0,
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis() // last local edit (epoch ms); 0 = legacy row; used by cloud sync
)

@Entity(tableName = "deleted_sync_items")
data class DeletedSyncItem(
    @PrimaryKey val syncId: String,
    val type: String // "expense", "income", "task"
)
