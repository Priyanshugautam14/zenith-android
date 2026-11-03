package com.example.data.calendar.repository

import android.util.Log
import com.example.data.calendar.remote.GoogleCalendarApi
import com.example.data.firebase.FirebaseService
import com.example.domain.calendar.model.CalendarAccount
import com.example.domain.calendar.model.ZenithCalendar
import com.example.domain.calendar.model.ZenithEvent
import com.example.domain.calendar.repository.CalendarRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

class CalendarRepositoryImpl(
    private val firestore: FirebaseFirestore,
    private val googleApi: GoogleCalendarApi
) : CalendarRepository {

    private val TAG = "CalendarRepo"
    
    private val currentUserId: String?
        get() = FirebaseService.auth?.currentUser?.uid

    override fun getConnectedAccounts(): Flow<List<CalendarAccount>> = callbackFlow {
        val uid = currentUserId
        if (uid == null) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }

        val listener = firestore.collection("users").document(uid)
            .collection("calendar_accounts")
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.e(TAG, "Firestore error in getConnectedAccounts", e)
                    close(e)
                    return@addSnapshotListener
                }
                
                val accounts = snapshot?.documents?.mapNotNull { doc ->
                    CalendarAccount(
                        email = doc.id,
                        displayName = doc.getString("displayName"),
                        photoUrl = doc.getString("photoUrl"),
                        lastSynced = doc.getLong("lastSynced") ?: 0L
                    )
                } ?: emptyList()
                trySend(accounts)
            }
        
        awaitClose { listener.remove() }
    }

    override suspend fun addAccount(account: CalendarAccount) {
        val uid = currentUserId ?: throw Exception("User not authenticated")
        val data = mapOf(
            "displayName" to account.displayName,
            "photoUrl" to account.photoUrl,
            "lastSynced" to account.lastSynced
        )
        firestore.collection("users").document(uid)
            .collection("calendar_accounts").document(account.email)
            .set(data, SetOptions.merge()).await()
    }

    override suspend fun removeAccount(email: String) {
        val uid = currentUserId ?: throw Exception("User not authenticated")
        firestore.collection("users").document(uid)
            .collection("calendar_accounts").document(email).delete().await()
    }

    override suspend fun fetchRemoteCalendars(email: String): List<ZenithCalendar> {
        val remoteCalendars = googleApi.fetchCalendarList(email)
        val selected = getSelectedCalendars().first()
        
        // Merge with selection status from Firestore
        return remoteCalendars.map { remote ->
            remote.copy(isSelected = selected.any { it.id == remote.id && it.accountEmail == remote.accountEmail })
        }
    }

    override fun getSelectedCalendars(): Flow<List<ZenithCalendar>> = callbackFlow {
        val uid = currentUserId
        if (uid == null) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }

        val listener = firestore.collection("users").document(uid)
            .collection("selected_calendars")
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.e(TAG, "Firestore error in getSelectedCalendars", e)
                    close(e)
                    return@addSnapshotListener
                }
                
                val calendars = snapshot?.documents?.mapNotNull { doc ->
                    ZenithCalendar(
                        id = doc.getString("id") ?: "",
                        accountEmail = doc.getString("accountEmail") ?: "",
                        summary = doc.getString("summary") ?: "",
                        description = doc.getString("description"),
                        backgroundColor = doc.getString("backgroundColor"),
                        isSelected = true,
                        primary = doc.getBoolean("primary") ?: false
                    )
                } ?: emptyList()
                trySend(calendars)
            }
        
        awaitClose { listener.remove() }
    }

    override suspend fun updateCalendarSelection(calendar: ZenithCalendar, isSelected: Boolean) {
        val uid = currentUserId ?: throw Exception("User not authenticated")
        val docId = "${calendar.accountEmail}_${calendar.id}".replace("/", "_") // Safe ID
        val docRef = firestore.collection("users").document(uid)
            .collection("selected_calendars").document(docId)
            
        if (isSelected) {
            val data = mapOf(
                "id" to calendar.id,
                "accountEmail" to calendar.accountEmail,
                "summary" to calendar.summary,
                "description" to calendar.description,
                "backgroundColor" to calendar.backgroundColor,
                "primary" to calendar.primary
            )
            docRef.set(data, SetOptions.merge()).await()
        } else {
            docRef.delete().await()
        }
    }

    override suspend fun fetchEvents(timeMin: Long, timeMax: Long): List<ZenithEvent> {
        val selected = getSelectedCalendars().first()
        Log.d(TAG, "Syncing events. Selected calendars count: ${selected.size}")

        val allEvents = mutableListOf<ZenithEvent>()
        
        selected.forEach { calendar ->
            try {
                val events = googleApi.fetchEvents(calendar.accountEmail, calendar.id, timeMin, timeMax)
                allEvents.addAll(events)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch events for ${calendar.accountEmail}: ${e.message}")
            }
        }

        return allEvents.sortedBy { it.startTime }
    }

    /**
     * Like [fetchEvents], but returns null if any selected calendar could not be read, so a failed
     * fetch is never mistaken for "no events" (the widget alert relies on this).
     */
    suspend fun fetchEventsOrNull(timeMin: Long, timeMax: Long): List<ZenithEvent>? {
        val all = mutableListOf<ZenithEvent>()
        for (calendar in getSelectedCalendars().first()) {
            try {
                all.addAll(googleApi.fetchEvents(calendar.accountEmail, calendar.id, timeMin, timeMax))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch events for ${calendar.accountEmail}: ${e.message}")
                return null
            }
        }
        return all.sortedBy { it.startTime }
    }
}
