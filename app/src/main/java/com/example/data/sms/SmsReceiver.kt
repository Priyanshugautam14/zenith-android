package com.example.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.FinanceApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Wakes up for every incoming SMS. It does the minimum: check the switch, check the sender,
 * then hand the text to [SmsIngestor] (a local parse + insert, a few milliseconds).
 * No network is touched here; cloud sync only happens later, when you confirm an item.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext
        if (!AutoDetectPrefs.isEnabled(app)) return

        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (parts.isNullOrEmpty()) return
        val sender = parts[0].originatingAddress ?: return
        if (!BankSenders.matches(sender)) return // privacy gate: nothing else is read

        val body = parts.joinToString("") { it.messageBody ?: "" }
        val timestamp = parts[0].timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000) {
                    val repository = (app as FinanceApplication).repository
                    SmsIngestor.ingest(repository, sender, body, timestamp)?.let {
                        DetectedNotifier.post(app, repository, it)
                        // With "Open the card by itself" on, the category + description card appears without a tap.
                        com.example.ui.quicklog.QuickLogLauncher.tryOpen(app, it)
                    }
                }
            } catch (t: Throwable) {
                Log.e("SmsReceiver", "Could not process bank SMS", t)
            } finally {
                pending.finish()
            }
        }
    }
}
