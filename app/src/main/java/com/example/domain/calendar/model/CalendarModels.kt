package com.example.domain.calendar.model

/**
 * Represents a connected Google Account in Zenith.
 */
data class CalendarAccount(
    val email: String,
    val displayName: String?,
    val photoUrl: String?,
    val lastSynced: Long = System.currentTimeMillis()
)

/**
 * Represents a specific Google Calendar.
 */
data class ZenithCalendar(
    val id: String,
    val accountEmail: String,
    val summary: String,
    val description: String?,
    val backgroundColor: String?,
    val isSelected: Boolean = false,
    val primary: Boolean = false
)

/**
 * Represents a standardized Calendar Event in Zenith.
 */
data class ZenithEvent(
    val id: String,
    val calendarId: String,
    val accountEmail: String,
    val title: String,
    val description: String?,
    val location: String?,
    val startTime: Long,
    val endTime: Long,
    val isAllDay: Boolean = false,
    val isRecurring: Boolean = false,
    val status: String?,
    val htmlLink: String?,
    val conferenceLink: String? = null,
    val attendees: List<ZenithAttendee> = emptyList(),
    val reminders: List<String> = emptyList(),
    val creatorEmail: String? = null,
    val color: String? = null
)

/**
 * Represents an event attendee.
 */
data class ZenithAttendee(
    val email: String,
    val displayName: String?,
    val photoUrl: String? = null,
    val isOrganizer: Boolean = false,
    val responseStatus: String? = null // "accepted", "declined", "tentative", "needsAction"
)
