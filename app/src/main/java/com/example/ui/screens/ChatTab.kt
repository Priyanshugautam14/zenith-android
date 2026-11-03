package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.parseMarkdown
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatTab(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    val messages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isLoading by viewModel.chatLoading.collectAsStateWithLifecycle()
    val isGeminiEnabled by viewModel.isGeminiEnabled.collectAsStateWithLifecycle()
    val activeProvider by viewModel.aiProvider.collectAsStateWithLifecycle()

    // Shared preferences for custom AI API keys
    val sharedPrefs = remember { context.getSharedPreferences("chatbot_prefs", Context.MODE_PRIVATE) }
    var userGeminiApiKey by remember {
        mutableStateOf(sharedPrefs.getString("user_gemini_api_key", "") ?: "")
    }
    var userGrokApiKey by remember {
        mutableStateOf(sharedPrefs.getString("user_grok_api_key", "") ?: "")
    }
    
    val currentApiKey = if (activeProvider == 0) userGeminiApiKey else userGrokApiKey
    val providerName = if (activeProvider == 0) "Gemini" else "Grok"

    var showKeyConfig by remember { mutableStateOf(false) }
    var isKeyVisible by remember { mutableStateOf(false) }

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Auto-scroll to bottom of the chat list on new messages
    LaunchedEffect(messages.size, isLoading) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PolishBg)
    ) {
        if (!isGeminiEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = PolishTextSecondary,
                    modifier = Modifier.size(80.dp)
                )
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    text = "AI is Turned Off",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = PolishTextPrimary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "To chat with your personal finance advisor, please follow these steps:",
                    fontSize = 14.sp,
                    color = PolishTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text("1. Go to the Settings tab (Gear icon)", fontSize = 13.sp, color = PolishTextSecondary)
                    Text("2. Look for 'AI CONFIGURATION'", fontSize = 13.sp, color = PolishTextSecondary)
                    Text("3. Toggle the switch to 'ON'", fontSize = 13.sp, color = PolishTextSecondary)
                    Text("4. Make sure your API key for $providerName is added", fontSize = 13.sp, color = PolishTextSecondary)
                }
            }
        } else {
            // --- AI Config Header Card ---
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showKeyConfig = !showKeyConfig },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "AI Status",
                                tint = MediumPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Finance AI Advisor ($providerName)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PolishTextPrimary
                                )
                                Text(
                                    text = if (currentApiKey.isNotBlank()) "Using your $providerName key" else "Using default key (optional custom key)",
                                    fontSize = 11.sp,
                                    color = PolishTextSecondary
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (messages.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.clearChat() },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Clear Chat",
                                        tint = ErrorRed.copy(alpha = 0.8f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (showKeyConfig) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = "Toggle key config",
                                tint = PolishTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showKeyConfig,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Text(
                                text = "To avoid running out of shared developer quota, or to keep your chats private to your own account, you can paste your personal $providerName API Key below. This key is saved locally in your app's private preferences.",
                                fontSize = 11.sp,
                                color = PolishTextSecondary,
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            if (activeProvider == 0) {
                                OutlinedTextField(
                                    value = userGeminiApiKey,
                                    onValueChange = {
                                        userGeminiApiKey = it.trim()
                                        sharedPrefs.edit().putString("user_gemini_api_key", it.trim()).apply()
                                    },
                                    label = { Text("Your Gemini API Key", fontSize = 12.sp) },
                                    singleLine = true,
                                    visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                            Icon(
                                                imageVector = if (isKeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggle Key Visibility",
                                                tint = PolishTextSecondary
                                            )
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = PolishTextPrimary,
                                        unfocusedTextColor = PolishTextPrimary,
                                        focusedBorderColor = MediumPurple,
                                        unfocusedBorderColor = PolishBorder,
                                        focusedLabelColor = MediumPurple,
                                        unfocusedLabelColor = PolishTextSecondary
                                    ),
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chatbot_gemini_api_key_field")
                                )
                            } else {
                                OutlinedTextField(
                                    value = userGrokApiKey,
                                    onValueChange = {
                                        userGrokApiKey = it.trim()
                                        sharedPrefs.edit().putString("user_grok_api_key", it.trim()).apply()
                                    },
                                    label = { Text("Your Grok API Key", fontSize = 12.sp) },
                                    singleLine = true,
                                    visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                            Icon(
                                                imageVector = if (isKeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggle Key Visibility",
                                                tint = PolishTextSecondary
                                            )
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = PolishTextPrimary,
                                        unfocusedTextColor = PolishTextPrimary,
                                        focusedBorderColor = MediumPurple,
                                        unfocusedBorderColor = PolishBorder,
                                        focusedLabelColor = MediumPurple,
                                        unfocusedLabelColor = PolishTextSecondary
                                    ),
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chatbot_grok_api_key_field")
                                )
                            }

                            if (currentApiKey.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            if (activeProvider == 0) {
                                                userGeminiApiKey = ""
                                                sharedPrefs.edit().remove("user_gemini_api_key").apply()
                                            } else {
                                                userGrokApiKey = ""
                                                sharedPrefs.edit().remove("user_grok_api_key").apply()
                                            }
                                            Toast.makeText(context, "Using default API key", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed)
                                    ) {
                                        Text("Reset to Default Key", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- Chat Messages Area ---
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                if (messages.isEmpty()) {
                    // Empty state illustration/helper
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(LightPurple, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = DeepPurple,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Your Personal Finance Assistant",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = PolishTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Ask me anything about your current expenses, incomes, budgets, investments, or get custom saving advice based on your real-time dashboard data!",
                            fontSize = 12.sp,
                            color = PolishTextSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))

                        // Simple quick suggestion chips
                        Text(
                            text = "Try asking:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MediumPurple
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val suggestions = listOf(
                            "How is my savings balance doing?",
                            "Analyze my recent expenses",
                            "Where can I cut down to save more?"
                        )
                        suggestions.forEach { suggestion ->
                            Card(
                                onClick = {
                                    inputText = suggestion
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder),
                                modifier = Modifier
                                    .padding(vertical = 4.dp)
                                    .fillMaxWidth()
                            ) {
                                Text(
                                    text = suggestion,
                                    fontSize = 11.sp,
                                    color = PolishTextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        items(messages) { message ->
                            val isUser = message.role == "user"
                            if (isUser || message.text.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (!isUser) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(LightPurple, CircleShape)
                                                .align(Alignment.Top),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = "Gemini",
                                                tint = DeepPurple,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }

                                    Card(
                                        shape = RoundedCornerShape(
                                            topStart = 16.dp,
                                            topEnd = 16.dp,
                                            bottomStart = if (isUser) 16.dp else 2.dp,
                                            bottomEnd = if (isUser) 2.dp else 16.dp
                                        ),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isUser) MediumPurple else MaterialTheme.colorScheme.surface
                                        ),
                                        border = if (isUser) null else androidx.compose.foundation.BorderStroke(1.dp, PolishBorder),
                                        modifier = Modifier
                                            .widthIn(max = 280.dp)
                                            .testTag(if (isUser) "user_chat_bubble" else "assistant_chat_bubble")
                                    ) {
                                        Text(
                                            text = if (isUser) AnnotatedString(message.text) else parseMarkdown(message.text),
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            color = if (isUser) AccentWhite else PolishTextPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }

                                    if (isUser) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(MediumPurple.copy(alpha = 0.2f), CircleShape)
                                                .align(Alignment.Top),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = "User",
                                                tint = MediumPurple,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isLoading) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Start,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .background(LightPurple, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Gemini thinking",
                                            tint = DeepPurple,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Card(
                                        shape = RoundedCornerShape(
                                            topStart = 16.dp,
                                            topEnd = 16.dp,
                                            bottomStart = 2.dp,
                                            bottomEnd = 16.dp
                                        ),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder),
                                        modifier = Modifier.widthIn(max = 280.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = MediumPurple
                                            )
                                            Text(
                                                text = "Analyzing your data...",
                                                fontSize = 12.sp,
                                                color = PolishTextSecondary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- Bottom Input Panel ---
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp), // Extra bottom padding for floating nav
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, PolishBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Ask about your finances...", fontSize = 13.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = PolishTextPrimary,
                            unfocusedTextColor = PolishTextPrimary,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            disabledBorderColor = Color.Transparent
                        ),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank() && !isLoading) {
                                    val msg = inputText
                                    inputText = ""
                                    focusManager.clearFocus()
                                    viewModel.sendChatMessage(msg, currentApiKey.ifBlank { null }) { err ->
                                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field")
                    )

                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank() && !isLoading) {
                                val msg = inputText
                                inputText = ""
                                focusManager.clearFocus()
                                viewModel.sendChatMessage(msg, currentApiKey.ifBlank { null }) { err ->
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = inputText.isNotBlank() && !isLoading,
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MediumPurple,
                            disabledContentColor = PolishTextSecondary.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
