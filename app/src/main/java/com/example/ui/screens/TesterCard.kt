package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.FinanceApplication
import com.example.data.TestTools
import com.example.data.sms.AutoDetectPrefs
import com.example.ui.quicklog.QuickLogLauncher
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Test tools (Profile → Test tools). Sends a pretend bank SMS through the real steps, adds marked test entries, and
 * removes everything it made. See [TestTools].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TesterCard(modifier: Modifier = Modifier, initiallyOpen: Boolean = false) {
    val context = LocalContext.current
    val repository = remember { (context.applicationContext as FinanceApplication).repository }
    val scope = rememberCoroutineScope()

    var open by remember { mutableStateOf(initiallyOpen) }
    var kind by remember { mutableStateOf(TestTools.Kind.SPEND) }
    var amount by remember { mutableStateOf("1") }
    var merchant by remember { mutableStateOf("Swiggy") }
    var result by remember { mutableStateOf("") }
    var counts by remember { mutableStateOf(0 to 0) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(open, tick) { if (open) counts = withContext(Dispatchers.IO) { TestTools.counts(repository) } }
    val amt = amount.toDoubleOrNull()?.takeIf { it > 0 }

    fun send(delaySeconds: Int) {
        val a = amt ?: return
        result = if (delaySeconds > 0) "Sending in $delaySeconds seconds. Leave the app or lock the phone now to test that case." else "Sending…"
        TestTools.fire(context, repository, kind, a, merchant, delaySeconds) { result = it; tick++ }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                ZenithCardTitle(Icons.Default.BugReport, "Test tools", "Try the app without paying anyone", tint = GoldenOrange, modifier = Modifier.weight(1f))
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (open) "Close" else "Open", tint = PolishTextSecondary)
            }
            if (open) {
                // ---- what is switched on right now
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    StatusLine("Auto-detect bank SMS", AutoDetectPrefs.isEnabled(context), "on", "off (real messages are ignored; tests still run)")
                    StatusLine("Notifications", TestTools.notificationsAllowed(context), "allowed", "blocked")
                    StatusLine("Open the card by itself", AutoDetectPrefs.isAutoOpen(context), "on", "off")
                    StatusLine("Appear on top permission", QuickLogLauncher.hasPermission(context), "given", "not given")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Pretend bank SMS", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                Text("Goes through the same steps as a real message: reading it, the waiting list, the notification and the card.", fontSize = 12.sp, color = PolishTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TestTools.Kind.values().forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label, fontSize = 12.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amount, onValueChange = { amount = it }, label = { Text("Amount", fontSize = 12.sp) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(0.4f)
                    )
                    OutlinedTextField(
                        value = merchant, onValueChange = { merchant = it }, label = { Text("Paid to / from", fontSize = 12.sp) }, singleLine = true,
                        shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(0.6f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { send(0) }, enabled = amt != null, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Send now", fontSize = 12.sp) }
                    OutlinedButton(onClick = { send(5) }, enabled = amt != null, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 6.dp)) { Text("In 5 s", fontSize = 12.sp) }
                    OutlinedButton(onClick = { send(30) }, enabled = amt != null, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 6.dp)) { Text("In 30 s", fontSize = 12.sp) }
                }
                Text("\"In 30 s\" is the closest to a real payment: leave the app first, so the message arrives while Zenith is in the background.", fontSize = 11.sp, color = PolishTextSecondary)
                if (result.isNotBlank()) Text(result, fontSize = 12.sp, color = PolishTextPrimary, fontWeight = FontWeight.Medium)

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Add a test entry directly", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                Text("Skips the SMS steps and puts an entry of the amount above straight into the ledger, marked [TEST].", fontSize = 12.sp, color = PolishTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { amt?.let { a -> scope.launch { withContext(Dispatchers.IO) { TestTools.addDirect(repository, true, a) }; result = "Test expense added."; tick++ } } },
                        enabled = amt != null, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) { Text("Test expense", fontSize = 12.sp) }
                    OutlinedButton(onClick = { amt?.let { a -> scope.launch { withContext(Dispatchers.IO) { TestTools.addDirect(repository, false, a) }; result = "Test income added."; tick++ } } },
                        enabled = amt != null, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) { Text("Test income", fontSize = 12.sp) }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Clean up", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                Text(
                    "${counts.first} test ${if (counts.first == 1) "entry" else "entries"} in the ledger, ${counts.second} pretend ${if (counts.second == 1) "message" else "messages"} waiting. " +
                        "While they exist, test entries count in your totals and sync to the website like real ones.",
                    fontSize = 12.sp, color = PolishTextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { scope.launch { val n = withContext(Dispatchers.IO) { TestTools.cleanup(context, repository) }; result = "Removed $n test item${if (n == 1) "" else "s"}."; tick++ } },
                        enabled = counts.first + counts.second > 0, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = MaterialTheme.colorScheme.onError)
                    ) { Text("Remove all test data", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { com.example.ui.widget.ZenithWidget.refreshAll(context.applicationContext) } }; Toast.makeText(context, "Widget refreshed", Toast.LENGTH_SHORT).show() } },
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)
                    ) { Text("Refresh widget", fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, ok: Boolean, yes: String, no: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = PolishTextSecondary)
        Text(if (ok) yes else no, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (ok) EmeraldGreen else GoldenOrange)
    }
}
