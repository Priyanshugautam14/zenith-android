package com.example.domain.calendar.usecase

import com.example.domain.calendar.model.CalendarAccount
import com.example.domain.calendar.model.ZenithCalendar
import com.example.domain.calendar.model.ZenithEvent
import com.example.domain.calendar.repository.CalendarRepository
import kotlinx.coroutines.flow.Flow

class GetConnectedAccountsUseCase(private val repository: CalendarRepository) {
    operator fun invoke(): Flow<List<CalendarAccount>> = repository.getConnectedAccounts()
}

class AddAccountUseCase(private val repository: CalendarRepository) {
    suspend operator fun invoke(account: CalendarAccount) = repository.addAccount(account)
}

class RemoveAccountUseCase(private val repository: CalendarRepository) {
    suspend operator fun invoke(email: String) = repository.removeAccount(email)
}

class FetchRemoteCalendarsUseCase(private val repository: CalendarRepository) {
    suspend operator fun invoke(email: String): List<ZenithCalendar> = repository.fetchRemoteCalendars(email)
}

class GetSelectedCalendarsUseCase(private val repository: CalendarRepository) {
    operator fun invoke(): Flow<List<ZenithCalendar>> = repository.getSelectedCalendars()
}

class ToggleCalendarSelectionUseCase(private val repository: CalendarRepository) {
    suspend operator fun invoke(calendar: ZenithCalendar, isSelected: Boolean) = 
        repository.updateCalendarSelection(calendar, isSelected)
}

class FetchEventsUseCase(private val repository: CalendarRepository) {
    suspend operator fun invoke(timeMin: Long, timeMax: Long): List<ZenithEvent> = 
        repository.fetchEvents(timeMin, timeMax)
}
