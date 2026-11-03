package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A transaction detected from a bank SMS that is waiting for the user to confirm it.
 * Rows stay in the table after they are confirmed or dismissed (status changes) so that a message
 * delivered twice is never added a second time. Local only: pending rows are not cloud-synced.
 */
@Entity(tableName = "pending_transactions", indices = [Index(value = ["dedupeKey"], unique = true)])
data class PendingTransaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dedupeKey: String,
    val type: String,              // "Expense" or "Income"
    val amount: Double,
    val merchant: String,
    val date: String,              // YYYY-MM-DD
    val time: String,              // 24-hour "HH:mm" (IST), taken from the SMS timestamp
    val account: String,           // "Bank", "Credit Card" or "Cash"
    val bank: String?,
    val accountLast4: String?,
    val reference: String?,
    val confidence: String,        // Confidence enum name
    val suggestedCategory: String,
    val rawText: String?,          // only kept when the parser was not fully sure, so it can be fixed by hand
    val sender: String,
    val status: String = STATUS_PENDING,
    val receivedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_CONFIRMED = "CONFIRMED"
        const val STATUS_DISMISSED = "DISMISSED"
    }
}
