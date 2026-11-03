package com.example.data.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.PendingTransaction

object DetectedNotifier {
    const val CHANNEL_ID = "detected_transactions"
    const val ACTION_CONFIRM = "com.example.action.CONFIRM_PENDING"
    const val ACTION_DISMISS = "com.example.action.DISMISS_PENDING"
    const val EXTRA_ID = "pending_id"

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

    fun show(context: Context, item: PendingTransaction) {
        if (!hasPermission(context)) return
        ensureChannel(context)

        val unreadable = item.amount <= 0.0
        val title = if (unreadable) "Bank message needs a look"
        else if (item.type == "CardPayment") "${PendingActions.amountLabel(item.amount)} card bill paid"
        else "${PendingActions.amountLabel(item.amount)} ${if (item.type == "Expense") "spent" else "received"}"
        val text = if (unreadable) "Couldn't read this one. Tap to review." else "${item.merchant} · tap to review"

        fun action(act: String, code: Int) = PendingIntent.getBroadcast(
            context, item.id * 4 + code,
            Intent(context, PendingActionReceiver::class.java).setAction(act).putExtra(EXTRA_ID, item.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            context, item.id * 4,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Lock screen shows a generic line, so amounts and merchants are not visible without unlocking.
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Transaction detected").build()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
            .addAction(0, "Dismiss", action(ACTION_DISMISS, 2))
        if (!unreadable) builder.addAction(0, "Log it", action(ACTION_CONFIRM, 1))

        runCatching { NotificationManagerCompat.from(context).notify(item.id, builder.build()) }
    }

    fun cancel(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }
}
