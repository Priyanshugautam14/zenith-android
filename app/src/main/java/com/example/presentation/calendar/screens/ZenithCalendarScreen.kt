package com.example.presentation.calendar.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.calendar.model.ZenithCalendar
import com.example.domain.calendar.model.ZenithEvent
import com.example.presentation.calendar.viewmodel.CalendarViewModel
import com.example.ui.theme.Geist
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Zenith calendar (Stitch "appcalender"): month title + view pills, 7-day strip, calendar chips,
// then Agenda / Day / Month. Read-only; events come from the Google calendars selected in Linked Accounts.
// ---------------------------------------------------------------------------------------------

private val Mono = FontFamily.Monospace
private val HOUR_HEIGHT = 56.dp

private fun dayStart(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun addDays(ms: Long, n: Int): Long = Calendar.getInstance().apply { timeInMillis = ms; add(Calendar.DAY_OF_MONTH, n) }.timeInMillis
private fun cal(ms: Long): Calendar = Calendar.getInstance().apply { timeInMillis = ms }
private fun fmt(pattern: String, ms: Long): String = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms))
private fun hhmm(ms: Long) = fmt("HH:mm", ms)

private fun eventsOn(list: List<ZenithEvent>, ds: Long): List<ZenithEvent> {
    val de = addDays(ds, 1)
    return list.filter { it.startTime < de && (it.endTime > ds || it.startTime >= ds) }
        .sortedWith(compareByDescending<ZenithEvent> { it.isAllDay }.thenBy { it.startTime })
}

private fun duration(e: ZenithEvent): String {
    val m = ((e.endTime - e.startTime) / 60_000).toInt()
    return if (m >= 60) (if (m % 60 == 0) "${m / 60}h" else "${m / 60}h ${m % 60}m") else "$m min"
}

private fun dayLabel(ds: Long, today: Long): String = when (ds) {
    today -> "Today"
    addDays(today, 1) -> "Tomorrow"
    addDays(today, -1) -> "Yesterday"
    else -> fmt("EEEE", ds)
}

private fun parseColor(hex: String?, fallback: Color): Color =
    try { if (hex.isNullOrBlank()) fallback else Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { fallback }

private fun calKey(accountEmail: String, calendarId: String) = "$accountEmail|$calendarId"

private fun initials(name: String): String =
    name.split(' ', '@', '.').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }

@Composable
fun ZenithCalendarScreen(viewModel: CalendarViewModel) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val today = remember { dayStart(System.currentTimeMillis()) }

    var view by rememberSaveable { mutableStateOf(0) } // 0 Agenda, 1 Day, 2 Month
    var selected by rememberSaveable { mutableStateOf(today) }
    var drawer by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("") }

    val sel = cal(selected)
    LaunchedEffect(sel.get(Calendar.YEAR), sel.get(Calendar.MONTH)) { viewModel.loadMonth(sel.get(Calendar.YEAR), sel.get(Calendar.MONTH)) }

    val colorByCal = ui.selectedCalendars.associate { calKey(it.accountEmail, it.id) to it.backgroundColor }
    val primary = MaterialTheme.colorScheme.primary
    fun colorOf(e: ZenithEvent): Color = parseColor(colorByCal[calKey(e.accountEmail, e.calendarId)], primary)

    val events = remember(ui.monthEvents, filter) {
        if (filter.isEmpty()) ui.monthEvents else ui.monthEvents.filter { calKey(it.accountEmail, it.calendarId) == filter }
    }

    ui.selectedEvent?.let { EventDetailDialog(it, onDismiss = { viewModel.selectEvent(null) }, onJoinMeeting = { url -> uriHandler.openUri(url) }) }

    Column(Modifier.fillMaxSize()) {
        // ---- sticky header: month title + view pills ----
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val rot by animateFloatAsState(if (drawer) 180f else 0f, label = "chev")
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { drawer = !drawer }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(fmt("MMMM yyyy", selected), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, softWrap = false)
                    Icon(Icons.Default.ExpandMore, contentDescription = "Toggle month picker", Modifier.size(22.dp).rotate(rot), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { viewModel.refreshEvents() }, enabled = !ui.isEventsLoading, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ViewPills(listOf("Agenda", "Day", "Month"), view) { view = it }
            AnimatedVisibility(drawer) {
                MiniMonth(selected, today, events, onPick = { selected = it; drawer = false }, onMonth = { delta ->
                    selected = cal(selected).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, delta) }.timeInMillis
                })
            }
            DayStrip(selected, today, events, ::colorOf, onPick = { selected = it }, onWeek = { selected = addDays(selected, 7 * it) })
        }

        // ---- calendar filter chips ----
        val chips = ui.selectedCalendars
        if (chips.size > 1) {
            LazyRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChipPill("All", null, filter.isEmpty()) { filter = "" } }
                items(chips, key = { calKey(it.accountEmail, it.id) }) { c ->
                    val key = calKey(c.accountEmail, c.id)
                    // Google names the primary calendar after the e-mail address; show just the part before the @.
                    FilterChipPill(c.summary.substringBefore('@'), parseColor(c.backgroundColor, primary), filter == key) { filter = if (filter == key) "" else key }
                }
            }
        }
        if (ui.isEventsLoading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = primary)

        // ---- body ----
        when {
            ui.selectedCalendars.isEmpty() -> EmptyState("No calendars selected.\nGo to 'Linked Accounts' to enable sync.")
            view == 0 -> AgendaView(events, selected, today, ::colorOf, onOpen = { viewModel.selectEvent(it) }, onJoin = { uriHandler.openUri(it) })
            view == 1 -> DayView(events, selected, today, ::colorOf, onOpen = { viewModel.selectEvent(it) })
            else -> MonthView(events, selected, today, ::colorOf, onPick = { selected = it }, onOpen = { viewModel.selectEvent(it) })
        }
    }
}

// ----------------------------------------------------------------------------- header pieces

@Composable
private fun ViewPills(options: List<String>, index: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(3.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == index
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onPick(i) }.padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, dot: Color?, on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) cs.primary else cs.surfaceContainerLow).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dot ?: cs.secondary))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (on) cs.onPrimary else cs.onSurfaceVariant, maxLines = 1, softWrap = false)
    }
}

/** The 7 days of the selected week. Tap to select, swipe sideways to change week. */
@Composable
private fun DayStrip(selected: Long, today: Long, events: List<ZenithEvent>, colorOf: (ZenithEvent) -> Color, onPick: (Long) -> Unit, onWeek: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val weekStart = addDays(selected, -(cal(selected).get(Calendar.DAY_OF_WEEK) - 1))
    var drag by remember { mutableStateOf(0f) }
    Row(
        Modifier.fillMaxWidth().pointerInput(selected) {
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = { if (drag < -80f) onWeek(1) else if (drag > 80f) onWeek(-1) },
                onHorizontalDrag = { _, dx -> drag += dx }
            )
        },
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (i in 0..6) {
            val d = addDays(weekStart, i)
            val on = d == selected
            val first = eventsOn(events, d).firstOrNull()
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) cs.primary else Color.Transparent).clickable { onPick(d) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(fmt("EEE", d).uppercase(), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp,
                    color = if (on) cs.onPrimary.copy(alpha = 0.8f) else cs.onSurfaceVariant)
                Text(fmt("d", d), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (on) cs.onPrimary else if (d == today) cs.primary else cs.onBackground, modifier = Modifier.padding(top = 2.dp))
                Box(Modifier.padding(top = 4.dp).size(5.dp).clip(CircleShape).background(if (first != null) (if (on) cs.onPrimary else colorOf(first)) else Color.Transparent))
            }
        }
    }
}

@Composable
private fun MiniMonth(selected: Long, today: Long, events: List<ZenithEvent>, onPick: (Long) -> Unit, onMonth: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val first = cal(selected).apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
    val start = addDays(first, -(cal(first).get(Calendar.DAY_OF_WEEK) - 1))
    val month = cal(first).get(Calendar.MONTH)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cs.surface).padding(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonth(-1) }, Modifier.size(32.dp)) { Icon(Icons.Default.ChevronLeft, "Previous month", Modifier.size(20.dp)) }
            Text(fmt("MMMM yyyy", first), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cs.onSurfaceVariant)
            IconButton(onClick = { onMonth(1) }, Modifier.size(32.dp)) { Icon(Icons.Default.ChevronRight, "Next month", Modifier.size(20.dp)) }
        }
        Row(Modifier.fillMaxWidth()) { "SMTWTFS".forEach { Text(it.toString(), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = cs.onSurfaceVariant) } }
        for (w in 0..5) {
            val ws = addDays(start, w * 7)
            if (w == 5 && cal(ws).get(Calendar.MONTH) != month) break
            Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                for (i in 0..6) {
                    val d = addDays(ws, i)
                    val on = d == selected
                    Box(Modifier.weight(1f).height(34.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(if (on) cs.primary else Color.Transparent).clickable { onPick(d) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                fmt("d", d), fontSize = 13.sp, fontWeight = if (on || d == today) FontWeight.Bold else FontWeight.Normal,
                                color = when { on -> cs.onPrimary; cal(d).get(Calendar.MONTH) != month -> cs.onSurfaceVariant.copy(alpha = 0.4f); d == today -> cs.primary; else -> cs.onBackground }
                            )
                        }
                        if (!on && eventsOn(events, d).isNotEmpty()) Box(Modifier.align(Alignment.BottomCenter).size(4.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.6f)))
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------- agenda

@Composable
private fun AgendaView(
    events: List<ZenithEvent>, selected: Long, today: Long, colorOf: (ZenithEvent) -> Color,
    onOpen: (ZenithEvent) -> Unit, onJoin: (String) -> Unit
) {
    // Selected day first (even when empty), then every later day in the loaded range that has events.
    val later = remember(events, selected) {
        (1..41).map { addDays(selected, it) }.map { it to eventsOn(events, it) }.filter { it.second.isNotEmpty() }
    }
    val selEvents = remember(events, selected) { eventsOn(events, selected) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(dayLabel(selected, today), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text(fmt("EEEE, MMM d", selected), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        if (selEvents.isEmpty()) item { QuietCard("Nothing scheduled") }
        items(selEvents, key = { "s_" + it.id + it.startTime }) { e -> DetailedEventRow(e, colorOf(e), onOpen, onJoin) }
        later.forEach { (d, list) ->
            item(key = "h_$d") {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${dayLabel(d, today)} • ${fmt("EEE, MMM d", d)}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                    Text("${list.size} event${if (list.size == 1) "" else "s"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(list, key = { "e_" + d + it.id + it.startTime }) { e -> CompactEventCard(e, colorOf(e), onOpen) }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

/** Big card used for the selected day: time rail on the left, calendar label, title, description, guests and Join Meet. */
@Composable
private fun DetailedEventRow(e: ZenithEvent, color: Color, onOpen: (ZenithEvent) -> Unit, onJoin: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(if (e.isAllDay) "All day" else hhmm(e.startTime), Modifier.width(52.dp).padding(top = 4.dp), textAlign = TextAlign.End, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = Mono, color = cs.primary)
        Card(
            Modifier.weight(1f).clickable { onOpen(e) }, shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surface), border = BorderStroke(1.dp, cs.surfaceVariant.copy(alpha = 0.6f))
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                        Text(e.accountEmail.substringBefore('@'), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(if (e.isAllDay) "All day" else "${hhmm(e.startTime)} – ${hhmm(e.endTime)}", fontSize = 11.sp, fontFamily = Mono, color = cs.onSurfaceVariant)
                }
                Column {
                    Text(e.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = cs.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = e.description?.replace(Regex("<[^>]*>"), " ")?.trim().takeUnless { it.isNullOrBlank() } ?: e.location
                    if (!sub.isNullOrBlank()) Text(sub, fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                if (e.attendees.isNotEmpty() || e.conferenceLink != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp), verticalAlignment = Alignment.CenterVertically) {
                            e.attendees.take(2).forEachIndexed { i, a ->
                                Box(Modifier.size(28.dp).clip(CircleShape).background(listOf(cs.primary, cs.secondary, cs.tertiary)[i % 3].copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                                    Text(initials(a.displayName ?: a.email), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = cs.surface)
                                }
                            }
                            if (e.attendees.size > 2) Box(Modifier.size(28.dp).clip(CircleShape).background(cs.surfaceContainerLow), contentAlignment = Alignment.Center) {
                                Text("+${e.attendees.size - 2}", fontSize = 10.sp, fontFamily = Mono, color = cs.onSurfaceVariant)
                            }
                        }
                        e.conferenceLink?.let { link ->
                            Row(
                                Modifier.clip(RoundedCornerShape(12.dp)).background(cs.primary).clickable { onJoin(link) }.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Videocam, null, Modifier.size(16.dp), tint = cs.onPrimary)
                                Text("Join Meet", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cs.onPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Compact card for later days: start time • duration, title, optional location. */
@Composable
private fun CompactEventCard(e: ZenithEvent, color: Color, onOpen: (ZenithEvent) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth().clickable { onOpen(e) }, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface), border = BorderStroke(1.dp, cs.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.width(3.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (e.isAllDay) "All day" else hhmm(e.startTime), fontSize = 11.sp, fontFamily = Mono, fontWeight = FontWeight.Medium, color = cs.primary)
                    if (!e.isAllDay) Text("• ${duration(e)}", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
                Text(e.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = cs.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                if (!e.location.isNullOrBlank()) Text(e.location, fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (e.conferenceLink != null) Icon(Icons.Default.Videocam, "Video meeting", Modifier.size(18.dp), tint = cs.primary)
        }
    }
}

// ----------------------------------------------------------------------------- day

private class Placed(val e: ZenithEvent, val s: Long, val t: Long, var col: Int = 0, var cols: Int = 1)

private fun pack(events: List<ZenithEvent>, ds: Long): List<Placed> {
    val de = addDays(ds, 1)
    val items = events.filter { !it.isAllDay }
        .map { Placed(it, maxOf(it.startTime, ds), minOf(maxOf(it.endTime, it.startTime + 20 * 60_000), de)) }
        .sortedWith(compareBy<Placed> { it.s }.thenByDescending { it.t })
    var cluster = mutableListOf<Placed>(); var ends = mutableListOf<Long>(); var maxEnd = 0L
    fun close() { cluster.forEach { it.cols = ends.size }; cluster = mutableListOf(); ends = mutableListOf(); maxEnd = 0L }
    for (it in items) {
        if (cluster.isNotEmpty() && it.s >= maxEnd) close()
        var c = ends.indexOfFirst { t -> t <= it.s }
        if (c < 0) { c = ends.size; ends.add(it.t) } else ends[c] = it.t
        it.col = c; cluster.add(it); maxEnd = maxOf(maxEnd, it.t)
    }
    close()
    return items
}

@Composable
private fun DayView(events: List<ZenithEvent>, selected: Long, today: Long, colorOf: (ZenithEvent) -> Color, onOpen: (ZenithEvent) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dayEvents = remember(events, selected) { eventsOn(events, selected) }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(selected) {
        val hour = if (selected == today) (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) - 2).coerceAtLeast(0) else 7
        scroll.scrollTo(with(density) { (HOUR_HEIGHT * hour).roundToPx() })
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp)) {
        val allDay = dayEvents.filter { it.isAllDay }
        if (allDay.isNotEmpty()) {
            Column(Modifier.padding(start = 48.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                allDay.forEach { e ->
                    Text(e.title, Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(colorOf(e)).clickable { onOpen(e) }.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = com.example.ui.theme.onFill(colorOf(e)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(HOUR_HEIGHT * 24)) {
            val gutter = 48.dp
            val laneWidth = maxWidth - gutter
            for (h in 0..23) {
                Row(Modifier.offset(y = HOUR_HEIGHT * h).fillMaxWidth().height(HOUR_HEIGHT)) {
                    Text(if (h == 0) "" else "%02d:00".format(h), Modifier.width(gutter).offset(y = (-7).dp), fontSize = 10.sp, fontFamily = Mono, color = cs.onSurfaceVariant)
                    Box(Modifier.weight(1f).height(1.dp).background(cs.surfaceVariant.copy(alpha = 0.6f)))
                }
            }
            pack(dayEvents, selected).forEach { p ->
                val topDp = HOUR_HEIGHT * ((p.s - selected) / 3_600_000f)
                val heightDp = (HOUR_HEIGHT * ((p.t - p.s) / 3_600_000f)).coerceAtLeast(24.dp)
                val w = laneWidth / p.cols
                val color = colorOf(p.e)
                Column(
                    Modifier.offset(x = gutter + w * p.col, y = topDp).width(w - 3.dp).height(heightDp)
                        .clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.22f)).clickable { onOpen(p.e) }
                ) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.width(3.dp).fillMaxHeight().background(color))
                        Column(Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                            Text(p.e.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cs.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (heightDp > 40.dp) Text("${hhmm(p.e.startTime)} – ${hhmm(p.e.endTime)}", fontSize = 10.sp, fontFamily = Mono, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            if (selected == today) {
                val now = Calendar.getInstance()
                val y = HOUR_HEIGHT * (now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60f)
                Box(Modifier.offset(x = gutter, y = y).width(laneWidth).height(2.dp).background(cs.error))
            }
        }
        if (dayEvents.isEmpty()) QuietCard("Nothing scheduled")
        Spacer(Modifier.height(72.dp))
    }
}

// ----------------------------------------------------------------------------- month

@Composable
private fun MonthView(
    events: List<ZenithEvent>, selected: Long, today: Long, colorOf: (ZenithEvent) -> Color,
    onPick: (Long) -> Unit, onOpen: (ZenithEvent) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val first = cal(selected).apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
    val start = addDays(first, -(cal(first).get(Calendar.DAY_OF_WEEK) - 1))
    val month = cal(first).get(Calendar.MONTH)
    val weeks = if (cal(addDays(start, 35)).get(Calendar.MONTH) == month) 6 else 5
    val selEvents = remember(events, selected) { eventsOn(events, selected) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth()) { listOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = cs.onSurfaceVariant)
            } }
        }
        items(weeks) { w ->
            val ws = addDays(start, w * 7)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0..6) {
                    val d = addDays(ws, i)
                    val on = d == selected
                    val list = eventsOn(events, d)
                    Column(
                        Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (on) cs.primary.copy(alpha = 0.14f) else cs.surfaceContainerLow)
                            .clickable { onPick(d) }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(if (d == today) cs.primary else Color.Transparent), contentAlignment = Alignment.Center) {
                            Text(
                                fmt("d", d), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = when { d == today -> cs.onPrimary; cal(d).get(Calendar.MONTH) != month -> cs.onSurfaceVariant.copy(alpha = 0.4f); else -> cs.onBackground }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            list.take(3).forEach { Box(Modifier.size(6.dp).clip(CircleShape).background(colorOf(it))) }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${dayLabel(selected, today)} • ${fmt("EEE, MMM d", selected)}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = cs.onBackground)
                Text("${selEvents.size} event${if (selEvents.size == 1) "" else "s"}", fontSize = 11.sp, color = cs.onSurfaceVariant)
            }
        }
        if (selEvents.isEmpty()) item { QuietCard("Nothing scheduled") }
        items(selEvents, key = { "m_" + it.id + it.startTime }) { e -> CompactEventCard(e, colorOf(e), onOpen) }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

// ----------------------------------------------------------------------------- shared

@Composable
private fun QuietCard(text: String) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(20.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Default.EventBusy, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
