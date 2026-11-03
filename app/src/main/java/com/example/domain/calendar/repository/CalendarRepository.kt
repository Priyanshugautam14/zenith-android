package com.example.domain.calendar.repository

import com.example.domain.calendar.model.CalendarAccount
import com.example.domain.calendar.model.ZenithCalendar
import com.example.domain.calendar.model.ZenithEvent
import kotlinx.coroutines.flow.Flow

interface CalendarRepository {
    // Account Management
    fun getConnectedAccounts(): Flow<List<CalendarAccount>>
    suspend fun addAccount(account: CalendarAccount)
    suspend fun removeAccount(email: String)

    // Calendar Management
    suspend fun fetchRemoteCalendars(email: String): List<ZenithCalendar>
    fun getSelectedCalendars(): Flow<List<ZenithCalendar>>
    suspend fun updateCalendarSelection(calendar: ZenithCalendar, isSelected: Boolean)

    // Event Management
    suspend fun fetchEvents(timeMin: Long, timeMax: Long): List<ZenithEvent>
}
