package com.example.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MeetingAlertTest {
    private val min = 60_000L
    private val now = 1_700_000_000_000L

    private fun ev(id: String, startInMin: Long, allDay: Boolean = false, declined: Boolean = false, reminder: Int? = null) =
        WidgetEvent(id, "Meeting $id", now + startInMin * min, now + (startInMin + 30) * min, allDay, null, reminder, declined)

    private fun tone(startInMin: Long) = MeetingAlert.pick(listOf(ev("a", startInMin)), emptySet(), now)?.tone

    @Test fun `nothing shows more than 30 minutes out`() = assertNull(tone(31))

    @Test fun `quiet strip from 30 to 15 minutes`() {
        assertEquals(AlertTone.CALM, tone(30)); assertEquals(AlertTone.CALM, tone(16))
    }

    @Test fun `indigo banner from 15 to 10 minutes`() {
        assertEquals(AlertTone.SOON, tone(15)); assertEquals(AlertTone.SOON, tone(11))
    }

    @Test fun `yellow under 10 minutes`() {
        assertEquals(AlertTone.YELLOW, tone(10)); assertEquals(AlertTone.YELLOW, tone(6))
    }

    @Test fun `orange under 5 minutes`() {
        assertEquals(AlertTone.ORANGE, tone(5)); assertEquals(AlertTone.ORANGE, tone(4))
    }

    @Test fun `red under 3 minutes and once started, gone 3 minutes after the start`() {
        assertEquals(AlertTone.NOW, tone(3)); assertEquals(AlertTone.NOW, tone(0)); assertEquals(AlertTone.NOW, tone(-2)); assertNull(tone(-3))
    }

    @Test fun `own reminder moves the banner earlier`() {
        val e = listOf(ev("a", 20, reminder = 25))
        assertEquals(AlertTone.SOON, MeetingAlert.pick(e, emptySet(), now)?.tone)
        assertEquals(AlertTone.CALM, MeetingAlert.pick(listOf(ev("a", 20)), emptySet(), now)?.tone)
    }

    @Test fun `all-day and declined events never alert`() {
        assertNull(MeetingAlert.pick(listOf(ev("a", 10, allDay = true), ev("b", 10, declined = true)), emptySet(), now))
    }

    @Test fun `dismissed meeting is skipped and the next one shows`() {
        val r = MeetingAlert.pick(listOf(ev("a", 10), ev("b", 25)), setOf("a"), now)
        assertEquals("b", r?.event?.id)
    }

    @Test fun `nearest meeting wins and the following one is listed as next`() {
        val r = MeetingAlert.pick(listOf(ev("late", 40), ev("b", 20), ev("a", 10)), emptySet(), now)
        assertEquals("a", r?.event?.id); assertEquals("b", r?.next?.id)
        assertNotNull(r)
    }

    @Test fun `alarm stages are 30, lead, 10, 5, 3, start and 3 after`() {
        val e = ev("a", 60)
        assertEquals(listOf(30L, 45L, 50L, 55L, 57L, 60L, 63L), MeetingAlert.stageTimes(e).map { (it - now) / min })
    }
}
