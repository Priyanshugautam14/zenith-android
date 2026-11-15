package com.example.data.sync

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.example.data.firebase.FirebaseService
import com.example.data.repository.FinanceRepository
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * "Erase data" (Profile → Erase data). Two independent choices: the cloud, and this phone.
 *
 *  - Cloud only: every document in the account's cloud space is deleted for good. The phone keeps its data and
 *    sync is paused, so nothing is uploaded again until the user turns sync back on.
 *  - Phone only: everything stored on the phone is deleted. The cloud is untouched and sync is paused, so the
 *    data does not come straight back down.
 *  - Both: everything goes, and sync carries on as it was (there is nothing left to disagree about).
 *
 * The listeners are always stopped first. If they were left running while cloud documents disappeared, the
 * phone would take that as "deleted on another device" and remove its own copies.
 */
object DataEraser {
    private const val TAG = "DataEraser"

    /** Every collection the app (now or in an earlier version) or the website keeps under the account. */
    val CLOUD_COLLECTIONS: List<String> =
        (Col.values().map { it.path } + listOf("tasks", "calendar_accounts", "selected_calendars")).distinct()

    /** Deletes every document in the account's cloud space. Returns how many were deleted. Throws if the cloud cannot be reached. */
    private suspend fun eraseCloud(uid: String): Int = withContext(Dispatchers.IO) {
        val db = FirebaseService.firestore ?: throw IllegalStateException("Cloud is not set up on this phone")
        db.enableNetwork().await()
        // Anything still waiting to upload goes first, so it cannot arrive after the erase and bring data back.
        withTimeoutOrNull(20_000) { db.waitForPendingWrites().await() }
        val base = db.collection("users").document(uid)
        var deleted = 0
        withTimeout(180_000) {
            CLOUD_COLLECTIONS.forEach { name ->
                while (true) {
                    val docs = base.collection(name).limit(400).get(Source.SERVER).await().documents
                    if (docs.isEmpty()) break
                    val batch = db.batch()
                    docs.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                    deleted += docs.size
                }
            }
        }
        deleted
    }

    /** Deletes everything stored on the phone: all records, the waiting bank messages and their notifications. Settings (theme, lock) stay. */
    private suspend fun erasePhone(context: Context, repository: FinanceRepository) = withContext(Dispatchers.IO) {
        repository.clearAllData()
        repository.pendingDao.clearAll()
        com.example.FinanceApplication.instance.database.investDao().let { it.clearHoldings(); it.clearTxns(); it.clearSips() }
        runCatching { NotificationManagerCompat.from(context).cancelAll() }
        runCatching { com.example.ui.widget.ZenithWidget.refreshAll(context.applicationContext) }
        Unit
    }

    /**
     * Runs the erase the user confirmed. [uid] is null when nobody is signed in (then only the phone can be erased).
     * Returns a sentence for the user saying what happened.
     */
    suspend fun erase(context: Context, repository: FinanceRepository, uid: String?, cloud: Boolean, phone: Boolean): String {
        if (!cloud && !phone) return "Nothing was erased."
        if (cloud && uid == null) return "Sign in to erase cloud data. Nothing was erased."
        val wasPaused = SyncPause.isPaused
        LiveSync.stop()

        var cloudCount = 0
        if (cloud) {
            try {
                cloudCount = eraseCloud(uid!!)
            } catch (t: Throwable) {
                Log.w(TAG, "cloud erase failed", t)
                // Put things back the way they were; the phone has not been touched.
                if (wasPaused) SyncPause.pause(SyncPause.pausedUntil.value) else LiveSync.start(uid!!)
                return "Could not finish erasing the cloud (${t.message ?: "no connection"}). Some cloud data may remain. Nothing was erased from this phone. Check the internet and try again."
            }
        }
        if (phone) erasePhone(context, repository)

        return when {
            cloud && phone -> {
                uid?.let { LiveSync.resetCursors(it); LiveSync.setWiped(it, cloud = false, phone = false) }
                if (wasPaused) SyncPause.pause(SyncPause.pausedUntil.value) else uid?.let { LiveSync.start(it) }
                "Erased $cloudCount cloud ${if (cloudCount == 1) "record" else "records"} and everything on this phone."
            }
            cloud -> {
                LiveSync.setWiped(uid!!, cloud = true, phone = null)
                SyncPause.pause(Long.MAX_VALUE)
                "Erased $cloudCount cloud ${if (cloudCount == 1) "record" else "records"}. Your data is still on this phone, and cloud sync is paused. Turn sync back on in Profile to upload it again."
            }
            else -> {
                uid?.let { LiveSync.setWiped(it, cloud = null, phone = true) }
                if (uid != null) SyncPause.pause(Long.MAX_VALUE)
                "Erased everything on this phone." + if (uid != null) " Your cloud data is untouched, and cloud sync is paused. Turn sync back on in Profile to bring it back." else ""
            }
        }
    }
}
