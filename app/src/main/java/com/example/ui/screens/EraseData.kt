package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel

/**
 * Profile → Erase data. Deliberately slow: each of the two choices starts at "No" and has to be opened and changed
 * to "Yes", then Erase, then one last confirmation that says exactly what will go.
 */
@Composable
fun EraseDataCard(viewModel: FinanceViewModel, modifier: Modifier = Modifier) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val signedIn = currentUser != null
    var cloud by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }

    val outcome = when {
        cloud && phone -> "Everything is deleted from the cloud and from this phone. Nothing can be brought back afterwards."
        cloud -> "Everything in your cloud space is deleted for good, including your connected calendar accounts, and the Zenith website will show no data. " +
            "Your data stays on this phone. Cloud sync is paused so nothing is uploaded again until you turn it back on in Profile."
        phone -> "Everything stored on this phone is deleted." + if (signedIn) " Your cloud data is not touched. Cloud sync is paused so the data does not come straight back; turn sync on in Profile to bring it back." else " You are not signed in, so there is no cloud copy: this cannot be undone."
        else -> "Nothing will be erased while both are set to No."
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose what to erase. Both start at No.", fontSize = 12.5.sp, color = PolishTextSecondary)

            YesNoRow(
                title = "Erase from cloud",
                subtitle = if (signedIn) "Your records in Google's cloud, which the website also uses" else "Sign in first to erase cloud data",
                value = cloud, enabled = signedIn && !busy, onChange = { cloud = it; result = "" }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            YesNoRow(
                title = "Erase from this phone",
                subtitle = "Your records stored on this phone. Theme and lock settings stay.",
                value = phone, enabled = !busy, onChange = { phone = it; result = "" }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(outcome, fontSize = 12.5.sp, lineHeight = 18.sp, color = if (cloud || phone) PolishTextPrimary else PolishTextSecondary)

            Button(
                onClick = { confirm = true },
                enabled = (cloud || phone) && !busy,
                modifier = Modifier.fillMaxWidth().height(42.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ErrorRed, contentColor = MaterialTheme.colorScheme.onError)
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onError)
                else Text("Erase", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            if (busy) Text("Erasing. Keep the app open until this finishes.", fontSize = 12.sp, color = PolishTextSecondary)
            if (result.isNotBlank()) Text(result, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = PolishTextPrimary)
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (cloud && phone) "Erase cloud and phone data?" else if (cloud) "Erase cloud data?" else "Erase this phone's data?") },
            text = { Text(outcome + " This cannot be undone.", fontSize = 14.sp) },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false; busy = true; result = ""
                    viewModel.eraseData(cloud, phone) { message -> busy = false; result = message; cloud = false; phone = false }
                }) { Text("Erase now", color = ErrorRed, fontWeight = FontWeight.SemiBold) }
            }
        )
    }
}

/** A line with a No / Yes drop-down on the right. It always starts at No. */
@Composable
private fun YesNoRow(title: String, subtitle: String, value: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) PolishTextPrimary else PolishTextSecondary)
            Text(subtitle, fontSize = 11.5.sp, lineHeight = 15.sp, color = PolishTextSecondary)
        }
        Spacer(Modifier.width(10.dp))
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled) { open = true }
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (value) "Yes" else "No", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (value) ErrorRed else PolishTextPrimary)
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Change", tint = PolishTextSecondary)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("No") }, onClick = { onChange(false); open = false })
                DropdownMenuItem(text = { Text("Yes", color = ErrorRed) }, onClick = { onChange(true); open = false })
            }
        }
    }
}
