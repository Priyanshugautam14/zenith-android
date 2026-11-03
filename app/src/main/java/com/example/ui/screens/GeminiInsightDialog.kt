package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.parseMarkdown
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel

@Composable
fun GeminiInsightDialog(
    viewModel: FinanceViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isGeminiEnabled by viewModel.isGeminiEnabled.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGeneratingInsight.collectAsStateWithLifecycle()
    val insightText by viewModel.lastInsight.collectAsStateWithLifecycle()
    val activeProvider by viewModel.aiProvider.collectAsStateWithLifecycle()
    
    val sharedPrefs = remember { context.getSharedPreferences("chatbot_prefs", Context.MODE_PRIVATE) }
    val userGeminiApiKey = remember { sharedPrefs.getString("user_gemini_api_key", "") }
    val userGrokApiKey = remember { sharedPrefs.getString("user_grok_api_key", "") }
    
    val currentApiKey = if (activeProvider == 0) userGeminiApiKey else userGrokApiKey
    val providerName = if (activeProvider == 0) "Gemini" else "Grok"

    LaunchedEffect(Unit) {
        if (isGeminiEnabled && insightText == null) {
            viewModel.fetchDailyInsight(currentApiKey) { err ->
                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.TipsAndUpdates,
                            contentDescription = null,
                            tint = MediumPurple,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "AI Financial Insights",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PolishTextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = PolishTextSecondary)
                    }
                }

                HorizontalDivider(color = PolishBorder, modifier = Modifier.padding(vertical = 12.dp))

                if (!isGeminiEnabled) {
                    GeminiDisabledState(onDismiss, providerName)
                } else if (isGenerating) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = MediumPurple)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("${providerName} is crunching your numbers...", color = PolishTextSecondary, fontSize = 14.sp)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = if (insightText != null) parseMarkdown(insightText!!) else AnnotatedString("No insights generated yet."),
                            color = PolishTextPrimary,
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                        )
                        
                        if (insightText != null) {
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(
                                onClick = {
                                    viewModel.fetchDailyInsight(currentApiKey) { err ->
                                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                                colors = ButtonDefaults.buttonColors(containerColor = MediumPurple.copy(alpha = 0.1f), contentColor = MediumPurple),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Refresh Insight", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GeminiDisabledState(onDismiss: () -> Unit, providerName: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = PolishTextSecondary,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "AI is Turned Off",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = PolishTextPrimary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "To get personalized financial insights, please follow these steps:",
            fontSize = 14.sp,
            color = PolishTextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text("1. Go to the Settings tab (Gear icon)", fontSize = 13.sp, color = PolishTextSecondary)
            Text("2. Look for 'AI CONFIGURATION'", fontSize = 13.sp, color = PolishTextSecondary)
            Text("3. Toggle the switch to 'ON'", fontSize = 13.sp, color = PolishTextSecondary)
            Text("4. Ensure your API key for $providerName is correctly entered", fontSize = 13.sp, color = PolishTextSecondary)
        }
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Got it", color = AccentWhite, fontWeight = FontWeight.Bold)
        }
    }
}
