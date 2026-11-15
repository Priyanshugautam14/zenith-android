package com.example.ui.quicklog

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.example.FinanceApplication
import com.example.data.model.PendingTransaction
import com.example.data.sms.DetectedNotifier
import com.example.data.sms.PendingActions
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The small card that opens when a "transaction detected" notification is tapped (or by itself, with auto-open on).
 * It sits over whatever is on screen (the app itself is not opened) with the category chips and the description box
 * together, the keyboard already up. Typing and pressing Done on the keyboard logs the item; tapping outside closes
 * it without logging.
 *
 * It works through a queue: after one transaction is logged (or marked "Not mine", or skipped) the next one waiting
 * is shown, oldest first, until none are left. A message that arrives while the card is open joins the queue; it
 * never replaces the transaction on screen.
 */
class QuickLogActivity : ComponentActivity() {

    companion object {
        /** True while the card is on screen. Auto-open leaves it alone then: the new message waits in the queue. */
        @Volatile var showing = false
            private set
    }

    private var item by mutableStateOf<PendingTransaction?>(null)
    private var categories by mutableStateOf<List<String>>(emptyList())
    private var done by mutableStateOf(0)        // handled since the card opened
    private var waiting by mutableStateOf(0)     // still in the queue, the one on screen included
    private val skipped = mutableSetOf<Int>()    // "Skip": left for later, not shown again this time
    private var busy = false

    /** Transactions the card can handle. Card bill payments and unreadable messages have nothing to choose, so they stay as notifications. */
    private fun queue(all: List<PendingTransaction>) =
        all.filter { it.amount > 0.0 && it.type != "CardPayment" && it.id !in skipped }.sortedBy { it.receivedAt }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        QuickLogLauncher.releaseAnchor(this)
        val repository = (application as FinanceApplication).repository

        showNext(intent.getIntExtra(DetectedNotifier.EXTRA_ID, -1))
        // Keeps the "2 of 4" count right when another message arrives while the card is open.
        lifecycleScope.launch { repository.pendingDao.observePending().collect { waiting = queue(it).size } }

        val themeMode = getSharedPreferences("app_prefs", Context.MODE_PRIVATE).getInt("theme_mode", 0)
        setContent {
            val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            MyApplicationTheme(darkTheme = dark) {
                item?.let { row ->
                    // A new key per transaction, so the description box and the chosen category start fresh each time.
                    androidx.compose.runtime.key(row.id) {
                        QuickLogCard(
                            item = row,
                            categories = (categories + row.suggestedCategory).distinct(),
                            position = if (done + waiting > 1) "${done + 1} of ${done + waiting}" else null,
                            onClose = { finish() },
                            onLog = { category, description -> resolve(row, log = true, category = category, description = description) },
                            onNotMine = { resolve(row, log = false) },
                            onSkip = if (waiting > 1) ({ skipped += row.id; showNext(-1) }) else null
                        )
                    }
                }
            }
        }
    }

    /** Tapping another transaction's notification while the card is open switches to that one. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        QuickLogLauncher.releaseAnchor(this)
        showNext(intent.getIntExtra(DetectedNotifier.EXTRA_ID, -1))
    }

    override fun onStart() { super.onStart(); showing = true }
    override fun onStop() { showing = false; super.onStop() }

    /** Shows the transaction with [preferId] if it is still waiting, otherwise the oldest one in the queue. Closes when none are left. */
    private fun showNext(preferId: Int) {
        val repository = (application as FinanceApplication).repository
        lifecycleScope.launch {
            val q = withContext(Dispatchers.IO) { queue(repository.pendingDao.observePending().first()) }
            val row = q.firstOrNull { it.id == preferId } ?: q.firstOrNull()
            if (row == null) { finish(); return@launch }
            categories = withContext(Dispatchers.IO) { runCatching { DetectedNotifier.categoriesFor(repository, row) }.getOrDefault(emptyList()) }
            waiting = q.size
            item = row
        }
    }

    private fun resolve(row: PendingTransaction, log: Boolean, category: String? = null, description: String? = null) {
        if (busy) return
        busy = true
        val app = applicationContext
        val repository = (application as FinanceApplication).repository
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (log) PendingActions.confirm(repository, row, category, description) else PendingActions.dismiss(repository, row.id)
                }
                DetectedNotifier.cancel(app, row.id)
                runCatching { com.example.ui.widget.ZenithWidget.refreshAll(app) }
            }
            done++
            busy = false
            showNext(-1)   // on to the next one waiting; closes the card when there is none
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickLogCard(
    item: PendingTransaction,
    categories: List<String>,
    position: String?,        // "2 of 4" when more than one is waiting
    onClose: () -> Unit,
    onLog: (category: String, description: String) -> Unit,
    onNotMine: () -> Unit,
    onSkip: (() -> Unit)?     // leave this one for later and show the next; null when it is the only one
) {
    val isExpense = item.type == "Expense"
    var category by remember { mutableStateOf(item.suggestedCategory) }
    var description by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val tone = if (isExpense) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary

    // The keyboard comes up by itself, so typing can start straight away.
    LaunchedEffect(Unit) { delay(150); runCatching { focus.requestFocus() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
            .navigationBarsPadding()
            .imePadding()
            .padding(12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${PendingActions.amountLabel(item.amount)} ${if (isExpense) "spent" else "received"}",
                        fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = tone
                    )
                    Text(
                        "${item.merchant} · ${item.account}" + (item.accountLast4?.let { " •$it" } ?: ""),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (position != null) Text(position, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(item.date, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { name ->
                    val selected = name.equals(category, ignoreCase = true)
                    Text(
                        name,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { category = name }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = { Text("Description (blank = ${item.merchant})", fontSize = 13.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onLog(category, description) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onNotMine, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Text("Not mine", fontSize = 13.sp)
                }
                Button(
                    onClick = { onLog(category, description) },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = tone)
                ) { Text("Log it", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
            if (onSkip != null) {
                Text(
                    "Skip this one for now",
                    fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(8.dp)).clickable { onSkip() }.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
