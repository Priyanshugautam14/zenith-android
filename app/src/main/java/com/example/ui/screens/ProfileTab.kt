package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel

/**
 * Profile is also where every setting lives. The first screen is a short list: account, sync, appearance,
 * security, then four doors into the finance settings (categories, bank SMS, import/export, test tools).
 * Each door opens its own page, so no single screen has everything on it.
 */
@Composable
fun ProfileTab(
    viewModel: FinanceViewModel
) {
    val context = LocalContext.current
    // Earlier versions kept AI API keys here; wipe them from the phone.
    LaunchedEffect(Unit) { context.getSharedPreferences("chatbot_prefs", android.content.Context.MODE_PRIVATE).edit().clear().apply() }

    // "" = the list; otherwise the settings page that is open.
    var page by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = page.isNotEmpty()) { page = "" }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (page) {
            "categories" -> SettingsPage("Categories & budgets", onBack = { page = "" }) {
                item { CategoryManagementCard(viewModel = viewModel) }
            }
            "sms" -> SettingsPage("Bank SMS detection", onBack = { page = "" }) {
                item { AutoDetectSettingsCard() }
                item { SmartMessageParserCard(viewModel = viewModel) }
            }
            "data" -> SettingsPage("Import, export & scan", onBack = { page = "" }) {
                item { FinanceToolsSection(viewModel) }
                item { KiteImportCard() }
            }
            "test" -> SettingsPage("Test tools", onBack = { page = "" }) {
                item { TesterCard(initiallyOpen = true) }
            }
            "privacy" -> SettingsPage("Privacy policy", onBack = { page = "" }) {
                item { PrivacyPolicyCard() }
            }
            "erase" -> SettingsPage("Erase data", onBack = { page = "" }) {
                item { EraseDataCard(viewModel) }
            }
            else -> ProfileHome(viewModel, onOpen = { page = it })
        }
    }
}

/** One settings page: a back arrow with the page name, then its cards. */
@Composable
private fun SettingsPage(title: String, onBack: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onBack() }.padding(vertical = 4.dp, horizontal = 2.dp)) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to Profile", tint = PolishTextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    CapsLabel("Profile")
                    Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp, color = PolishTextPrimary)
                }
            }
        }
        content()
    }
}

@Composable
private fun ProfileHome(viewModel: FinanceViewModel, onOpen: (String) -> Unit) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Request higher resolution image from Google
    val highResProfilePicUrl = currentUser?.photoUrl?.toString()?.replace("s96-c", "s500-c")

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---- Account
        item {
            val user = currentUser
            if (user != null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        CapsLabel("Account")
                        Text("Profile & settings", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp, color = PolishTextPrimary)
                    }
                    SettingsGroup {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.size(44.dp), shape = CircleShape, color = Color.Transparent,
                                border = androidx.compose.foundation.BorderStroke(1.5.dp, Brush.sweepGradient(listOf(MediumPurple, EmeraldGreen, MediumPurple)))
                            ) {
                                AsyncImage(model = highResProfilePicUrl, contentDescription = null, modifier = Modifier.fillMaxSize().padding(2.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(user.displayName ?: "Zenith User", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1)
                                Text(user.email ?: "", fontSize = 12.sp, color = PolishTextSecondary, maxLines = 1)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(EmeraldGreen))
                                Spacer(Modifier.width(5.dp))
                                Text("Google", fontSize = 11.sp, color = PolishTextSecondary)
                            }
                        }
                    }
                }
            } else {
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

        // ---- Sync (only when signed in)
        if (currentUser != null) {
            item {
                val pausedUntil by viewModel.syncPausedUntil.collectAsStateWithLifecycle()
                val pending by viewModel.pendingWrites.collectAsStateWithLifecycle()
                val paused = pausedUntil > System.currentTimeMillis()
                var askDuration by remember { mutableStateOf(false) }
                var askResume by remember { mutableStateOf(false) }
                // Turning sync back on always asks how much to bring in step. "Everything" is the big button, one tap.
                if (askResume) {
                    AlertDialog(
                        onDismissRequest = { askResume = false },
                        title = { Text("Turn cloud sync back on") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.resumeSync(everything = true); askResume = false },
                                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)
                                ) { Text("Sync everything", fontWeight = FontWeight.SemiBold) }
                                Text("Brings this phone and the cloud fully in step, including anything the cloud is missing.", fontSize = 12.sp, color = PolishTextSecondary)
                                Spacer(Modifier.height(2.dp))
                                OutlinedButton(
                                    onClick = { viewModel.resumeSync(everything = false); askResume = false },
                                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)
                                ) { Text("Only from today onwards") }
                                Text("Older data is left where it is. Only changes made from now on are synced.", fontSize = 12.sp, color = PolishTextSecondary)
                            }
                        },
                        confirmButton = {},
                        dismissButton = { TextButton(onClick = { askResume = false }) { Text("Cancel") } }
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "CLOUD SYNC", badge = "ENCRYPTED")
                    SettingsGroup {
                        SettingsRow(
                            Icons.Default.CloudSync, MediumPurple, "Sync now",
                            if (isSyncing) "Syncing data…" else "Up to date · tap to sync",
                            onClick = { if (!isSyncing) viewModel.syncWithFirebase(onSuccess = {}, onError = {}) }
                        ) {
                            if (isSyncing) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MediumPurple)
                            else Icon(Icons.Default.CloudDone, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(18.dp))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRow(
                            Icons.Default.PauseCircle, GoldenOrange, "Pause cloud sync",
                            when {
                                !paused -> "Changes stay saved on this phone"
                                pausedUntil == Long.MAX_VALUE -> "Paused until you turn it back on" + (if (pending > 0) " · $pending waiting" else "")
                                else -> "Paused until " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(pausedUntil)) + (if (pending > 0) " · $pending waiting" else "")
                            }
                        ) {
                            CompactSwitch(checked = paused, tone = GoldenOrange) { on -> if (on) askDuration = true else askResume = true }
                        }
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

        // ---- App: appearance and security
        item {
            val isAppLockEnabled by viewModel.isAppLockEnabled.collectAsStateWithLifecycle()
            val isBiometricAvailable = remember { com.example.data.BiometricAuthManager.isBiometricAvailable(context) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionHeader(title = "APP")
                SettingsGroup {
                    SettingsRow(Icons.Default.Palette, MediumPurple, "Theme", null) {
                        Row(
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(3.dp)
                        ) {
                            listOf("System", "Light", "Dark").forEachIndexed { index, label ->
                                val isSelected = themeMode == index
                                Text(
                                    label, fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) PolishTextPrimary else PolishTextSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                                        .clickable { viewModel.setThemeMode(index, context) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(Icons.Default.Fingerprint, MediumPurple, "App lock", if (isBiometricAvailable) "Fingerprint or PIN to open Zenith" else "Set up a PIN or fingerprint on the phone first") {
                        CompactSwitch(checked = isAppLockEnabled, tone = MediumPurple, enabled = isBiometricAvailable || isAppLockEnabled) {
                            if (isBiometricAvailable) viewModel.setAppLockEnabled(it, context)
                            else if (!it) viewModel.setAppLockEnabled(false, context)
                            else android.widget.Toast.makeText(context, "Please set up a PIN or Fingerprint on your phone first.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }

        // ---- Finance settings: each row opens its own page
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionHeader(title = "FINANCE SETTINGS")
                SettingsGroup {
                    SettingsRow(Icons.Default.Category, MediumPurple, "Categories & budgets", "Expense categories, monthly budgets, income sources", onClick = { onOpen("categories") }) { Chevron() }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(Icons.Default.Sms, EmeraldGreen, "Bank SMS detection", "Auto-detect, the card that opens by itself, paste a message", onClick = { onOpen("sms") }) { Chevron() }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(Icons.Default.ImportExport, MediumPurple, "Import, export & scan", "CSV files, receipt scanning, remove duplicates", onClick = { onOpen("data") }) { Chevron() }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(Icons.Default.BugReport, GoldenOrange, "Test tools", "Try notifications and entries without paying anyone", onClick = { onOpen("test") }) { Chevron() }
                }
            }
        }

        // ---- Home-screen widget: which design it uses
        item { WidgetStylePicker() }

        // ---- Investments: how SIPs are recorded
        item { InvestSettings() }

        // ---- About
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionHeader(title = "PRIVACY & DATA")
                SettingsGroup {
                    SettingsRow(Icons.Default.PrivacyTip, EmeraldGreen, "Privacy policy", "What Zenith stores, where it goes and your choices", onClick = { onOpen("privacy") }) { Chevron() }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(Icons.Default.DeleteForever, SoftRed, "Erase data", "Delete your data from the cloud, this phone, or both", onClick = { onOpen("erase") }) { Chevron() }
                }
            }
        }

        // ---- Footer
        item {
            if (currentUser != null) {
                OutlinedButton(
                    onClick = { viewModel.signOutAndClearData() },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, SoftRed.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRed),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign out", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CapsLabel("Zenith v2.4.0")
                CapsLabel("Help & support")
            }
        }
    }
}

/** A bordered box that holds a few settings rows, one under the other. */
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) { Column(content = content) }
}

/** One compact settings row: icon, title with an optional second line, and something on the right (switch, arrow, status). */
@Composable
private fun SettingsRow(
    icon: ImageVector, tint: Color, title: String, subtitle: String?,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable { onClick() } else it }.padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(modifier = Modifier.size(30.dp), shape = RoundedCornerShape(8.dp), color = tint.copy(alpha = 0.14f)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = PolishTextPrimary, maxLines = 1)
            if (subtitle != null) Text(subtitle, fontSize = 11.5.sp, color = PolishTextSecondary, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun Chevron() = Icon(Icons.Default.ChevronRight, contentDescription = null, tint = PolishTextSecondary, modifier = Modifier.size(18.dp))

/** A switch drawn a little smaller than the standard one, to suit the compact rows. */
@Composable
private fun CompactSwitch(checked: Boolean, tone: Color, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange, enabled = enabled,
        modifier = Modifier.height(24.dp).graphicsLayer(scaleX = 0.78f, scaleY = 0.78f),
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = tone,
            uncheckedThumbColor = PolishTextSecondary,
            uncheckedTrackColor = PolishBorder.copy(alpha = 0.5f)
        )
    )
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
