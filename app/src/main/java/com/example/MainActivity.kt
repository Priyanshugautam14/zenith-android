package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BiometricAuthManager
import com.example.ui.screens.MainAppScreen
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import com.example.viewmodel.FinanceViewModelFactory

class MainActivity : FragmentActivity() {

    private val viewModel: FinanceViewModel by viewModels {
        FinanceViewModelFactory(application, (application as FinanceApplication).repository)
    }

    private var lastStopTime = 0L

    override fun onStop() {
        super.onStop()
        lastStopTime = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        // Re-lock on a cold start, or after the app has been in the background for a while.
        // Short trips (file picker, camera, biometric dialog) must not re-lock the app.
        val awayMs = System.currentTimeMillis() - lastStopTime
        if (lastStopTime == 0L || awayMs > 30_000L) {
            viewModel.setAuthenticated(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val isAppLockEnabled by viewModel.isAppLockEnabled.collectAsStateWithLifecycle()
            val isAuthenticated by viewModel.isAuthenticated.collectAsStateWithLifecycle()
            
            val isDark = when (themeMode) {
                1 -> false
                2 -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }

            LaunchedEffect(isAppLockEnabled, isAuthenticated) {
                android.util.Log.d("Zenith_Auth", "LaunchedEffect: enabled=$isAppLockEnabled, auth=$isAuthenticated")
                if (isAppLockEnabled && !isAuthenticated) {
                    // Slight delay to ensure the UI is ready
                    kotlinx.coroutines.delay(300)
                    BiometricAuthManager.showBiometricPrompt(
                        activity = this@MainActivity,
                        onSuccess = { 
                            android.util.Log.d("Zenith_Auth", "Authentication Successful")
                            viewModel.setAuthenticated(true) 
                        },
                        onError = { error ->
                            android.util.Log.e("Zenith_Auth", "Authentication Error: $error")
                            // If it's a permanent error or no biometric, we might need a fallback
                            // but for now we rely on the manual UNLOCK button
                        }
                    )
                }
            }

            MyApplicationTheme(darkTheme = isDark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (isAppLockEnabled && !isAuthenticated) {
                        // Zenith Premium Lock Screen
                        Box(
                            modifier = Modifier.fillMaxSize().background(DarkPolishBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(24.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(80.dp),
                                    shape = CircleShape,
                                    color = MediumPurple.copy(alpha = 0.1f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(40.dp),
                                            tint = MediumPurple
                                        )
                                    }
                                }
                                Text(
                                    text = "ZENITH SECURED",
                                    style = TextStyle(
                                        color = AccentWhite,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 2.sp
                                    )
                                )
                                Button(
                                    onClick = {
                                        BiometricAuthManager.showBiometricPrompt(
                                            activity = this@MainActivity,
                                            onSuccess = { viewModel.setAuthenticated(true) },
                                            onError = { /* Handle error */ }
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple)
                                ) {
                                    Text("UNLOCK", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    } else {
                        MainAppScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        if (intent.action == Intent.ACTION_SEND) {
            if (intent.type?.startsWith("image/") == true) {
                @Suppress("DEPRECATION")
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (uri != null) {
                    viewModel.setSharedImageUri(uri)
                }
            }
        }

        // Widget navigation intent
        val mode = intent.getStringExtra("nav_mode")
        val tab = intent.getIntExtra("target_tab", -1)
        if (mode != null && tab != -1) {
            viewModel.triggerNavigation(mode, tab)
        }
    }
}
