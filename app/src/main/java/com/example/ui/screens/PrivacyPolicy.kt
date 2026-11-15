package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PolishTextPrimary
import com.example.ui.theme.PolishTextSecondary

/**
 * The privacy policy shown in Profile → Privacy policy.
 *
 * Every statement here describes what the code does today. When a feature that touches personal data is added
 * or changed (a new permission, a new outside service, a new thing saved to the cloud), update the matching
 * section and the date below in the same change.
 */
private const val PRIVACY_UPDATED = "15 November 2026"

private val PRIVACY_SECTIONS: List<Pair<String, List<String>>> = listOf(
    "In short" to listOf(
        "Zenith is a personal finance and calendar app. It keeps your data on your phone and, if you sign in, in your own private space in Google's cloud so the phone app and the Zenith website stay in step.",
        "There are no ads, no analytics or usage tracking, and no crash-reporting service. Your data is not sold or shared with advertisers."
    ),
    "What Zenith stores" to listOf(
        "Money records you create or confirm: expenses, income, credit card bill payments, your cards (name, last four digits, limit, statement and due days), categories and budgets, savings goals and savings settings.",
        "Your Google account name, email address and profile photo, when you sign in.",
        "Calendar details: the Google accounts you connect for calendar (email, name, photo) and which calendars you chose to show.",
        "Preferences kept only on this phone: theme, app lock on or off, and the bank SMS settings."
    ),
    "Where it is kept" to listOf(
        "On your phone, in the app's private storage, which other apps cannot read.",
        "In Google Firebase (Cloud Firestore), under your own account, once you sign in with Google. This is what lets the Zenith website show the same data. Without signing in, nothing is sent to the cloud.",
        "When you delete an entry it disappears from the app and the website, but a copy marked as deleted stays in your cloud space so that your other devices learn about the deletion. It is not shown anywhere and is only readable through your account.",
        "Data from features that have since been removed from the app (for example tasks) is no longer read or shown, but may still exist in your cloud space."
    ),
    "Bank SMS" to listOf(
        "This is off until you switch on \"Auto-detect bank SMS\". Zenith then receives incoming SMS but only looks at messages whose sender ID belongs to HDFC Bank or ICICI Bank. Every other message, including personal texts and one-time passwords from other senders, is dropped without being read or stored.",
        "Zenith never asks for permission to read your existing SMS inbox. It only sees a bank message at the moment it arrives.",
        "A matching message is read on the phone itself to find the amount, the merchant and the date. The full text of the message is kept only when the app could not read it confidently, so you can check it by hand.",
        "Detected transactions wait on your phone for your confirmation. They are not sent to the cloud. Only what you confirm becomes an expense or income entry."
    ),
    "Google Calendar" to listOf(
        "If you connect a Google account for calendar, Zenith asks Google for access to that account's calendar. The app only reads your list of calendars and your events to show them; it does not create, change or delete events.",
        "Events are fetched from Google directly to your phone. Upcoming events are kept on the phone so the home-screen widget and meeting alerts work. The events themselves are not copied into your Zenith cloud space.",
        "You can disconnect a calendar account at any time in the Calendar section."
    ),
    "Receipts and screenshots" to listOf(
        "When you scan a receipt or share a screenshot with Zenith, the text in the picture is read on your phone using Google's on-device text recognition. The picture is not uploaded by Zenith."
    ),
    "Permissions the app uses" to listOf(
        "Internet: to sign in, sync with your cloud space and fetch your calendar.",
        "Receive SMS: only for bank SMS detection, as described above.",
        "Notifications: to tell you about a detected transaction and upcoming meetings.",
        "Appear on top: optional. Only used to open the quick-log card by itself when a spend is detected, and only if you switch that on.",
        "Fingerprint or device lock: only if you turn on app lock. Your fingerprint stays with the phone's own security system; Zenith only learns whether the check passed."
    ),
    "Other companies involved" to listOf(
        "Google, for sign-in, cloud storage and sync (Firebase), Google Calendar, and on-device text recognition. Google handles that data under its own privacy policy.",
        "No other company receives your data from Zenith."
    ),
    "Your choices" to listOf(
        "Use the app without signing in: your data then stays on the phone only.",
        "Pause cloud sync at any time in Profile. Changes stay on the phone until you resume.",
        "Switch bank SMS detection off at any time, or remove the SMS permission in your phone's settings.",
        "Export your transactions as a CSV file in Profile → Import, export & scan.",
        "Sign out: this removes Zenith's data from this phone. What is in your cloud space stays there for when you sign in again.",
        "Erase your data from the cloud, from this phone, or both, in Profile → Erase data.",
        "Uninstalling the app removes everything stored on the phone."
    ),
    "Deleting your cloud data" to listOf(
        "Profile → Erase data deletes everything in your cloud space for good, including the deleted markers described above, data left by removed features, and your connected calendar accounts. You can erase the cloud, this phone, or both.",
        "After erasing only the cloud, your data stays on the phone and cloud sync is paused, so nothing is uploaded again unless you turn sync back on."
    ),
    "Changes to this policy" to listOf(
        "When the app starts handling personal data in a new way, this page is updated and the date at the top changes."
    )
)

/** The whole policy as one compact card. */
@Composable
fun PrivacyPolicyCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Last updated $PRIVACY_UPDATED", fontSize = 11.5.sp, color = PolishTextSecondary)
            PRIVACY_SECTIONS.forEachIndexed { i, (title, paragraphs) ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                    paragraphs.forEach { Text(it, fontSize = 12.5.sp, lineHeight = 18.sp, color = PolishTextSecondary) }
                }
            }
        }
    }
}
