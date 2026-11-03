package com.example.data.sms

import com.example.data.local.ExpenseDao
import com.example.data.model.CategoryBudget
import com.example.data.model.IncomeCategory
import com.example.data.ParsedTransaction
import kotlinx.coroutines.flow.first

/**
 * Picks a starting category for a detected transaction. Order: what you chose for the same merchant
 * last time, then a few keyword rules, then "Others". You can always change it before confirming.
 */
object CategorySuggester {

    private val keywordRules: List<Pair<Regex, String>> = listOf(
        Regex("""zepto|swiggy|zomato|blinkit|instamart|bigbasket|dominos|domino's|mcdonald|kfc|pizza|burger|cafe|restaurant|bakery|dmart|starbucks""", RegexOption.IGNORE_CASE) to "Food",
        Regex("""rapido|uber|\bola\b|irctc|redbus|metro|petrol|fuel|indian oil|bharat petroleum|hp pay|fastag|makemytrip""", RegexOption.IGNORE_CASE) to "Traveling Costs"
    )

    internal fun keywordCategory(merchant: String): String? =
        keywordRules.firstOrNull { it.first.containsMatchIn(merchant) }?.second

    suspend fun suggest(dao: ExpenseDao, tx: ParsedTransaction): String {
        if (tx.type == "CardPayment") return "Others"
        return if (tx.type == "Expense") {
            val known: List<CategoryBudget> = dao.getAllCategoryBudgets().first()
            dao.lastCategoryForDescription(tx.merchant)
                ?: keywordCategory(tx.merchant)?.takeIf { wanted -> known.any { it.category.equals(wanted, ignoreCase = true) } }
                ?: "Others"
        } else {
            val known: List<IncomeCategory> = dao.getAllIncomeCategories().first()
            dao.lastIncomeSourceForDescription(tx.merchant)
                ?: known.firstOrNull { it.name.equals("Others", ignoreCase = true) }?.name
                ?: "Others"
        }
    }
}
