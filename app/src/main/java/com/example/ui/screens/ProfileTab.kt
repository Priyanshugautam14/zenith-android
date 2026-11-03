package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel

@Composable
fun ProfileTab(
    viewModel: FinanceViewModel
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isGeminiEnabled by viewModel.isGeminiEnabled.collectAsStateWithLifecycle()
    val aiProvider by viewModel.aiProvider.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("chatbot_prefs", android.content.Context.MODE_PRIVATE) }

    // Request higher resolution image from Google
    val highResProfilePicUrl = currentUser?.photoUrl?.toString()?.replace("s96-c", "s500-c")

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // User Section / Sign In Section
            item {
                val user = currentUser
                if (user != null) {
                    Column {
                        CapsLabel("Account")
                        Text("Profile & preferences", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp, color = PolishTextPrimary)
                        Spacer(Modifier.height(14.dp))
                        ZenithGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    modifier = Modifier.size(64.dp),
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = androidx.compose.foundation.BorderStroke(2.dp, Brush.sweepGradient(listOf(MediumPurple, EmeraldGreen, MediumPurple)))
                                ) {
                                    AsyncImage(
                                        model = highResProfilePicUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize().padding(3.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(user.displayName ?: "Zenith User", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                                    Text(user.email ?: "", fontSize = 13.sp, color = PolishTextSecondary, maxLines = 1)
                                    Row(modifier = Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(EmeraldGreen))
                                        Spacer(Modifier.width(6.dp))
                                        CapsLabel("Connected via Google")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Sign In Screen
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(80.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MediumPurple.copy(alpha = 0.14f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(48.dp), tint = MediumPurple)
                            }
                        }
                        
                        Text(
                            text = "Identity Protection",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = PolishTextPrimary
                        )
                        Text(
                            text = "Sign in to securely backup your data and sync across multiple devices.",
                            fontSize = 14.sp,
                            color = PolishTextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Google Sign In Logic
                        val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
                            contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
                        ) { result ->
                            if (result.resultCode == android.app.Activity.RESULT_OK) {
                                val task = com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(result.data)
                                try {
                                    val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
                                    val idToken = account.idToken
                                    if (idToken != null) {
                                        val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
                                        com.example.data.firebase.FirebaseService.auth?.signInWithCredential(credential)
                                    }
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(context, "Sign-in failed", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN)
                                    .requestIdToken(context.getString(context.resources.getIdentifier("default_web_client_id", "string", context.packageName)))
                                    .requestEmail()
                                    .build()
                                val client = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(context, gso)
                                client.signOut().addOnCompleteListener {
                                    launcher.launch(client.signInIntent)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MediumPurple, contentColor = MaterialTheme.colorScheme.onPrimary)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Default.Login, contentDescription = null)
                                Text("Continue with Google", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Cloud Sync Section (Only show if logged in)
            if (currentUser != null) {
                item {
                    SettingsSectionHeader(title = "CLOUD DATABASE", badge = "ENCRYPTED")
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        onClick = {
                            if (!isSyncing && currentUser != null) {
                                viewModel.syncWithFirebase(onSuccess = {}, onError = {})
                            }
                        }
                    ) {
                        Row(modifier = Modifier.padding(20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Surface(modifier = Modifier.size(40.dp), shape = RoundedCornerShape(8.dp), color = MediumPurple.copy(alpha = 0.14f)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.CloudSync, contentDescription = null, tint = MediumPurple, modifier = Modifier.size(20.dp)) }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Firebase Sync", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                                Text(if (isSyncing) "Syncing data…" else "Up to date · tap to sync now", fontSize = 13.sp, color = PolishTextSecondary)
                            }
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MediumPurple)
                            } else {
                                Icon(Icons.Default.CloudDone, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    // ---- Pause cloud sync ----
                    Spacer(modifier = Modifier.height(10.dp))
                    val pausedUntil by viewModel.syncPausedUntil.collectAsStateWithLifecycle()
                    val pending by viewModel.pendingWrites.collectAsStateWithLifecycle()
                    val paused = pausedUntil > System.currentTimeMillis()
                    var askDuration by remember { mutableStateOf(false) }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = if (paused) GoldenOrange.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (paused) GoldenOrange.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(modifier = Modifier.size(40.dp), shape = RoundedCornerShape(8.dp), color = GoldenOrange.copy(alpha = 0.14f)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.PauseCircle, contentDescription = null, tint = GoldenOrange, modifier = Modifier.size(20.dp)) }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Pause cloud sync", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                                val sub = when {
                                    !paused -> "Stops all Firebase traffic. Changes stay saved on this phone."
                                    pausedUntil == Long.MAX_VALUE -> "Paused until you turn it back on" + (if (pending > 0) " · $pending changes waiting" else "")
                                    else -> "Paused until " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(pausedUntil)) + (if (pending > 0) " · $pending waiting" else "")
                                }
                                Text(sub, fontSize = 13.sp, color = PolishTextSecondary)
                            }
                            Switch(
                                checked = paused,
                                onCheckedChange = { on -> if (on) askDuration = true else viewModel.resumeSync() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onTertiary,
                                    checkedTrackColor = GoldenOrange,
                                    uncheckedThumbColor = PolishTextSecondary,
                                    uncheckedTrackColor = PolishBorder.copy(alpha = 0.5f)
                                )
                            )
                        }
                    }
                    if (askDuration) {
                        val now = System.currentTimeMillis()
                        // Firestore's free daily quota resets at midnight US Pacific (~12:30–13:30 IST): offer "until 1 PM".
                        val nextOnePm = java.util.Calendar.getInstance().apply {
                            set(java.util.Calendar.HOUR_OF_DAY, 13); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0)
                            if (timeInMillis <= now) add(java.util.Calendar.DAY_OF_MONTH, 1)
                        }.timeInMillis
                        AlertDialog(
                            onDismissRequest = { askDuration = false },
                            title = { Text("Pause cloud sync for…") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(
                                        "1 hour" to now + 3_600_000L,
                                        "Until 1 PM (" + java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(nextOnePm)) + ")" to nextOnePm,
                                        "Until I turn it back on" to Long.MAX_VALUE
                                    ).forEach { (label, until) ->
                                        TextButton(onClick = { viewModel.pauseSync(until); askDuration = false }, modifier = Modifier.fillMaxWidth()) {
                                            Text(label, modifier = Modifier.fillMaxWidth(), color = PolishTextPrimary)
                                        }
                                    }
                                    Text("Everything you add or edit is kept on this phone and uploaded when sync resumes.", fontSize = 12.sp, color = PolishTextSecondary)
                                }
                            },
                            confirmButton = {},
                            dismissButton = { TextButton(onClick = { askDuration = false }) { Text("Cancel") } }
                        )
                    }
                }
            }

            // Theme preferences
            item {
                SettingsSectionHeader(title = "THEME PREFERENCES")
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf("System", "Light", "Dark").forEachIndexed { index, label ->
                            val isSelected = themeMode == index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                                    .clickable { viewModel.setThemeMode(index, context) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) PolishTextPrimary else PolishTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            item {
                val isAppLockEnabled by viewModel.isAppLockEnabled.collectAsStateWithLifecycle()
                val isBiometricAvailable = remember { com.example.data.BiometricAuthManager.isBiometricAvailable(context) }
                
                LaunchedEffect(Unit) {
                    android.util.Log.d("Zenith_Auth", "ProfileTab: isBiometricAvailable=$isBiometricAvailable")
                }

                SettingsSectionHeader(title = "SECURITY")
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Surface(modifier = Modifier.size(40.dp), shape = RoundedCornerShape(8.dp), color = MediumPurple.copy(alpha = 0.14f)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = MediumPurple, modifier = Modifier.size(20.dp))
                                }
                            }
                            Column {
                                Text("App Lock", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                                Text(
                                    if (isBiometricAvailable) "Secure with Biometrics" else "Biometrics unavailable",
                                    fontSize = 13.sp,
                                    color = PolishTextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = isAppLockEnabled,
                            onCheckedChange = { 
                                if (isBiometricAvailable) {
                                    viewModel.setAppLockEnabled(it, context)
                                } else if (!it) {
                                    viewModel.setAppLockEnabled(false, context)
                                } else {
                                    android.widget.Toast.makeText(context, "Please set up a PIN or Fingerprint on your phone first.", android.widget.Toast.LENGTH_LONG).show()
                                }
                            },
                            enabled = isBiometricAvailable || isAppLockEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MediumPurple,
                                uncheckedThumbColor = PolishTextSecondary,
                                uncheckedTrackColor = PolishBorder.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }


            // AI Configuration
            item {
                SettingsSectionHeader(title = "INTELLIGENCE")
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Surface(modifier = Modifier.size(40.dp), shape = RoundedCornerShape(8.dp), color = EmeraldGreen.copy(alpha = 0.14f)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column {
                                    Text("Zenith AI", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary)
                                    Text(if (aiProvider == 0) "Gemini 1.5 Flash" else "Grok API", fontSize = 13.sp, color = PolishTextSecondary)
                                }
                            }
                            Switch(
                                checked = isGeminiEnabled,
                                onCheckedChange = { 
                                    viewModel.setGeminiEnabled(it)
                                    sharedPrefs.edit().putBoolean("is_gemini_enabled", it).apply()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MediumPurple,
                                    uncheckedThumbColor = PolishTextSecondary,
                                    uncheckedTrackColor = PolishBorder.copy(alpha = 0.5f)
                                )
                            )
                        }

                        if (isGeminiEnabled) {
                            var geminiKey by remember { mutableStateOf(sharedPrefs.getString("user_gemini_api_key", "") ?: "") }
                            var grokKey by remember { mutableStateOf(sharedPrefs.getString("user_grok_api_key", "") ?: "") }

                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = geminiKey,
                                    onValueChange = { 
                                        geminiKey = it
                                        sharedPrefs.edit().putString("user_gemini_api_key", it).apply()
                                    },
                                    label = { Text("Gemini API Key", fontSize = 12.sp) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MediumPurple, unfocusedBorderColor = PolishBorder)
                                )
                                OutlinedTextField(
                                    value = grokKey,
                                    onValueChange = { 
                                        grokKey = it
                                        sharedPrefs.edit().putString("user_grok_api_key", it).apply()
                                    },
                                    label = { Text("Grok API Key (Optional)", fontSize = 12.sp) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MediumPurple, unfocusedBorderColor = PolishBorder)
                                )
                            }
                        }
                    }
                }
            }

            // Footer
            item {
                if (currentUser != null) {
                    OutlinedButton(
                        onClick = { viewModel.signOutAndClearData() },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SoftRed.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRed),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign out", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CapsLabel("Zenith v2.4.0")
                    CapsLabel("Help & support")
                }
            }
        }
    }
}

@Composable
fun SettingsSectionHeader(title: String, badge: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CapsLabel(title)
        if (badge != null) {
            Text(
                text = badge.uppercase(),
                modifier = Modifier
                    .background(EmeraldGreen.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = EmeraldGreen
            )
        }
    }
}
