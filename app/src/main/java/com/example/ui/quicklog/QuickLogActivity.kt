package com.example.ui.quicklog

import android.content.Context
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The small card that opens when a "transaction detected" notification is tapped. It sits over whatever is on
 * screen (the app itself is not opened) with the category chips and the description box together, the keyboard
 * already up. Typing and pressing Done on the keyboard logs the item; tapping outside closes it without logging.
 */
class QuickLogActivity : ComponentActivity() {

    private var item by mutableStateOf<PendingTransaction?>(null)
    private var categories by mutableStateOf<List<String>>(emptyList())
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        QuickLogLauncher.releaseAnchor(this)
        val id = intent.getIntExtra(DetectedNotifier.EXTRA_ID, -1)
        val repository = (application as FinanceApplication).repository

        lifecycleScope.launch {
            val row = withContext(Dispatchers.IO) { repository.pendingDao.getById(id) }
            if (row == null || row.status != PendingTransaction.STATUS_PENDING) { finish(); return@launch }
            categories = withContext(Dispatchers.IO) { runCatching { DetectedNotifier.categoriesFor(repository, row) }.getOrDefault(emptyList()) }
            item = row
        }

        val themeMode = getSharedPreferences("app_prefs", Context.MODE_PRIVATE).getInt("theme_mode", 0)
        setContent {
            val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            MyApplicationTheme(darkTheme = dark) {
                item?.let { row ->
                    QuickLogCard(
                        item = row,
                        categories = (categories + row.suggestedCategory).distinct(),
                        onClose = { finish() },
                        onLog = { category, description -> resolve(row, log = true, category = category, description = description) },
                        onNotMine = { resolve(row, log = false) }
                    )
                }
            }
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
            finish()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickLogCard(
    item: PendingTransaction,
    categories: List<String>,
    onClose: () -> Unit,
    onLog: (category: String, description: String) -> Unit,
    onNotMine: () -> Unit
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
                Text(item.date, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        }
    }
}
