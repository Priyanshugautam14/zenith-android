package com.example.presentation.calendar.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.calendar.model.CalendarAccount
import com.example.domain.calendar.model.ZenithCalendar
import com.example.domain.calendar.model.ZenithEvent
import com.example.domain.calendar.usecase.*
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class CalendarViewModel(
    private val getConnectedAccountsUseCase: GetConnectedAccountsUseCase,
    private val addAccountUseCase: AddAccountUseCase,
    private val removeAccountUseCase: RemoveAccountUseCase,
    private val fetchRemoteCalendarsUseCase: FetchRemoteCalendarsUseCase,
    private val getSelectedCalendarsUseCase: GetSelectedCalendarsUseCase,
    private val toggleCalendarSelectionUseCase: ToggleCalendarSelectionUseCase,
    private val fetchEventsUseCase: FetchEventsUseCase
) : ViewModel() {

    private val TAG = "CalendarViewModel"

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    init {
        observeAccounts()
        observeSelectedCalendars()
    }

    private fun observeAccounts() {
        getConnectedAccountsUseCase()
            .onEach { accounts ->
                _uiState.update { it.copy(connectedAccounts = accounts) }
                // Ensure every account has at least one calendar selected
                accounts.forEach { account ->
                    checkAndAutoSelectPrimary(account.email)
                }
            }
            .catch { e -> 
                Log.e(TAG, "Error observing accounts", e)
                _uiState.update { it.copy(error = "Firestore Permission Denied: ${e.message}") }
            }
            .launchIn(viewModelScope)
    }

    private fun observeSelectedCalendars() {
        getSelectedCalendarsUseCase()
            .onEach { calendars ->
                _uiState.update { it.copy(selectedCalendars = calendars) }
                refreshEvents()
            }
            .catch { e -> 
                Log.e(TAG, "Error observing selected calendars", e)
            }
            .launchIn(viewModelScope)
    }

    fun onGoogleAccountResult(account: GoogleSignInAccount?) {
        if (account == null) {
            Log.e(TAG, "Google Sign-In failed or cancelled")
            return
        }

        val email = account.email ?: return
        Log.d(TAG, "Adding Google Account: $email")

        viewModelScope.launch {
            try {
                val calendarAccount = CalendarAccount(
                    email = email,
                    displayName = account.displayName,
                    photoUrl = account.photoUrl?.toString()
                )
                addAccountUseCase(calendarAccount)
                fetchCalendarsForAccount(email)
            } catch (e: Exception) {
                Log.e(TAG, "Error adding account: ${e.message}")
            }
        }
    }

    fun fetchCalendarsForAccount(email: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val remoteCalendars = fetchRemoteCalendarsUseCase(email)
                _uiState.update { it.copy(remoteCalendars = remoteCalendars, isLoading = false) }
                
                // Auto-select primary calendar on first load if nothing is selected
                val hasSelection = _uiState.value.selectedCalendars.any { it.accountEmail == email }
                if (!hasSelection) {
                    val primary = remoteCalendars.find { it.primary || it.id == email }
                    if (primary != null) {
                        Log.d(TAG, "Auto-selecting primary calendar for $email")
                        toggleCalendar(primary, true)
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message, isLoading = false) }
            }
        }
    }

    fun toggleCalendar(calendar: ZenithCalendar, isSelected: Boolean) {
        viewModelScope.launch {
            try {
                toggleCalendarSelectionUseCase(calendar, isSelected)
            } catch (e: Exception) {
                Log.e(TAG, "Error toggling calendar: ${e.message}")
            }
        }
    }

    fun removeAccount(email: String) {
        viewModelScope.launch {
            try {
                removeAccountUseCase(email)
            } catch (e: Exception) {
                Log.e(TAG, "Error removing account: ${e.message}")
            }
        }
    }

    private fun checkAndAutoSelectPrimary(email: String) {
        viewModelScope.launch {
            val currentSelected = _uiState.value.selectedCalendars
            if (currentSelected.none { it.accountEmail == email }) {
                Log.d(TAG, "No selection for $email. Auto-fetching to select primary.")
                try {
                    val remote = fetchRemoteCalendarsUseCase(email)
                    val primary = remote.find { it.primary || it.id == email }
                    if (primary != null) {
                        toggleCalendar(primary, true)
                        Log.d(TAG, "Successfully auto-selected primary for $email")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Auto-selection failed for $email", e)
                }
            }
        }
    }

    private var shownYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    private var shownMonth = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)

    /** Load the events for the month grid (Sunday on/before the 1st, 42 days) of [year]/[month0] (0-based). */
    fun loadMonth(year: Int, month0: Int) {
        shownYear = year; shownMonth = month0
        viewModelScope.launch {
            _uiState.update { it.copy(isEventsLoading = true) }
            try {
                val cal = java.util.Calendar.getInstance().apply {
                    clear(); set(year, month0, 1)
                    add(java.util.Calendar.DAY_OF_MONTH, -(get(java.util.Calendar.DAY_OF_WEEK) - 1))
                }
                val from = cal.timeInMillis
                cal.add(java.util.Calendar.DAY_OF_MONTH, 42)
                val events = fetchEventsUseCase(from, cal.timeInMillis)
                // Ignore a stale answer if the user already moved to another month.
                if (year == shownYear && month0 == shownMonth) _uiState.update { it.copy(monthEvents = events, isEventsLoading = false) }
            } catch (e: Exception) {
                Log.e(TAG, "loadMonth failed", e)
                _uiState.update { it.copy(isEventsLoading = false) }
            }
        }
    }

    fun selectEvent(event: ZenithEvent?) {
        _uiState.update { it.copy(selectedEvent = event) }
    }

    fun refreshEvents() {
        loadMonth(shownYear, shownMonth)
        viewModelScope.launch {
            Log.d(TAG, "UI Trigger: refreshEvents() started.")
            _uiState.update { it.copy(isEventsLoading = true) }
            try {
                val now = System.currentTimeMillis()
                val thirtyDaysLater = now + (30L * 24 * 60 * 60 * 1000)
                val events = fetchEventsUseCase(now, thirtyDaysLater)
                Log.d(TAG, "UI Success: refreshEvents() found ${events.size} merged events.")
                _uiState.update { it.copy(events = events, isEventsLoading = false) }
                // Share the next few upcoming events with the home-screen widget (it can't call Google itself).
                runCatching {
                    val app = com.example.FinanceApplication.instance
                    com.example.ui.widget.WidgetEventCache.save(app, events)
                    com.example.ui.widget.MeetingAlarms.scheduleNext(app)
                    com.example.ui.widget.ZenithWidget.refreshAll(app)
                }
            } catch (e: Exception) {
                Log.e(TAG, "UI Error: refreshEvents() failed", e)
                _uiState.update { it.copy(isEventsLoading = false) }
            }
        }
    }
}

data class CalendarUiState(
    val connectedAccounts: List<CalendarAccount> = emptyList(),
    val selectedCalendars: List<ZenithCalendar> = emptyList(),
    val remoteCalendars: List<ZenithCalendar> = emptyList(), // Used during selection screen
    val events: List<ZenithEvent> = emptyList(),
    /** Events for the 6-week grid of the month the calendar screen is showing (Agenda/Day/Month views). */
    val monthEvents: List<ZenithEvent> = emptyList(),
    val selectedEvent: ZenithEvent? = null,
    val isLoading: Boolean = false,
    val isEventsLoading: Boolean = false,
    val error: String? = null
)
