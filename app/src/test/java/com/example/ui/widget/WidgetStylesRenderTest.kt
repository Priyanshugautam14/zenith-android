package com.example.ui.widget

import android.graphics.Bitmap
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Draws every styled widget with sample numbers and saves the pictures to build/widget-previews, so the designs can be checked without a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetStylesRenderTest {
    private val sample = WData(
        left = -9918.0, budgetPct = 1.2f, daysLeft = 14, spent = 121115.0, budget = 101197.0,
        slices = listOf(WSlice("Money To Home", 0.33f), WSlice("Savings", 0.223f), WSlice("Traveling Cost", 0.12f), WSlice("Rent", 0.107f), WSlice("Food", 0.084f), WSlice("Other", 0.136f)),
        sipPct = 3.56, sipGain = 1509.0, invValue = 43920.0, today = 293.0, todayCount = 5,
        top = listOf(WSpend("Flight to home diwali", 14411.0), WSpend("Gorai cafe with j", 2592.0)),
        pots = listOf(WGauge("Banaras Trip", 0.9f, "₹2,939 to go")), cards = listOf(WGauge("ICICI ··1009", 1.64f, "₹8,182 · 30 Nov")), pot = 0, card = 0,
        cum = listOf(75345.0, 75805.0, 77988.0, 80488.0, 107865.0, 108148.0, 108738.0, 110107.0, 111408.0, 113338.0, 115213.0, 116660.0, 117579.0, 120800.0, 121115.0),
        daysInMonth = 30, week = listOf("M" to 1301.0, "T" to 1930.0, "W" to 1875.0, "T" to 1447.0, "F" to 919.0, "S" to 3221.0, "S" to 315.0), overDay = "5 Nov",
        alertTime = null, alertTitle = null, alertSub = null, income = 111197.0
    )

    @Test fun everyStyleDrawsSomething() {
        val dir = File("build/widget-previews").apply { mkdirs() }
        val styles = WidgetStyles.all.map { it.first }.filter { it != "classic" }
        (styles.map { it to sample } + listOf("A-alert" to sample.copy(alertTime = "21:00", alertTitle = "Eligo Project", alertSub = "Starts in 12 min")) +
            styles.map { "$it-hidden" to sample.copy(hide = true, pots = listOf(WGauge("Banaras Trip", 0.9f, "10% to go")), cards = listOf(WGauge("ICICI ··1009", 1.64f, "due 30 Nov"))) }).forEach { (name, d) ->
            val bmp = renderWidgetStyle(name.substringBefore("-"), d, 668, 770)
            var painted = 0
            for (x in 0 until bmp.width step 16) for (y in 0 until bmp.height step 16) if (bmp.getPixel(x, y) != 0) painted++
            assertTrue("$name drew nothing", painted > 500)
            FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue(bandsFor("A").sumOf { it.h.toDouble() } in 380.0..386.0)
        WidgetStyles.all.forEach { (id, _) -> bandsFor(id).forEach { b -> assertTrue("$id band width", b.cells.sumOf { it.first.toDouble() } in 333.0..335.0) } }
    }
}
