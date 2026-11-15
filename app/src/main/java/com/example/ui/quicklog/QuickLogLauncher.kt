package com.example.ui.quicklog

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.example.data.model.PendingTransaction
import com.example.data.sms.AutoDetectPrefs
import com.example.data.sms.DetectedNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Opens the quick-log card by itself when a bank SMS arrives, so no tap on the notification is needed.
 * Android only lets an app do this when you have allowed it to "Appear on top", and (from Android 15) only
 * while one of its on-top windows is showing. So a 1-pixel, untouchable window is put up for a moment, the
 * card is opened, and the window is taken away again.
 */
object QuickLogLauncher {
    private const val TAG = "QuickLogLauncher"
    private var anchor: View? = null
    private val main = Handler(Looper.getMainLooper())

    fun hasPermission(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isOn(context: Context): Boolean = AutoDetectPrefs.isAutoOpen(context) && hasPermission(context)

    fun intent(context: Context, id: Int): Intent =
        Intent(context, QuickLogActivity::class.java)
            .setData(Uri.parse("zenith://pending/$id/edit"))
            .putExtra(DetectedNotifier.EXTRA_ID, id)
            // No CLEAR_TASK: if the card is already open it gets this as a new intent and decides what to do, keeping what was typed.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Returns true when the card was asked to open. The notification is posted either way, as a fallback. */
    suspend fun tryOpen(context: Context, item: PendingTransaction): Boolean {
        val app = context.applicationContext
        if (!isOn(app)) return false
        if (item.amount <= 0.0 || item.type == "CardPayment") return false   // nothing to choose for these
        // The card is already open on another transaction: do not interrupt it. This one joins its queue.
        if (QuickLogActivity.showing) return false
        // Over the lock screen the card cannot be shown; the notification is there when the phone is unlocked.
        if (app.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return false
        return runCatching {
            withContext(Dispatchers.Main) {
                showAnchor(app)
                delay(300)   // give the system a moment to register the window before asking for the card
                app.startActivity(intent(app, item.id))
                main.postDelayed({ releaseAnchor(app) }, 4_000)
            }
            true
        }.getOrElse { Log.w(TAG, "Could not open the quick-log card: ${it.message}"); releaseAnchor(app); false }
    }

    private fun showAnchor(context: Context) {
        if (anchor != null) return
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            1, 1, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        val view = View(context)
        wm.addView(view, params)
        anchor = view
    }

    /** Called by the card once it is on screen (and by a timer, in case it never appears). */
    fun releaseAnchor(context: Context) {
        val view = anchor ?: return
        anchor = null
        main.post { runCatching { context.applicationContext.getSystemService(WindowManager::class.java)?.removeView(view) } }
    }
}
