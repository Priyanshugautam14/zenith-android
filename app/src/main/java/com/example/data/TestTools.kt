package com.example.data

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.PendingTransaction
import com.example.data.repository.FinanceRepository
import com.example.data.sms.AutoDetectPrefs
import com.example.data.sms.DetectedNotifier
import com.example.data.sms.PendingActions
import com.example.data.sms.SmsIngestor
import com.example.ui.quicklog.QuickLogLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The in-app tester (Profile → Test tools). It makes a pretend bank SMS and sends it through the very
 * same steps a real one takes (reading the text, the waiting list, the notification, the card that opens by
 * itself), so nothing has to be paid to try a change.
 *
 * Everything it creates is marked: the pretend SMS comes from a sender starting with "ZT-", and whatever gets
 * logged from it has a description starting with "[TEST] ". "Remove all test data" deletes exactly those.
 */
object TestTools {
    const val SENDER_PREFIX = "ZT-"
    const val MARK = "[TEST] "

    enum class Kind(val label: String) {
        SPEND("Spend from bank"),
        CARD_SPEND("Spend on credit card"),
        RECEIVED("Money received"),
        CARD_BILL("Card bill payment"),
        UNREADABLE("Unreadable message")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isTest(item: PendingTransaction): Boolean = item.sender.startsWith(SENDER_PREFIX)

    private fun amountText(amount: Double) = String.format(Locale.US, "%.2f", amount)

    /** The pretend SMS: sender and text, in the wording the banks really use. The reference is new every time. */
    fun message(kind: Kind, amount: Double, merchant: String, now: Long): Pair<String, String> {
        val d = Date(now)
        fun f(p: String) = SimpleDateFormat(p, Locale.US).format(d)
        val ref = (600_000_000_000L + now % 100_000_000_000L).toString()
        val name = merchant.trim().ifBlank { "Swiggy" }
        val amt = amountText(amount)
        return when (kind) {
            Kind.SPEND -> "${SENDER_PREFIX}HDFCBK-S" to
                "Sent Rs.$amt From HDFC Bank A/C *1234 To $name On ${f("dd/MM/yy")} Ref $ref Not You? Call 18002586161/SMS BLOCK UPI to 7308080808"
            Kind.CARD_SPEND -> "${SENDER_PREFIX}ICICIT-S" to
                "INR $amt spent using ICICI Bank Card XX4321 on ${f("dd-MMM-yy")} on ${name.uppercase(Locale.US)}. Avl Limit: INR 9,000.00. If not you, call 18002662/SMS BLOCK 4321 to 9215676766 (${f("HH:mm:ss")})"
            Kind.RECEIVED -> "${SENDER_PREFIX}ICICIT-S" to
                "Dear Customer, Acct XX123 is credited with Rs $amt on ${f("dd-MMM-yy")} from ${name.uppercase(Locale.US)}. UPI:$ref-ICICI Bank."
            Kind.CARD_BILL -> "${SENDER_PREFIX}HDFCBK-S" to
                "Payment of Rs. $amt has been received on your HDFC Bank Credit Card ending 4321 on ${f("dd-MMM-yyyy")}. Ref $ref"
            Kind.UNREADABLE -> "${SENDER_PREFIX}HDFCBK-S" to
                "HDFC Bank: Rs.$amt at $name on ${f("dd/MM/yy")}. Ref $ref"
        }
    }

    /**
     * Sends one pretend SMS through the real steps, after [delaySeconds] (so you can leave the app or lock the
     * phone first). [onResult] gets one line saying what happened.
     */
    fun fire(context: Context, repository: FinanceRepository, kind: Kind, amount: Double, merchant: String, delaySeconds: Int, onResult: (String) -> Unit) {
        val app = context.applicationContext
        scope.launch {
            if (delaySeconds > 0) delay(delaySeconds * 1000L)
            val result = runCatching {
                val now = System.currentTimeMillis()
                val (sender, body) = message(kind, amount, merchant, now)
                val item = SmsIngestor.ingest(repository, sender, body, now)
                    ?: return@runCatching "The app skipped this message, the same way it would skip a real one it does not treat as a transaction."
                DetectedNotifier.post(app, repository, item)
                val opened = QuickLogLauncher.tryOpen(app, item)
                val what = if (item.amount <= 0.0) "Stored as an unreadable message" else "Read as ${item.type}, ${PendingActions.amountLabel(item.amount)}, ${item.merchant}, category ${item.suggestedCategory}"
                "$what. " + (if (notificationsAllowed(app)) "Notification posted. " else "Notification NOT shown: notifications are blocked for Zenith. ") +
                    (if (opened) "Card asked to open by itself." else "Card did not open by itself: ${whyNotOpened(app, item)}.")
            }.getOrElse { "Failed: ${it.message}" }
            launch(Dispatchers.Main) { onResult(result) }
        }
    }

    private fun whyNotOpened(context: Context, item: PendingTransaction): String = when {
        item.amount <= 0.0 || item.type == "CardPayment" -> "this kind only gets a notification"
        !AutoDetectPrefs.isAutoOpen(context) -> "\"Open the card by itself\" is switched off"
        !QuickLogLauncher.hasPermission(context) -> "the \"Appear on top\" permission is not given"
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true -> "the phone was locked"
        com.example.ui.quicklog.QuickLogActivity.showing -> "the card is already open, so this one joined its queue"
        else -> "the phone refused it"
    }

    fun notificationsAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Adds a marked expense or income straight to the ledger, skipping the SMS steps. */
    suspend fun addDirect(repository: FinanceRepository, expense: Boolean, amount: Double) {
        val now = Date()
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val time = SimpleDateFormat("HH:mm", Locale.US).format(now)
        val (month, year) = PendingActions.monthAndYear(date)
        if (expense) {
            val category = repository.expenseDao.getAllBudgetsOnce().map { it.category }.let { all -> all.firstOrNull { it.equals("Others", true) } ?: all.firstOrNull() ?: "Others" }
            repository.insertExpense(ExpenseEntry(date = date, month = month, year = year, time = time, category = category, amount = amount, description = MARK + "expense", source = "Bank"))
        } else {
            val source = repository.expenseDao.getAllIncomeCategoriesOnce().map { it.name }.let { all -> all.firstOrNull { it.equals("Others", true) } ?: all.firstOrNull() ?: "Others" }
            repository.insertIncome(IncomeEntry(date = date, month = month, year = year, time = time, source = source, destination = "Bank", amount = amount, description = MARK + "income"))
        }
    }

    /** How many marked entries are in the ledger and how many pretend messages are still waiting. */
    suspend fun counts(repository: FinanceRepository): Pair<Int, Int> {
        val logged = repository.allExpenses.first().count { it.description.startsWith(MARK) } +
            repository.allIncomes.first().count { it.description.startsWith(MARK) } +
            repository.allCardPayments.first().count { it.note.startsWith(MARK) }
        val waiting = repository.pendingTransactions.first().count { isTest(it) }
        return logged to waiting
    }

    /** Deletes every marked entry (here and in the cloud) and clears the pretend messages still waiting. Returns how many were removed. */
    suspend fun cleanup(context: Context, repository: FinanceRepository): Int {
        var n = 0
        repository.allExpenses.first().filter { it.description.startsWith(MARK) }.forEach { repository.deleteExpenseById(it.id); n++ }
        repository.allIncomes.first().filter { it.description.startsWith(MARK) }.forEach { repository.deleteIncomeById(it.id); n++ }
        repository.allCardPayments.first().filter { it.note.startsWith(MARK) }.forEach { repository.deleteCardPaymentById(it.id); n++ }
        repository.pendingTransactions.first().filter { isTest(it) }.forEach {
            PendingActions.dismiss(repository, it.id); DetectedNotifier.cancel(context.applicationContext, it.id); n++
        }
        runCatching { com.example.ui.widget.ZenithWidget.refreshAll(context.applicationContext) }
        return n
    }
}
