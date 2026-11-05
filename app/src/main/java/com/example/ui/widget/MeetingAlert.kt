package com.example.ui.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.domain.calendar.model.ZenithEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** A calendar event as the widget needs it. The app and the background sync save these; the widget only reads them. */
data class WidgetEvent(
    val id: String,
    val title: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val joinLink: String?,
    val reminderMin: Int?,
    val declined: Boolean,
)

/** How loud the alert is: quiet strip → indigo banner → yellow (<10 min) → orange (<5) → red (<3 min and once started). */
enum class AlertTone { CALM, SOON, YELLOW, ORANGE, NOW }

data class MeetingAlertInfo(val event: WidgetEvent, val tone: AlertTone, val next: WidgetEvent?)

object MeetingAlert {
    /** The alert first shows this long before the start… */
    const val SHOW_BEFORE_MS = 30 * 60_000L
    /** …and stays this long after it. */
    const val SHOW_AFTER_MS = 3 * 60_000L
    private const val YELLOW_MIN = 10
    private const val ORANGE_MIN = 5
    private const val RED_MIN = 3

    /** Minutes before the start at which the quiet strip turns into the full banner (the event's own reminder, default 15). */
    fun leadMin(e: WidgetEvent): Int = (e.reminderMin ?: 15).coerceIn(YELLOW_MIN + 1, 30)

    fun pick(events: List<WidgetEvent>, dismissed: Set<String>, now: Long): MeetingAlertInfo? {
        val live = events.filter { !it.allDay && !it.declined }
        val e = live
            .filter { it.id !in dismissed && it.start - now <= SHOW_BEFORE_MS && now < it.start + SHOW_AFTER_MS }
            .minByOrNull { it.start } ?: return null
        val next = live
            .filter { it.id != e.id && it.start >= e.start && it.end > now && it.start - now < 2 * 3_600_000L }
            .minByOrNull { it.start }
        val mins = (e.start - now) / 60_000.0
        val tone = when {
            mins > leadMin(e) -> AlertTone.CALM
            mins > YELLOW_MIN -> AlertTone.SOON
            mins > ORANGE_MIN -> AlertTone.YELLOW
            mins > RED_MIN -> AlertTone.ORANGE
            else -> AlertTone.NOW
        }
        return MeetingAlertInfo(e, tone, next)
    }

    /** The moments at which this event's alert changes how it looks (or its countdown flips from "until" to "since"). */
    fun stageTimes(e: WidgetEvent): List<Long> = listOf(
        e.start - SHOW_BEFORE_MS, e.start - leadMin(e) * 60_000L, e.start - YELLOW_MIN * 60_000L,
        e.start - ORANGE_MIN * 60_000L, e.start - RED_MIN * 60_000L, e.start, e.start + SHOW_AFTER_MS,
    )
}

/** The widget cannot call Google, so events travel to it through this small SharedPreferences cache. */
object WidgetEventCache {
    private const val PREFS = "widget_cache"
    private const val EVENTS = "events"
    private const val DISMISSED = "dismissed"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, events: List<ZenithEvent>) {
        val now = System.currentTimeMillis()
        val digits = Regex("\\d+")
        val arr = JSONArray()
        val ids = HashSet<String>()
        events.filter { it.endTime > now && it.status != "cancelled" }.sortedBy { it.startTime }.take(12).forEach { e ->
            val id = "${e.id}@${e.startTime}"
            ids.add(id)
            arr.put(
                JSONObject().put("id", id).put("t", e.title).put("s", e.startTime).put("e", e.endTime).put("a", e.isAllDay)
                    .put("j", e.conferenceLink ?: "")
                    .put("r", e.reminders.mapNotNull { digits.find(it)?.value?.toIntOrNull() }.minOrNull() ?: -1)
                    .put("d", e.attendees.any { it.responseStatus == "declined" && it.email.equals(e.accountEmail, ignoreCase = true) })
            )
        }
        val p = prefs(context)
        // Forget dismissals for meetings that are gone.
        val keep = (p.getStringSet(DISMISSED, emptySet()) ?: emptySet()).filter { it in ids }.toSet()
        p.edit().putString(EVENTS, arr.toString()).putStringSet(DISMISSED, keep).apply()
    }

    fun load(context: Context): List<WidgetEvent> = runCatching {
        val arr = JSONArray(prefs(context).getString(EVENTS, "[]"))
        (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            WidgetEvent(
                id = it.optString("id", it.getString("t") + it.getLong("s")),
                title = it.getString("t"), start = it.getLong("s"), end = it.getLong("e"), allDay = it.getBoolean("a"),
                joinLink = it.optString("j", "").ifBlank { null },
                reminderMin = it.optInt("r", -1).takeIf { r -> r >= 0 },
                declined = it.optBoolean("d", false),
            )
        }
    }.getOrDefault(emptyList())

    fun dismissed(context: Context): Set<String> = prefs(context).getStringSet(DISMISSED, emptySet()) ?: emptySet()

    fun dismiss(context: Context, id: String) {
        val p = prefs(context)
        p.edit().putStringSet(DISMISSED, (p.getStringSet(DISMISSED, emptySet()) ?: emptySet()) + id).apply()
    }
}

/**
 * One alarm (meetings and tasks share it), always set for the next moment an alert changes look (strip → banner → yellow → orange → red → gone).
 * Between those moments the countdown ticks by itself. Inexact on purpose: no special permission, and it can
 * land a little late in Doze — the ticking countdown stays right regardless.
 */
object MeetingAlarms {
    private const val REQUEST = 7001

    fun scheduleNext(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, REQUEST, Intent(context, MeetingAlertReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val now = System.currentTimeMillis()
        val at = WidgetEventCache.load(context)
            .filter { !it.allDay && !it.declined }
            .flatMap { MeetingAlert.stageTimes(it) }
            .plus(TaskAlert.stageTimesSaved(context))
            .filter { it > now + 1_000 }
            .minOrNull()
        if (at == null) am.cancel(pi)
        else runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + 1_000, pi) }
    }
}

/** Fires at each stage change: redraw the widget and set the next alarm. */
class MeetingAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ZenithWidget.refreshAll(app)
                MeetingAlarms.scheduleNext(app)
            } finally {
                pending.finish()
            }
        }
    }
}

/** "Dismiss" on the banner: hide this meeting's alert (it comes back for the next meeting). */
class DismissMeetingAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        parameters[EVENT_ID]?.let { WidgetEventCache.dismiss(context, it) }
        ZenithWidget.refreshAll(context)
    }

    companion object {
        val EVENT_ID = ActionParameters.Key<String>("meeting_event_id")
    }
}
