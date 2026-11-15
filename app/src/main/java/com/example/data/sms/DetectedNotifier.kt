package com.example.data.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.PendingTransaction
import com.example.data.repository.FinanceRepository

object DetectedNotifier {
    const val CHANNEL_ID = "detected_transactions"
    const val ACTION_CONFIRM = "com.example.action.CONFIRM_PENDING"
    const val ACTION_DISMISS = "com.example.action.DISMISS_PENDING"
    /** "Note & log": the typed text becomes the description and the item is logged. */
    const val ACTION_NOTE = "com.example.action.NOTE_PENDING"
    /** A category chip was tapped: the item's category changes and the notification is redrawn. */
    const val ACTION_CATEGORY = "com.example.action.CATEGORY_PENDING"
    const val EXTRA_ID = "pending_id"
    const val EXTRA_CATEGORY = "pending_category"
    const val KEY_NOTE = "pending_note"

    private val chipIds = intArrayOf(
        R.id.notif_chip1, R.id.notif_chip2, R.id.notif_chip3, R.id.notif_chip4, R.id.notif_chip5,
        R.id.notif_chip6, R.id.notif_chip7, R.id.notif_chip8, R.id.notif_chip9
    )
    private val rowIds = intArrayOf(R.id.notif_row1, R.id.notif_row2, R.id.notif_row3)

    /** The categories offered as chips: your expense categories, or your income sources for money received. */
    suspend fun categoriesFor(repository: FinanceRepository, item: PendingTransaction): List<String> = when (item.type) {
        "Expense" -> repository.expenseDao.getAllBudgetsOnce().map { it.category }
        "Income" -> repository.expenseDao.getAllIncomeCategoriesOnce().map { it.name }
        else -> emptyList()
    }.distinct()

    /** Shows (or redraws) the notification with the item's category chips. [alert] = false redraws it silently. */
    suspend fun post(context: Context, repository: FinanceRepository, item: PendingTransaction, alert: Boolean = true) {
        val categories = runCatching { categoriesFor(repository, item) }.getOrDefault(emptyList())
        show(context, item, categories, alert)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Detected transactions", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Transactions found in bank SMS, waiting for your confirmation"
                }
            )
        }
    }

    private fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, item: PendingTransaction, categories: List<String> = emptyList(), alert: Boolean = true) {
        if (!hasPermission(context)) return
        ensureChannel(context)

        val unreadable = item.amount <= 0.0
        val title = if (unreadable) "Bank message needs a look"
        else if (item.type == "CardPayment") "${PendingActions.amountLabel(item.amount)} card bill paid"
        else "${PendingActions.amountLabel(item.amount)} ${if (item.type == "Expense") "spent" else "received"}"
        // Card bill payments have no category or description to choose, so they keep the simple notification.
        val editable = !unreadable && item.type != "CardPayment"
        val text = if (unreadable) "Couldn't read this one. Tap to review."
        else if (editable) "${item.merchant} · ${item.suggestedCategory} · tap to edit"
        else "${item.merchant} · tap to review"

        fun action(act: String, code: Int) = PendingIntent.getBroadcast(
            context, item.id * 4 + code,
            Intent(context, PendingActionReceiver::class.java).setAction(act).putExtra(EXTRA_ID, item.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        // Tapping the notification: the quick-log card (category chips + description together) for a spend or
        // money received; the app itself for a card bill payment or a message that could not be read.
        val open = PendingIntent.getActivity(
            context, item.id * 4,
            if (editable) com.example.ui.quicklog.QuickLogLauncher.intent(context, item.id)
            else Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Lock screen shows a generic line, so amounts and merchants are not visible without unlocking.
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Transaction detected").build()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open).setAutoCancel(true)
            .setOnlyAlertOnce(!alert)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
        if (!unreadable) builder.addAction(0, "Log it", action(ACTION_CONFIRM, 1))
        if (editable) {
            // Typing here happens inside the notification; sending it logs the item with that description.
            val note = PendingIntent.getBroadcast(
                context, item.id * 4 + 3,
                Intent(context, PendingActionReceiver::class.java).setAction(ACTION_NOTE).putExtra(EXTRA_ID, item.id),
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            )
            builder.addAction(
                NotificationCompat.Action.Builder(0, "Note & log", note)
                    .addRemoteInput(RemoteInput.Builder(KEY_NOTE).setLabel("Description, e.g. lunch with team").build())
                    .build()
            )
            chips(context, item, title, text, categories)?.let {
                builder.setStyle(NotificationCompat.DecoratedCustomViewStyle()).setCustomBigContentView(it)
            }
        }
        builder.addAction(0, "Dismiss", action(ACTION_DISMISS, 2))

        runCatching { NotificationManagerCompat.from(context).notify(item.id, builder.build()) }
    }

    /**
     * The expanded view: the usual two lines, then one chip per category with the current one highlighted.
     * At most nine fit; the current category always gets a chip. Null when there is nothing to choose from.
     */
    private fun chips(context: Context, item: PendingTransaction, title: String, text: String, categories: List<String>): RemoteViews? {
        val current = item.suggestedCategory
        var shown = categories.take(chipIds.size)
        if (shown.none { it.equals(current, ignoreCase = true) }) shown = (shown.take(chipIds.size - 1) + current)
        if (shown.size < 2) return null

        val views = RemoteViews(context.packageName, R.layout.notif_detected)
        views.setTextViewText(R.id.notif_title, title)
        views.setTextViewText(R.id.notif_text, "${item.merchant} · $current")
        chipIds.forEachIndexed { i, viewId ->
            val name = shown.getOrNull(i)
            if (name == null) { views.setViewVisibility(viewId, View.INVISIBLE); return@forEachIndexed }
            val selected = name.equals(current, ignoreCase = true)
            views.setViewVisibility(viewId, View.VISIBLE)
            views.setTextViewText(viewId, name)
            views.setInt(viewId, "setBackgroundResource", if (selected) R.drawable.notif_chip_selected else R.drawable.notif_chip)
            views.setTextColor(viewId, ContextCompat.getColor(context, if (selected) R.color.notif_chip_selected_text else R.color.notif_chip_text))
            // The data URI makes each chip its own PendingIntent (extras alone would not).
            val pick = Intent(context, PendingActionReceiver::class.java).setAction(ACTION_CATEGORY)
                .setData(Uri.parse("zenith://pending/${item.id}/category/$i"))
                .putExtra(EXTRA_ID, item.id).putExtra(EXTRA_CATEGORY, name)
            views.setOnClickPendingIntent(viewId, PendingIntent.getBroadcast(context, 0, pick, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        rowIds.forEachIndexed { r, rowId -> views.setViewVisibility(rowId, if (shown.size > r * 3) View.VISIBLE else View.GONE) }
        return views
    }

    fun cancel(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }
}
