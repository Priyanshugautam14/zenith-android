package com.example.data.sms

import android.content.Context
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** The on/off switch for bank-SMS auto-detect. Off by default. */
object AutoDetectPrefs {
    private const val FILE = "app_prefs"
    private const val KEY = "sms_autodetect_enabled"
    private const val KEY_AUTO_OPEN = "sms_autodetect_auto_open"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
    }

    /** "Open the card by itself": when a bank SMS arrives the quick-log card appears without a tap. Off until switched on in settings. */
    fun isAutoOpen(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_OPEN, false)

    fun setAutoOpen(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_OPEN, enabled).apply()
    }
}

/**
 * Privacy gate: only messages from HDFC / ICICI sender IDs are ever looked at. Everything else
 * (personal texts, other apps' OTPs, messages from ordinary phone numbers) is dropped before parsing or storing.
 * Sender IDs look like "AD-HDFCBK-S" or "VM-ICICIT"; a plain phone number never matches, which also
 * blocks phishing texts sent from ordinary numbers.
 */
object BankSenders {
    private val pattern = Regex("""^(?:[A-Z]{2}-)?[A-Z0-9]*(?:HDFC|ICICI)[A-Z0-9]*(?:-[A-Z])?$""", RegexOption.IGNORE_CASE)

    fun matches(sender: String?): Boolean = sender != null && pattern.matches(sender.trim())
}

internal object SmsKeys {
    /** A bank reference is exact. Without one, the message itself (sender + time + text) identifies it. */
    fun dedupeKey(sender: String, body: String, timestamp: Long, bank: String?, reference: String?): String =
        if (!reference.isNullOrBlank()) "ref:${bank ?: sender}:$reference"
        else "msg:" + sha256("$sender|$timestamp|$body").take(32)

    fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun istTime(timestamp: Long): String {
        val f = SimpleDateFormat("HH:mm", Locale.US)
        f.timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        return f.format(java.util.Date(timestamp))
    }
}
