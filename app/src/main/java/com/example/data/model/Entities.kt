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

@Entity(tableName = "deleted_sync_items")
data class DeletedSyncItem(
    @PrimaryKey val syncId: String,
    val type: String // "expense", "income"
)

/**
 * A savings goal ("pot"). Money saved toward it is a normal expense: category "Savings", description "Goal: <name>".
 * Synced as `savings_goals` (same fields as the web app). A lock stops withdrawals until [lockUntil]; [coolDown] adds a
 * 24-hour wait, and [wdAmount]/[wdAt] hold a withdrawal that is waiting it out.
 * [lockMode] is the lock type, chosen when locking and never loosened: "goal" = money leaves only against a claimed purchase,
 * "strict" = nothing leaves, "" = not chosen yet. [reqKind]/[reqRef]/[reqAt] hold one request waiting out its 24 hours: "claim"
 * (reqRef = the purchase's syncId) or "break" (end the lock early). [brokenAt] is the day a lock was last ended early.
 */
@Entity(tableName = "savings_goals", indices = [Index(value = ["syncId"], unique = true)])
data class SavingsGoal(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val target: Double,
    val targetDate: String = "",   // YYYY-MM-DD or blank
    val createdAt: String = "",    // YYYY-MM-DD
    val lockUntil: String = "",
    val coolDown: Boolean = false,
    val wdAmount: Double = 0.0,
    val wdAt: String = "",         // "YYYY-MM-DD HH:mm"
    val lockMode: String = "",
    val reqKind: String = "",
    val reqRef: String = "",
    val reqAt: String = "",        // "YYYY-MM-DD HH:mm"
    val brokenAt: String = "",     // YYYY-MM-DD
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** Savings preferences: one row (key "main"), synced as the `savings_settings/main` document. Rules and dismissed leaks are JSON. */
@Entity(tableName = "savings_settings")
data class SavingsSettingsRow(
    @PrimaryKey val key: String = "main",
    val autoOn: Boolean = false,
    val percent: Int = 10,
    val source: String = "Salary",
    val buffer: Double = 3500.0,
    val lastAutoMonth: String = "",
    val roundOn: Boolean = false,
    val roundTo: Int = 10,
    val roundSince: String = "",
    val rulesJson: String = "[]",
    val smtOn: Boolean = false,
    val smtStep: Int = 1,
    val smtNext: String = "",
    val dismissedJson: String = "[]",
    val challengeSince: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Something the user holds in Investments: a mutual fund ("mf") or a stock ("stock"). [code] is the mfapi.in scheme code
 * for a fund or the Yahoo Finance symbol for a stock; blank means no live price, so [price] is whatever was typed in.
 * Synced as `inv_holdings`.
 */
@Entity(tableName = "inv_holdings", indices = [Index(value = ["syncId"], unique = true)])
data class InvHolding(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val kind: String = "mf",
    val code: String = "",
    val price: Double = 0.0,       // last known price of one unit / share
    val prevPrice: Double = 0.0,   // the price one trading day before [price] (for "today")
    val priceDate: String = "",    // YYYY-MM-DD that [price] belongs to
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * One purchase ("buy") or sale ("sell") of a holding. The app never places orders: this only records what was done elsewhere.
 * [amount] is the money debited (buy) or received (sell) and is never changed by editing [units].
 * [linkId] is the syncId of the expense this purchase is tied to (or of the money-back entry for a sale); blank = none.
 * [estimated] is true while [units] were worked out from the price instead of typed in. Synced as `inv_txns`.
 */
@Entity(tableName = "inv_txns", indices = [Index(value = ["syncId"], unique = true)])
data class InvTxn(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val holdingId: String,         // InvHolding.syncId
    val date: String,              // YYYY-MM-DD
    val amount: Double,
    val units: Double,
    val kind: String = "buy",
    val sipId: String = "",        // InvSip.syncId when this was a SIP instalment
    val linkId: String = "",
    val estimated: Boolean = true,
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** A monthly SIP into a holding: [amount] on day [day] of every month. [skipMonth] ("YYYY-MM") is a month the user chose to skip. Synced as `inv_sips`. */
@Entity(tableName = "inv_sips", indices = [Index(value = ["syncId"], unique = true)])
data class InvSip(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val holdingId: String,
    val amount: Double,
    val day: Int,
    val active: Boolean = true,
    val skipMonth: String = "",
    val createdAt: String = "",    // YYYY-MM-DD
    val syncId: String = java.util.UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis()
)
