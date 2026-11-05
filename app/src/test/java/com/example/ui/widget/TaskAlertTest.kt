package com.example.ui.widget

import com.example.data.model.Task
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskAlertTest {
    private val min = 60_000L
    private fun at(day: Int, h: Int, m: Int = 0) =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.NOVEMBER, day, h, m, 0) }.timeInMillis

    private fun task(date: String, time: String = "", status: String = "Pending", priority: Int = 0, title: String = "T", sync: String = "s1") =
        Task(title = title, dueDate = date, dueTime = time, status = status, priority = priority, syncId = sync)

    private fun pick(tasks: List<Task>, now: Long, dismissed: Set<String> = emptySet()) =
        TaskAlert.pick(tasks.mapNotNull { TaskAlert.toWidget(it) }, dismissed, now)

    // A task due at 15:00 on 4 Nov
    private val timed = task("2026-11-04", "15:00")
    private fun toneAt(minsBefore: Long) = pick(listOf(timed), at(4, 15) - minsBefore * min)?.tone

    @Test fun `no due date or already completed is never an alert`() {
        assertNull(TaskAlert.toWidget(task("")))
        assertNull(TaskAlert.toWidget(task("2026-11-04", "15:00", status = "Completed")))
        assertNull(TaskAlert.toWidget(task("not-a-date")))
    }

    @Test fun `timed task is hidden until 30 minutes before`() = assertNull(toneAt(31))

    @Test fun `timed task goes quiet then indigo yellow orange red`() {
        assertEquals(AlertTone.CALM, toneAt(30)); assertEquals(AlertTone.CALM, toneAt(16))
        assertEquals(AlertTone.SOON, toneAt(15)); assertEquals(AlertTone.SOON, toneAt(11))
        assertEquals(AlertTone.YELLOW, toneAt(10)); assertEquals(AlertTone.YELLOW, toneAt(6))
        assertEquals(AlertTone.ORANGE, toneAt(5)); assertEquals(AlertTone.ORANGE, toneAt(4))
        assertEquals(AlertTone.NOW, toneAt(3)); assertEquals(AlertTone.NOW, toneAt(0))
    }

    @Test fun `overdue timed task stays red for an hour then drops to the list`() {
        assertEquals(AlertTone.NOW, toneAt(-59))
        assertNull(toneAt(-60))
    }

    @Test fun `date-only task shows from 8am on its day, orange from 6pm, gone next day`() {
        val d = listOf(task("2026-11-04"))
        assertNull(pick(d, at(4, 7, 59)))
        assertEquals(AlertTone.SOON, pick(d, at(4, 8))?.tone)
        assertEquals(AlertTone.SOON, pick(d, at(4, 17, 59))?.tone)
        assertEquals(AlertTone.ORANGE, pick(d, at(4, 18))?.tone)
        assertNull(pick(d, at(5, 0)))
        assertNull(pick(d, at(3, 12)))
    }

    @Test fun `timed task beats date-only tasks, and the rest are counted`() {
        val tasks = listOf(task("2026-11-04", priority = 2, title = "Big", sync = "a"), timed.copy(syncId = "b", title = "Timed"), task("2026-11-04", title = "Small", sync = "c"))
        val a = pick(tasks, at(4, 14, 40))!!
        assertEquals("Timed", a.task.title)
        assertEquals(2, a.more)
    }

    @Test fun `among date-only tasks the higher priority wins`() {
        val tasks = listOf(task("2026-11-04", priority = 0, title = "Low", sync = "a"), task("2026-11-04", priority = 2, title = "High", sync = "b"))
        assertEquals("High", pick(tasks, at(4, 10))!!.task.title)
    }

    @Test fun `dismissing hides a task until its date or time changes`() {
        val w = TaskAlert.toWidget(timed)!!
        assertNull(pick(listOf(timed), at(4, 14, 50), setOf(w.id)))
        val moved = timed.copy(dueTime = "16:00")
        assertNotNull(pick(listOf(moved), at(4, 15, 50), setOf(w.id)))
    }

    @Test fun `stage times cover every colour change`() {
        val w = TaskAlert.toWidget(timed)!!
        val due = at(4, 15)
        assertEquals(listOf(30L, 15, 10, 5, 3).map { due - it * min } + listOf(due, due + 60 * min), TaskAlert.stageTimes(w))
        val d = TaskAlert.toWidget(task("2026-11-04"))!!
        assertEquals(listOf(at(4, 8), at(4, 18), at(5, 0)), TaskAlert.stageTimes(d))
    }

    @Test fun `project name is part of the title and workspace picks the tab`() {
        val w = TaskAlert.toWidget(Task(title = "Invoice", projectName = "Acme", dueDate = "2026-11-04", workspace = "Office"))!!
        assertEquals("Acme / Invoice", w.title)
        assertEquals(7, w.tab)
        assertTrue(TaskAlert.toWidget(Task(title = "x", dueDate = "2026-11-04", workspace = "Personal"))!!.tab == 9)
    }
}
