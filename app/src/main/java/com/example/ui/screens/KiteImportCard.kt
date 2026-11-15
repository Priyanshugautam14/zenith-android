package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.FinanceApplication
import com.example.data.invest.KiteImport
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Profile → Import, export & scan: pick Zerodha tradebook files, check the summary, then import them into Investments. */
@Composable
fun KiteImportCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { (context.applicationContext as FinanceApplication).investRepository }
    var parsed by remember { mutableStateOf<KiteImport.Parsed?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    KiteImport.parse(uris.map { u -> context.contentResolver.openInputStream(u)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "" })
                }
            }
            parsed = r.getOrNull()?.takeIf { it.trades > 0 }
            message = r.exceptionOrNull()?.message ?: if (parsed == null) "No trades were found in the selected files." else ""
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ZenithCardTitle(Icons.Default.TrendingUp, "Import investments from Zerodha", "Tradebook files from Console → Reports → Tradebook", tint = EmeraldGreen)
            Text(
                "Every purchase and sale in the files is added to Investments with its date, units and price. You can pick several files at once, " +
                    "and a trade that is already there is never added twice. No expense or income entries are created.",
                fontSize = 12.sp, lineHeight = 17.sp, color = PolishTextSecondary
            )
            OutlinedButton(onClick = { picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(8.dp)) {
                Text(if (parsed == null) "Choose tradebook files" else "Choose different files", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            parsed?.let { p ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("${p.trades} trades in ${p.groups.size} ${if (p.groups.size == 1) "holding" else "holdings"}, ${p.from} to ${p.to}" + if (p.skipped > 0) " · ${p.skipped} unreadable rows left out" else "",
                    fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                p.groups.forEach { g ->
                    Column {
                        Text(g.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = PolishTextPrimary, maxLines = 1)
                        Text("${g.buys} bought, ${g.sells} sold · ${String.format(Locale.US, "%.3f", g.units)} units left", fontSize = 11.5.sp, color = PolishTextSecondary)
                    }
                }
                Button(
                    onClick = {
                        busy = true; message = ""
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { KiteImport.import(repo, p) } }
                            busy = false
                            message = r.fold(
                                { x -> "Added ${x.tradesAdded} trades" + (if (x.holdingsAdded > 0) " and ${x.holdingsAdded} new ${if (x.holdingsAdded == 1) "holding" else "holdings"}" else "") +
                                    (if (x.tradesAlreadyThere > 0) ". ${x.tradesAlreadyThere} were already there and were left alone" else "") + "." +
                                    (if (x.noLivePrice.isNotEmpty()) " No live price was found for: ${x.noLivePrice.joinToString()}. They are valued at what you paid until you set their price." else "") },
                                { e -> "Import failed: ${e.message}" }
                            )
                            if (r.isSuccess) parsed = null
                        }
                    },
                    enabled = !busy, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSecondary)
                    else Text("Import ${p.trades} trades", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (message.isNotBlank()) Text(message, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, color = PolishTextPrimary)
        }
    }
}
