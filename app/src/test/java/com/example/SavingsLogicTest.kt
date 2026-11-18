package com.example

import com.example.data.*
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsLogicTest {
    private var n = 0
    private fun e(date: String, amount: Double, desc: String, cat: String = "Savings", source: String = "Bank", time: String = "10:00") =
        ExpenseEntry(id = ++n, date = date, month = "", year = 2026, time = time, category = cat, amount = amount, description = desc, source = source, syncId = "e$n")
    private fun goal(name: String, target: Double, date: String = "") = SavingsGoal(name = name, target = target, targetDate = date, syncId = name)

    @Test fun totals_ignore_before_start_and_other_categories() {
        val ex = listOf(
            e("2026-11-01", 1500.0, "Payday auto-save · Goal: Goa trip"), e("2026-11-03", 1000.0, "Goal: Goa trip"),
            e("2026-11-03", 4000.0, "Payday auto-save · Goal: Emergency fund"), e("2026-10-30", 999.0, "Goal: Goa trip"), e("2026-11-04", 300.0, "Food", "Food")
        )
        assertEquals(6500.0, totalSaved(ex), 0.0)
        assertEquals(2500.0, savedForGoal(ex, "Goa trip"), 0.0)
        assertEquals(4000.0, savedForGoal(ex, "Emergency fund"), 0.0)
    }

    @Test fun withdrawals_reduce_the_goal() {
        val ex = listOf(e("2026-11-02", 1000.0, "Goal: Trip"), e("2026-11-03", -200.0, "Withdrawal · Goal: Trip"))
        assertEquals(800.0, savedForGoal(ex, "Trip"), 0.0)
        assertEquals("Withdrawal", kindOf(ex[1]))
    }

    @Test fun spending_on_the_goal_empties_the_pot_but_keeps_progress_and_streak() {
        val ex = listOf(
            e("2026-11-02", 9000.0, "Goal: Goa trip"), e("2026-11-03", -6000.0, spendDescription("Flight tickets, Goal: x", "Goa trip")),
            e("2026-11-04", -500.0, "Withdrawal · Goal: Goa trip")
        )
        assertEquals("Spent · Flight tickets, goal x · Goal: Goa trip", ex[1].description)
        assertEquals(2500.0, savedForGoal(ex, "Goa trip"), 0.0)      // left in the pot
        assertEquals(6000.0, usedForGoal(ex, "Goa trip"), 0.0)
        assertEquals(8500.0, progressForGoal(ex, "Goa trip"), 0.0)   // a plain withdrawal still sets the goal back
        assertEquals(2500.0, totalSaved(ex), 0.0)
        assertEquals(8500.0, savedInMonth(ex, "2026-11"), 0.0)
        assertEquals("Spent on Flight tickets, goal x", kindOf(ex[1]))
        assertEquals("Withdrawal", kindOf(ex[2]))
        assertEquals(1 to true, savingsStreak(ex, "2026-11-05"))
    }

    @Test fun a_guarded_pot_only_pays_for_real_recent_purchases() {
        val g = goal("Trip", 30000.0)
        assertEquals("free", exitFor(g, "2026-11-18", true))
        // before the goal is reached nothing leaves, whatever the lock says
        assertEquals("target", exitFor(g, "2026-11-18", reachedGoal(g, 29999.0)))
        assertEquals("target", exitFor(g.copy(lockUntil = "2027-01-01", lockMode = "goal"), "2026-11-18", false))
        assertEquals(true, reachedGoal(g, 30000.0))
        assertEquals("claim", exitFor(g.copy(coolDown = true), "2026-11-18", true))
        assertEquals("claim", exitFor(g.copy(lockUntil = "2027-01-01", lockMode = "goal"), "2026-11-18", true))
        assertEquals("strict", exitFor(g.copy(lockUntil = "2027-01-01", lockMode = "strict"), "2026-11-18", true))
        assertEquals("choose", exitFor(g.copy(lockUntil = "2027-01-01"), "2026-11-18", true))
        assertEquals("free", exitFor(g.copy(lockUntil = "2026-11-18", lockMode = "strict"), "2026-11-18", true)) // the lock has run out

        val flight = e("2026-11-17", 6000.0, "Indigo", "Travel").copy(syncId = "sms-1")
        val lunch = e("2026-11-16", 300.0, "Lunch", "Food").copy(syncId = "b")
        val ex = listOf(
            flight, lunch, e("2026-11-01", 900.0, "Old cab", "Travel"), e("2026-11-17", 5000.0, "SIP", "Investment"),
            e("2026-11-17", 2000.0, "Goal: Trip"), e("2026-11-17", 800.0, potMark("Hotel", "Trip"), "Travel")
        )
        assertEquals(listOf("sms-1", "b"), claimable(ex, "2026-11-18").map { it.syncId })
        assertEquals(true, isDetected(flight)); assertEquals(false, isDetected(lunch))
        // once claimed, the same purchase cannot be claimed again
        val after = ex + e("2026-11-18", -6000.0, spendDescription("Indigo", "Trip")).copy(syncId = claimId("sms-1"))
        assertEquals(listOf("b"), claimable(after, "2026-11-18").map { it.syncId })
    }

    @Test fun ending_a_lock_early_restarts_the_streak() {
        val ex = listOf(e("2026-11-03", 100.0, "x"), e("2026-11-10", 100.0, "x"), e("2026-11-17", 100.0, "x"))
        assertEquals(3 to true, savingsStreak(ex, "2026-11-18"))
        assertEquals(1 to true, savingsStreak(ex, "2026-11-18", "2026-11-16"))
        assertEquals("2026-11-16", lastBroken(listOf(goal("A", 1.0), goal("B", 1.0).copy(brokenAt = "2026-11-16"))))
    }

    @Test fun week_starts_on_monday_and_streak_counts_weeks() {
        assertEquals("2026-11-02", weekStart("2026-11-05")) // Thursday -> Monday
        assertEquals("2026-11-02", weekStart("2026-11-08")) // Sunday -> Monday before
        val ex = listOf(e("2026-11-01", 100.0, "x"), e("2026-11-03", 100.0, "x"))
        assertEquals(2 to true, savingsStreak(ex, "2026-11-05"))
        assertEquals(0 to false, savingsStreak(emptyList(), "2026-11-05"))
        // current week empty: last week still keeps the streak alive
        assertEquals(1 to false, savingsStreak(listOf(e("2026-11-03", 50.0, "x")), "2026-11-10"))
    }

    @Test fun safe_to_save_subtracts_bills_card_and_buffer() {
        val budgets = listOf(CategoryBudget("Rent", 18000.0, false), CategoryBudget("Wifi", 800.0, false), CategoryBudget("Food", 8000.0, true))
        val low = safeToSave(31200.0, budgets, listOf(e("2026-11-02", 800.0, "w", "Wifi")), 14450.0, 3500.0, "2026-11-05")
        assertEquals(18000.0, low.bills, 0.0); assertEquals(0.0, low.amount, 0.0)
        val ok = safeToSave(60000.0, listOf(CategoryBudget("Rent", 18000.0, false)), emptyList(), 14450.0, 3500.0, "2026-11-05")
        assertEquals(24050.0, ok.amount, 0.0) // 60000 - 18000 - 14450 - 3500, rounded down to 50
    }

    @Test fun goal_pace() {
        val p = goalPace(goal("Goa", 30000.0, "2027-06-30"), 2500.0, "2026-11-05")
        assertEquals(27500.0, p.left, 0.0); assertEquals(8, p.months); assertEquals(3440.0, p.perMonth!!, 0.0)
        assertEquals(null, goalPace(goal("x", 100.0), 0.0, "2026-11-05").perMonth)
    }

    @Test fun split_auto_gives_the_remainder_to_the_first_goal() {
        val r = splitAuto(7201.0, listOf(goal("A", 1.0), goal("B", 1.0), goal("C", 1.0)))
        assertEquals(listOf("A" to 2401.0, "B" to 2400.0, "C" to 2400.0), r)
        assertEquals(listOf("" to 500.0), splitAuto(500.0, emptyList()))
    }

    @Test fun round_ups() {
        assertEquals(3.0, roundUp(347.0, 10), 0.0); assertEquals(0.0, roundUp(350.0, 10), 0.0); assertEquals(8.0, roundUp(562.0, 10), 0.0)
        assertEquals(3.0, roundUp(347.0, 50), 0.0); assertEquals(53.0, roundUp(347.0, 100), 0.0); assertEquals(0.0, roundUp(18000.0, 100), 0.0)
        val ex = listOf(e("2026-11-05", 347.0, "x", "Food", time = "10:00"), e("2026-11-05", 562.0, "x", "Food", time = "12:30"),
            e("2026-11-05", 500.0, "x", "Savings", time = "13:00"), e("2026-11-04", 123.0, "x", "Food", time = "09:00"))
        val r = pendingRoundUps(ex, 10, "2026-11-05 09:00")
        assertEquals(11.0, r.total, 0.0); assertEquals(2, r.items.size)
        assertEquals(0.0, pendingRoundUps(ex, 10, "").total, 0.0)
    }

    @Test fun rules_and_sweep_markers() {
        val rule = SavingsRule("r", "Takeaway", "swiggy, zomato", 50.0, true, "2026-11-05 09:00")
        val prefs = SavingsPrefs(roundOn = true, roundSince = "2026-11-05 09:00", rules = listOf(rule))
        val ex = listOf(e("2026-11-05", 347.0, "Swiggy order", "Food", time = "10:00"), e("2026-11-05", 200.0, "Taxi", "Others", time = "11:00"))
        assertTrue(ruleHit(rule, ex[0])); assertTrue(!ruleHit(rule, ex[1]))
        val p = pendingAll(ex, prefs)
        assertEquals(53.0, p.total, 0.0) // 347 -> +3, 200 -> +0, and one rule hit -> +50
        val after = p.patch(prefs)
        assertEquals("2026-11-05 11:00", after.roundSince); assertEquals("2026-11-05 11:00", after.rules[0].since)
        assertEquals(0.0, pendingAll(ex, after).total, 0.0) // nothing left once swept
    }

    @Test fun leaks_find_overlap_fees_and_respect_dismissed() {
        val ex = listOf(
            e("2026-09-10", 119.0, "Spotify", "Others", "Credit Card"), e("2026-10-10", 119.0, "Spotify", "Others", "Credit Card"), e("2026-11-02", 119.0, "Spotify", "Others", "Credit Card"),
            e("2026-09-12", 189.0, "YouTube Music", "Others", "Credit Card"), e("2026-10-12", 189.0, "YouTube Music", "Others", "Credit Card"), e("2026-11-03", 189.0, "YouTube Music", "Others", "Credit Card"),
            e("2026-10-25", 590.0, "Late fee HDFC", "Others", "Bank")
        )
        val budgets = listOf(CategoryBudget("Food", 8000.0, true))
        val leaks = findLeaks(ex, budgets, "2026-11-05", emptyList())
        val music = leaks.first { it.key == "overlap:music" }
        assertEquals(119.0 * 12, music.yearly, 0.0) // keep the pricier plan, the cheaper one is the leak
        assertTrue(leaks.any { it.key == "fees:2026-11" && it.hi })
        assertTrue(leaks.none { it.key == "overlap:video" }) // YouTube Music is counted once, under music
        assertTrue(findLeaks(ex, budgets, "2026-11-05", listOf("overlap:music")).none { it.key == "overlap:music" })
    }

    @Test fun leaks_ignore_everyday_bank_spending_and_investments() {
        val ex = listOf(
            e("2026-09-05", 40000.0, "money to home", "Others", "Bank"), e("2026-10-05", 40000.0, "money to home", "Others", "Bank"),
            e("2026-09-06", 5000.0, "sip", "Investment", "Credit Card"), e("2026-10-06", 5000.0, "sip", "Investment", "Credit Card"),
            e("2026-09-07", 160.0, "dosa", "Food", "Cash"), e("2026-10-07", 160.0, "dosa", "Food", "Cash")
        )
        assertEquals(emptyList<Leak>(), findLeaks(ex, listOf(CategoryBudget("Food", 8000.0, true)), "2026-11-05", emptyList()))
    }

    @Test fun weekends_ignore_fixed_bills() {
        val budgets = listOf(CategoryBudget("Rent", 18000.0, false), CategoryBudget("Food", 8000.0, true))
        assertEquals(listOf("2026-11-07" to WeekendStatus.NEXT), weekends(emptyList(), budgets, "2026-11-02", "2026-11-05").map { it.sat to it.status })
        val r = weekends(listOf(e("2026-10-10", 300.0, "x", "Food")), budgets, "2026-10-01", "2026-10-20")
        assertEquals(listOf(WeekendStatus.DONE, WeekendStatus.FAILED, WeekendStatus.DONE, WeekendStatus.NEXT), r.map { it.status })
        val rent = weekends(listOf(e("2026-10-10", 18000.0, "rent", "Rent")), budgets, "2026-10-01", "2026-10-13")
        assertEquals(listOf(WeekendStatus.DONE, WeekendStatus.DONE, WeekendStatus.NEXT), rent.map { it.status })
    }

    @Test fun month_helpers() {
        assertEquals("2027-02", addMonths("2026-11", 3)); assertEquals("2028-01", addMonths("2026-11", 14)); assertEquals("2026-10", addMonths("2026-11", -1))
    }

    @Test fun what_if_stats() {
        val ex = listOf(e("2026-10-20", 400.0, "x", "Food"), e("2026-10-30", 200.0, "y", "Food"))
        val s = purchaseStats(ex, "Food", "2026-11-05")
        assertEquals(300.0, s.avg, 0.0); assertEquals(2, s.count)
    }
}
