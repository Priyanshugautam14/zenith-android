package com.example.data.sms

import com.example.data.Confidence
import com.example.data.LocalParserEngine
import com.example.data.ParserResult
import com.example.data.model.PendingTransaction
import com.example.data.repository.FinanceRepository

/**
 * Turns one incoming bank SMS into a pending transaction (or nothing).
 * Called from the SMS receiver; does only fast local work (parse + one database insert).
 */
object SmsIngestor {
    private const val KEEP_RESOLVED_MS = 60L * 24 * 60 * 60 * 1000

    /** Returns the stored item, or null when the message was skipped, ignored or already seen. */
    suspend fun ingest(repository: FinanceRepository, sender: String, body: String, timestamp: Long): PendingTransaction? {
        if (!BankSenders.matches(sender)) return null

        val item: PendingTransaction = when (val result = LocalParserEngine.parseMessage(body, sender, timestamp)) {
            is ParserResult.Success -> {
                val t = result.transaction
                PendingTransaction(
                    dedupeKey = SmsKeys.dedupeKey(sender, body, timestamp, t.bank, t.reference),
                    type = t.type, amount = t.amount, merchant = t.merchant,
                    date = t.date, time = SmsKeys.istTime(timestamp),
                    account = t.account, bank = t.bank, accountLast4 = t.accountLast4, reference = t.reference,
                    confidence = t.confidence.name,
                    suggestedCategory = CategorySuggester.suggest(repository.expenseDao, t),
                    // The raw text is kept only when the parser was not sure, so you can fix it by hand.
                    rawText = if (t.confidence == Confidence.HIGH) null else body,
                    sender = sender, receivedAt = timestamp
                )
            }
            is ParserResult.Failure -> {
                if (result.ignored) return null
                // Looked like a bank transaction but could not be read: keep it so it is not silently lost.
                PendingTransaction(
                    dedupeKey = SmsKeys.dedupeKey(sender, body, timestamp, null, null),
                    type = "Expense", amount = 0.0, merchant = "Unreadable bank message",
                    date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(timestamp)),
                    time = SmsKeys.istTime(timestamp),
                    account = "Bank", bank = null, accountLast4 = null, reference = null,
                    confidence = Confidence.LOW.name, suggestedCategory = "Others",
                    rawText = body, sender = sender, receivedAt = timestamp
                )
            }
        }

        val id = repository.pendingDao.insert(item)
        if (id == -1L) return null // already seen
        runCatching { repository.pendingDao.deleteResolvedBefore(System.currentTimeMillis() - KEEP_RESOLVED_MS) }
        return item.copy(id = id.toInt())
    }
}
