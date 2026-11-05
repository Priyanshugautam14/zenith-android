package com.example.data

/** What the on-device receipt scanner read from an image, before it is saved as an expense or income. */
data class TransactionAnalysisResult(
    val type: String, // "Expense" or "Income"
    val amount: Double,
    val categoryOrSource: String,
    val account: String, // "Bank", "Emergency Fund", "Cash"
    val description: String,
    val date: String, // YYYY-MM-DD
    val time: String, // HH:MM
    val explanation: String
)
