package com.example.data.invest

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.FinanceApplication
import com.example.R
import com.example.data.*
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.data.model.PendingTransaction
import com.example.data.sms.DetectedNotifier
import com.example.data.sms.PendingActions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/** Investments switches that live in Profile. Kept on the phone only. */
object InvestPrefs {
    private fun p(c: Context) = c.getSharedPreferences("invest_prefs", Context.MODE_PRIVATE)
    fun recordFromSms(c: Context) = p(c).getBoolean("record_sms", true)
    fun setRecordFromSms(c: Context, on: Boolean) = p(c).edit().putBoolean("record_sms", on).apply()
    fun alertMissed(c: Context) = p(c).getBoolean("alert_missed", true)
    fun setAlertMissed(c: Context, on: Boolean) = p(c).edit().putBoolean("alert_missed", on).apply()
    fun ignored(c: Context): Set<String> = p(c).getStringSet("ignored_expenses", emptySet()) ?: emptySet()
    fun ignore(c: Context, syncId: String) = p(c).edit().putStringSet("ignored_expenses", ignored(c) + syncId).apply()
    internal fun alerted(c: Context, key: String) = p(c).getBoolean("alerted_$key", false)
    internal fun setAlerted(c: Context, key: String) = p(c).edit().putBoolean("alerted_$key", true).apply()
}

/**
 * Keeps SIPs up to date. For each active SIP whose date has come this month and has no instalment yet:
 *  1. an Investment expense of the same amount near that date (not tied to a purchase) becomes the instalment;
 *  2. otherwise a bank SMS debit still waiting for confirmation, of the same amount and worded like a fund payment,
 *     is logged as an Investment expense and becomes the instalment (so it is never counted twice);
 *  3. otherwise, once the wait is over, the SIP is reported as not seen.
 * Units are an estimate from the price on that date and can be corrected at any time.
 */
object SipEngine {
    private val lock = Mutex()
    private const val CHANNEL = "investments"

    /** Units for [amount] at the holding's price on [date]; 0 when no price is available yet (the user can fill it in). */
    suspend fun unitsFor(h: InvHolding, amount: Double, date: String): Double {
        val p = (if (h.kind == "mf" && h.code.isNotBlank()) priceOn(InvestPrices.navHistory(h.code), date) else null) ?: h.price.takeIf { it > 0 }
        return if (p != null && p > 0) amount / p else 0.0
    }

    suspend fun run(context: Context, notify: Boolean = true) = lock.withLock {
        val app = context.applicationContext as FinanceApplication
        val repo = app.investRepository
        val sips = repo.sipsOnce().filter { it.active }
        if (sips.isEmpty()) return@withLock
        val holdings = repo.holdingsOnce().associateBy { it.syncId }
        val today = todayIso()
        val fromSms = InvestPrefs.recordFromSms(context)
        for (sip in sips) {
            val h = holdings[sip.holdingId] ?: continue
            val txns = repo.txnsOnce()
            val st = sipStatus(sip, txns, today)
            if (st.state != SipState.DUE_TODAY && st.state != SipState.WAITING && st.state != SipState.NOT_SEEN) continue
            if (fromSms) {
                var match = expenseForSip(sip, st.due, unmatchedInvestExpenses(repo.finance.allExpenses.first(), txns, InvestPrefs.ignored(context)))
                if (match == null) {
                    val pending = repo.finance.pendingDao.observePending().first().firstOrNull { p ->
                        p.type == "Expense" && Math.abs(p.amount - sip.amount) < 1.0 && daysBetween(st.due, p.date) in -2..10 &&
                            looksLikeSip(p.merchant + " " + (p.rawText ?: ""), h.name)
                    }
                    if (pending != null && PendingActions.confirm(repo.finance, pending, INVEST_CATEGORY, h.name)) {
                        DetectedNotifier.cancel(context, pending.id)
                        match = expenseForSip(sip, st.due, unmatchedInvestExpenses(repo.finance.allExpenses.first(), txns, emptySet()))
                    }
                }
                if (match != null) {
                    val units = unitsFor(h, sip.amount, match.date)
                    repo.recordPurchase(h, match.amount, match.date, units, estimated = true, logExpense = false, sipId = sip.syncId, linkId = match.syncId)
                    if (notify) post(context, sip.syncId.hashCode(), "SIP recorded · ${inr0(match.amount)}",
                        "${h.name}" + (if (units > 0) " · ${fmtUnits(units)} units (estimated)" else "") + ". Matched to your bank debit, so no second expense was added.")
                    continue
                }
            }
            val key = "${sip.syncId}_${today.take(7)}"
            if (st.state == SipState.NOT_SEEN && notify && InvestPrefs.alertMissed(context) && !InvestPrefs.alerted(context, key)) {
                InvestPrefs.setAlerted(context, key)
                post(context, sip.syncId.hashCode() + 1, "SIP missed? ${inr0(sip.amount)}", "${h.name} was due on ${prettyDay(st.due)} and no bank debit was seen. Open Investments to mark it paid or skip this month.")
            }
        }
    }

    private fun post(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Investments", NotificationManager.IMPORTANCE_DEFAULT))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.mipmap.ic_launcher).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(open).build()
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }
}

/** Background check, twice a day while online: refreshes prices and runs [SipEngine]. */
class SipWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching {
            val app = applicationContext as FinanceApplication
            if (app.investRepository.holdingsOnce().isNotEmpty()) { app.investRepository.refreshPrices(); SipEngine.run(applicationContext) }
        }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "invest_sip_check", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SipWorker>(12, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            )
        }
    }
}
