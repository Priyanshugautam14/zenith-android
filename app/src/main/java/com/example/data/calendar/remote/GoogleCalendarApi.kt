package com.example.data.calendar.remote

import android.content.Context
import android.util.Log
import com.example.domain.calendar.model.ZenithCalendar
import com.example.domain.calendar.model.ZenithEvent
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.calendar.Calendar
import com.google.api.services.calendar.CalendarScopes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections

class GoogleCalendarApi(private val context: Context) {
    private val TAG = "GoogleCalendarApi"

    private fun getService(email: String): Calendar {
        val credential = GoogleAccountCredential.usingOAuth2(
            context,
            Collections.singleton("https://www.googleapis.com/auth/calendar")
        ).apply {
            selectedAccountName = email
        }

        return Calendar.Builder(
            NetHttpTransport(),
            GsonFactory.getDefaultInstance(),
            credential
        ).setApplicationName("Zenith").build()
    }

    suspend fun fetchCalendarList(email: String): List<ZenithCalendar> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "API Request: calendarList.list() for $email")
            val service = getService(email)
            val calendarList = service.calendarList().list().execute().items ?: emptyList()
            Log.d(TAG, "API Response: Found ${calendarList.size} raw calendars.")
            
            // Requested logging loop
            for (calendar in calendarList) {
                Log.d("Calendar", "Name=${calendar.summary}")
                Log.d("Calendar", "ID=${calendar.id}")
            }
            
            calendarList.map { item ->
                ZenithCalendar(
                    id = item.id,
                    accountEmail = email,
                    summary = item.summary ?: "Untitled",
                    description = item.description,
                    backgroundColor = item.backgroundColor,
                    primary = item.primary ?: false
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "API Error: calendarList.list() failed for $email", e)
            throw e
        }
    }

    suspend fun fetchEvents(
        email: String,
        calendarId: String,
        timeMin: Long,
        timeMax: Long
    ): List<ZenithEvent> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "API Request: events.list() for $email [ID: $calendarId]")
            val service = getService(email)
            
            val events = service.events().list(calendarId)
                .setTimeMin(com.google.api.client.util.DateTime(timeMin))
                .setTimeMax(com.google.api.client.util.DateTime(timeMax))
                .setOrderBy("startTime")
                .setSingleEvents(true)
                .execute()
                .items ?: emptyList()
            Log.d(TAG, "API Response: Found ${events.size} events for $calendarId")

            events.map { event ->
                val start = event.start.dateTime?.value ?: event.start.date?.value ?: 0L
                val end = event.end.dateTime?.value ?: event.end.date?.value ?: 0L
                
                val confLink = event.conferenceData?.entryPoints?.find { it.entryPointType == "video" }?.uri 
                    ?: event.hangoutLink
                
                val zenithAttendees = event.attendees?.map { attendee ->
                    com.example.domain.calendar.model.ZenithAttendee(
                        email = attendee.email ?: "",
                        displayName = attendee.displayName,
                        photoUrl = null, // Calendar API doesn't provide this directly
                        isOrganizer = attendee.organizer ?: false,
                        responseStatus = attendee.responseStatus
                    )
                } ?: emptyList()

                val zenithReminders = event.reminders?.overrides?.map { 
                    "${it.minutes} minutes before via ${it.method}"
                } ?: emptyList()

                ZenithEvent(
                    id = event.id,
                    calendarId = calendarId,
                    accountEmail = email,
                    title = event.summary ?: "No Title",
                    description = event.description,
                    location = event.location,
                    startTime = start,
                    endTime = end,
                    isAllDay = event.start.dateTime == null,
                    isRecurring = event.recurringEventId != null,
                    status = event.status,
                    htmlLink = event.htmlLink,
                    conferenceLink = confLink,
                    attendees = zenithAttendees,
                    reminders = zenithReminders,
                    creatorEmail = event.creator?.email,
                    color = event.colorId
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching events for $email: ${e.message}")
            throw e
        }
    }
}
