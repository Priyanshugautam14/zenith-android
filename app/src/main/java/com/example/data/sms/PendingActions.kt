package com.example.data.sms

import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.PendingTransaction
import com.example.data.repository.FinanceRepository
import java.util.Locale

/** Confirm / dismiss, shared by the in-app list and the notification buttons so both behave identically. */
object PendingActions {

    private val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    internal fun monthAndYear(date: String): Pair<String, Int> {
        val p = date.split("-")
        val y = p.getOrNull(0)?.toIntOrNull() ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val m = (p.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        return months[m - 1] to y
    }

    /** Logs the item. Returns false if it was already confirmed or dismissed (so nothing is added twice). */
    suspend fun confirm(
        repository: FinanceRepository,
        item: PendingTransaction,
        category: String? = null,
        description: String? = null
    ): Boolean {
        if (repository.pendingDao.claim(item.id, PendingTransaction.STATUS_CONFIRMED) == 0) return false
        val (month, year) = monthAndYear(item.date)
        val chosen = category?.takeIf { it.isNotBlank() } ?: item.suggestedCategory
        // Items made by the in-app tester are marked, so "Remove all test data" can find what they logged.
        val test = com.example.data.TestTools.isTest(item)
        val mark = if (test) com.example.data.TestTools.MARK else ""
        val text = mark + (description?.trim()?.takeIf { it.isNotBlank() } ?: item.merchant)
        if (item.type == "CardPayment") {
            // Match the card by its last 4 digits; otherwise it goes to the first card.
            val cards = repository.cardsOnce()
            val card = item.accountLast4?.let { l4 -> cards.firstOrNull { it.last4.isNotBlank() && it.last4 == l4 } }
            repository.insertCardPayment(
                com.example.data.model.CardPayment(
                    date = item.date, month = month, year = year, time = item.time, amount = item.amount,
                    note = mark + "Card bill payment (from SMS)", source = card?.source ?: "Credit Card"
                )
            )
        } else if (item.type == "Expense") {
            repository.insertExpense(
                ExpenseEntry(
                    date = item.date, month = month, year = year, time = item.time,
                    category = chosen, amount = item.amount, description = text, source = item.account,
                    // "sms-" marks a purchase read from a bank message, not typed in: a guarded savings pot releases money for it at once.
                    syncId = (if (test) "" else com.example.data.DETECTED_PREFIX) + java.util.UUID.randomUUID().toString()
                )
            )
            if (chosen == "Investment" && !test) repository.addToInvestment(text, item.amount)
        } else {
            repository.insertIncome(
                IncomeEntry(
                    date = item.date, month = month, year = year, time = item.time,
                    source = chosen, destination = item.account, amount = item.amount, description = text
                )
            )
        }
        return true
    }

    suspend fun dismiss(repository: FinanceRepository, id: Int): Boolean =
        repository.pendingDao.claim(id, PendingTransaction.STATUS_DISMISSED) > 0

    fun amountLabel(amount: Double): String =
        if (amount % 1.0 == 0.0) String.format(Locale.US, "₹%,.0f", amount) else String.format(Locale.US, "₹%,.2f", amount)
}
