package com.example.ui.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.data.model.Task
import org.json.JSONArray
import java.util.Calendar

/**
 * An open task with a due date, as the widget needs it.
 * [dueMs] is the due moment when [hasTime] is true, otherwise midnight at the start of the due day.
 */
data class WidgetTask(
    val id: String,
    val title: String,
    val dueMs: Long,
    val hasTime: Boolean,
    val priority: Int,
    val tab: Int,   // which Tasks tab holds it (7 Office, 8 Freelance, 9 Personal)
)

data class TaskAlertInfo(val task: WidgetTask, val tone: AlertTone, val more: Int)

/**
 * Task alerts reuse the meeting alert's look and stages.
 *  - Task with a time: appears 30 min before, then indigo → yellow (<10) → orange (<5) → red (<3 min and once due),
 *    and drops back into the normal task list 1 hour after the due time.
 *  - Task with a date only: "Due today" from 08:00 on the due day (orange from 18:00) until the day ends.
 */
object TaskAlert {
    const val SHOW_BEFORE_MS = 30 * 60_000L
    const val SHOW_AFTER_MS = 60 * 60_000L
    private const val MORNING_HOUR = 8
    private const val EVENING_HOUR = 18
    private const val HOUR_MS = 3_600_000L

    private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    private val TIME = Regex("""([01]\d|2[0-3]):[0-5]\d""")

    /** Changes whenever the due date or time changes, so moving a task re-arms a dismissed alert. */
    fun idOf(t: Task) = "${t.syncId}@${t.dueDate} ${t.dueTime}"

    fun toWidget(t: Task): WidgetTask? {
        if (t.status == "Completed" || !DATE.matches(t.dueDate)) return null
        val cal = Calendar.getInstance().apply { isLenient = false; clear() }
        val (y, m, d) = t.dueDate.split("-").map { it.toInt() }
        val hasTime = TIME.matches(t.dueTime)
        return runCatching {
            cal.set(y, m - 1, d, if (hasTime) t.dueTime.substring(0, 2).toInt() else 0, if (hasTime) t.dueTime.substring(3, 5).toInt() else 0, 0)
            val title = if (t.projectName.isNotBlank()) "${t.projectName} / ${t.title}" else t.title
            WidgetTask(idOf(t), title, cal.timeInMillis, hasTime, t.priority, when (t.workspace) { "Office" -> 7; "Personal" -> 9; else -> 8 })
        }.getOrNull()
    }

    private fun morning(w: WidgetTask) = w.dueMs + MORNING_HOUR * HOUR_MS
    private fun evening(w: WidgetTask) = w.dueMs + EVENING_HOUR * HOUR_MS
    private fun dayEnd(w: WidgetTask) = Calendar.getInstance().apply { timeInMillis = w.dueMs; add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis

    private fun active(w: WidgetTask, now: Long) =
        if (w.hasTime) now >= w.dueMs - SHOW_BEFORE_MS && now < w.dueMs + SHOW_AFTER_MS
        else now >= morning(w) && now < dayEnd(w)

    private fun toneOf(w: WidgetTask, now: Long): AlertTone {
        if (!w.hasTime) return if (now >= evening(w)) AlertTone.ORANGE else AlertTone.SOON
        val mins = (w.dueMs - now) / 60_000.0
        return when {
            mins > 15 -> AlertTone.CALM
            mins > 10 -> AlertTone.SOON
            mins > 5 -> AlertTone.YELLOW
            mins > 3 -> AlertTone.ORANGE
            else -> AlertTone.NOW
        }
    }

    /** The most urgent task to show: tasks with a time first (soonest due), then today's date-only tasks by priority. */
    fun pick(tasks: List<WidgetTask>, dismissed: Set<String>, now: Long): TaskAlertInfo? {
        val live = tasks.filter { it.id !in dismissed && active(it, now) }
        val top = live.sortedWith(compareBy<WidgetTask>({ !it.hasTime }, { if (it.hasTime) it.dueMs else 0L }, { -it.priority }, { it.title })).firstOrNull() ?: return null
        return TaskAlertInfo(top, toneOf(top, now), live.size - 1)
    }

    /** The moments at which this task's alert changes look (or its countdown flips from "until" to "overdue"). */
    fun stageTimes(w: WidgetTask): List<Long> =
        if (w.hasTime) listOf(30, 15, 10, 5, 3).map { w.dueMs - it * 60_000L } + listOf(w.dueMs, w.dueMs + SHOW_AFTER_MS)
        else listOf(morning(w), evening(w), dayEnd(w))

    // ---- small SharedPreferences store the widget and the alarm both read ----
    private const val PREFS = "widget_cache"
    private const val DISMISSED = "dismissed_tasks"
    private const val TIMES = "task_times"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dismissed(context: Context): Set<String> = prefs(context).getStringSet(DISMISSED, emptySet()) ?: emptySet()

    fun dismiss(context: Context, id: String) {
        val p = prefs(context)
        p.edit().putStringSet(DISMISSED, (p.getStringSet(DISMISSED, emptySet()) ?: emptySet()) + id).apply()
    }

    /** Called by the widget on every redraw: forget dismissals of tasks that are gone and remember the stage times for the alarm. */
    fun remember(context: Context, tasks: List<WidgetTask>) {
        val p = prefs(context)
        val ids = tasks.map { it.id }.toSet()
        val keep = (p.getStringSet(DISMISSED, emptySet()) ?: emptySet()).filter { it in ids }.toSet()
        val arr = JSONArray()
        tasks.flatMap { stageTimes(it) }.distinct().sorted().forEach { arr.put(it) }
        p.edit().putStringSet(DISMISSED, keep).putString(TIMES, arr.toString()).apply()
    }

    fun stageTimesSaved(context: Context): List<Long> = runCatching {
        val arr = JSONArray(prefs(context).getString(TIMES, "[]"))
        (0 until arr.length()).map { arr.getLong(it) }
    }.getOrDefault(emptyList())
}

/** "Dismiss" on a task alert: hide it until the task's due date or time changes. */
class DismissTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        parameters[TASK_ID]?.let { TaskAlert.dismiss(context, it) }
        ZenithWidget.refreshAll(context)
    }

    companion object {
        val TASK_ID = ActionParameters.Key<String>("task_alert_id")
    }
}
