package com.example.ui.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.calendar.remote.GoogleCalendarApi
import com.example.data.calendar.repository.CalendarRepositoryImpl
import com.example.data.firebase.FirebaseService
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit

/**
 * Keeps the widget's meetings fresh without the app being open: reads the next 7 days from the selected
 * calendars, saves them for the widget, sets the next alert alarm and redraws.
 */
class MeetingSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        if (FirebaseService.auth?.currentUser == null) return Result.success() // signed out: nothing to show
        val repo = CalendarRepositoryImpl(FirebaseFirestore.getInstance(), GoogleCalendarApi(app))
        val now = System.currentTimeMillis()
        // Start a little in the past so a meeting that began a few minutes ago is still included.
        // A failed read keeps the old cache instead of wiping it (null = could not read every calendar).
        val events = runCatching { repo.fetchEventsOrNull(now - 15 * 60_000L, now + 7 * 24 * 3_600_000L) }.getOrNull()
            ?: return Result.retry()
        WidgetEventCache.save(app, events)
        MeetingAlarms.scheduleNext(app)
        ZenithWidget.refreshAll(app)
        return Result.success()
    }
}

object MeetingSync {
    /** Fetch calendar events right now (used by the widget's refresh button). */
    fun syncNow(context: Context) {
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "meeting_sync_now", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<MeetingSyncWorker>().setConstraints(online).build()
        )
    }

    /** Call once at app start: a sync now, then one every 15 minutes (the shortest WorkManager allows) while online. */
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork(
            "meeting_sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MeetingSyncWorker>(15, TimeUnit.MINUTES).setConstraints(online).build()
        )
        wm.enqueueUniqueWork(
            "meeting_sync_now", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<MeetingSyncWorker>().setConstraints(online).build()
        )
    }
}
