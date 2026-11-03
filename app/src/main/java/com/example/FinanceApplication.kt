package com.example

import android.app.Application
import com.example.data.firebase.FirebaseService
import com.example.data.local.AppDatabase
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FinanceApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob())

    val database by lazy { AppDatabase.getDatabase(this, applicationScope) }
    val repository by lazy { FinanceRepository(database.expenseDao(), database.taskDao(), database.deletedSyncItemDao(), database.pendingTransactionDao()) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        FirebaseService.initialize(this)
        com.example.data.sync.LiveSync.init(this, database.expenseDao(), database.taskDao())
        com.example.data.sync.SyncPause.init(this)
        // Keeps the widget's meeting alert correct even when the app is never opened.
        runCatching { com.example.ui.widget.MeetingSync.schedule(this) }
        // Redraw home-screen widgets with fresh data whenever the app process starts
        // (also clears the loading state a widget shows right after an app update).
        applicationScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.example.ui.widget.ZenithWidget.refreshAll(this@FinanceApplication) }
        }
    }

    companion object {
        lateinit var instance: FinanceApplication
            private set
    }
}
