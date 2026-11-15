package com.example.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.FinanceApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Handles the buttons on a detected-transaction notification: "Log it", "Note & log", "Dismiss" and the category chips. */
class PendingActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(DetectedNotifier.EXTRA_ID, -1)
        if (id < 0) return
        val action = intent.action
        val app = context.applicationContext
        val pending = goAsync()
        var keepNotification = false
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000) {
                    val repository = (app as FinanceApplication).repository
                    when (action) {
                        DetectedNotifier.ACTION_CONFIRM -> {
                            repository.pendingDao.getById(id)?.let { PendingActions.confirm(repository, it) }
                            runCatching { com.example.ui.widget.ZenithWidget.refreshAll(app) }
                        }
                        DetectedNotifier.ACTION_NOTE -> {
                            val note = androidx.core.app.RemoteInput.getResultsFromIntent(intent)?.getCharSequence(DetectedNotifier.KEY_NOTE)?.toString()
                            repository.pendingDao.getById(id)?.let { PendingActions.confirm(repository, it, description = note) }
                            runCatching { com.example.ui.widget.ZenithWidget.refreshAll(app) }
                        }
                        DetectedNotifier.ACTION_CATEGORY -> {
                            // Only the category changes; the notification stays, redrawn with the new one highlighted.
                            val category = intent.getStringExtra(DetectedNotifier.EXTRA_CATEGORY)
                            if (!category.isNullOrBlank()) repository.pendingDao.setCategory(id, category)
                            val item = repository.pendingDao.getById(id)
                            if (item != null && item.status == com.example.data.model.PendingTransaction.STATUS_PENDING) {
                                DetectedNotifier.post(app, repository, item, alert = false)
                                keepNotification = true
                            }
                        }
                        DetectedNotifier.ACTION_DISMISS -> PendingActions.dismiss(repository, id)
                    }
                }
            } catch (t: Throwable) {
                Log.e("PendingActionReceiver", "Action failed", t)
            } finally {
                if (!keepNotification) DetectedNotifier.cancel(app, id)
                pending.finish()
            }
        }
    }
}
