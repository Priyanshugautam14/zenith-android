package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import com.example.presentation.calendar.viewmodel.CalendarViewModel
import com.example.presentation.calendar.screens.*
import kotlinx.coroutines.launch

@Composable
fun MainAppScreen(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier
) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.example.FinanceApplication
    val calendarViewModel: CalendarViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = com.example.viewmodel.FinanceViewModelFactory(app, app.repository)
    )

    val savingsViewModel: com.example.viewmodel.SavingsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = com.example.viewmodel.FinanceViewModelFactory(app, app.repository)
    )

    // --- Navigation State ---
    var navMode by remember { mutableStateOf("MASTER") } // "MASTER", "FINANCE", "TASKS", "CALENDAR" or "SAVINGS"
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedEmailForCalendars by remember { mutableStateOf<String?>(null) }
    
    val context = androidx.compose.ui.platform.LocalContext.current
    
    val sharedUri by viewModel.sharedImageUri.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val navTrigger by viewModel.navigationTrigger.collectAsStateWithLifecycle()

    LaunchedEffect(navTrigger) {
        navTrigger?.let { (mode, tab) ->
            navMode = mode
            selectedTab = tab
            viewModel.consumeNavigationTrigger()
        }
    }

    // --- Load Theme on Start ---
    LaunchedEffect(Unit) {
        viewModel.loadThemeMode(context)
    }

    // --- Live Sync ---
    // Listen for cloud changes while the app is visible; stop when it goes to the background
    // (Android blocks background network for this app anyway). Local changes are sent instantly.
    LaunchedEffect(currentUser) {
        if (currentUser != null) viewModel.startLiveSync() else viewModel.stopLiveSync()
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> viewModel.startLiveSync()
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> viewModel.stopLiveSync()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // --- Back Stack Handling ---
    BackHandler(enabled = navMode != "MASTER" || selectedTab != 0) {
        if (navMode != "MASTER") {
            navMode = "MASTER"
            selectedTab = 0
        } else if (selectedTab != 0) {
            selectedTab = 0
        }
    }

    if (sharedUri != null) {
        GeminiScanDialog(
            viewModel = viewModel,
            imageUri = sharedUri!!,
            onDismiss = { viewModel.consumeSharedImageUri() }
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }

    // Calendar Account addition
    val calendarSignInLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        android.util.Log.d("Zenith_Auth", "Google Sign-In Activity Result received. Code: ${result.resultCode}")
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val task = com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
                android.util.Log.d("Zenith_Auth", "Google Sign-In Success. Email: ${account?.email}")
                android.util.Log.d("Zenith_Auth", "Granted Scopes: ${account?.grantedScopes}")
                calendarViewModel.onGoogleAccountResult(account)
            } catch (e: Exception) {
                android.util.Log.e("Zenith_Auth", "Google Sign-In Failed Exception", e)
                android.widget.Toast.makeText(context, "Account addition failed: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        } else {
            android.util.Log.w("Zenith_Auth", "Google Sign-In Cancelled or Failed by user.")
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val userFirstName = currentUser?.displayName?.split(" ")?.firstOrNull() ?: "User"
            val profilePicUrl = currentUser?.photoUrl?.toString()?.replace("s96-c", "s500-c")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Zenith logo (same artwork as the launcher icon and the web app); tap = Home
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                navMode = "MASTER"
                                selectedTab = 0
                            }
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.example.R.drawable.ic_launcher_background),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.example.R.drawable.ic_launcher_foreground),
                            contentDescription = "Zenith home",
                            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = 1.25f, scaleY = 1.25f)
                        )
                    }
                    Column {
                        val hubLabel = when {
                            selectedTab == 11 -> "USER PROFILE"
                            navMode == "SAVINGS" -> "SAVINGS"
                            navMode == "FINANCE" -> "FINANCE HUB"
                            navMode == "TASKS" -> "TASK MANAGER"
                            else -> "PERSONAL HUB"
                        }
                        Text(text = hubLabel, style = MaterialTheme.typography.labelSmall, color = PolishTextSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(text = "Zenith", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Live sync status: Live · Saving N · Offline · Connecting. Tap = reconnect.
                    val live by viewModel.liveStatus.collectAsStateWithLifecycle()
                    val pending by viewModel.pendingWrites.collectAsStateWithLifecycle()
                    val pausedUntil by viewModel.syncPausedUntil.collectAsStateWithLifecycle()
                    val paused = pausedUntil > System.currentTimeMillis()
                    val (label, tone) = when {
                        currentUser == null -> "Sign in" to PolishTextSecondary
                        paused -> "Paused" to PolishTextSecondary
                        isSyncing || live == com.example.data.sync.LiveSync.Status.CONNECTING -> "Connecting" to MediumPurple
                        live == com.example.data.sync.LiveSync.Status.OFFLINE || live == com.example.data.sync.LiveSync.Status.OFF -> (if (pending > 0) "Offline · $pending" else "Offline") to GoldenOrange
                        pending > 0 -> "Saving $pending" to MediumPurple
                        else -> "Live" to EmeraldGreen
                    }
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = tone.copy(alpha = 0.12f), contentColor = tone),
                        onClick = {
                            if (!isSyncing && currentUser != null) {
                                viewModel.syncWithFirebase(
                                    onSuccess = {},
                                    onError = { err -> android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show() }
                                )
                            }
                        },
                        enabled = currentUser != null
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!paused && (isSyncing || live == com.example.data.sync.LiveSync.Status.CONNECTING || (pending > 0 && live == com.example.data.sync.LiveSync.Status.LIVE))) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = tone, strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = if (paused) Icons.Default.PauseCircle else if (live == com.example.data.sync.LiveSync.Status.LIVE) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                    contentDescription = null, modifier = Modifier.size(16.dp), tint = tone
                                )
                            }
                            Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tone)
                        }
                    }

                    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
                    IconButton(onClick = { viewModel.setThemeMode((themeMode + 1) % 3, context) }) {
                        val icon = when (themeMode) {
                            1 -> Icons.Default.LightMode
                            2 -> Icons.Default.DarkMode
                            else -> Icons.Default.AutoAwesome
                        }
                        Icon(imageVector = icon, contentDescription = null, tint = if (themeMode == 1) GoldenOrange else PolishTextPrimary)
                    }

                    // Profile (moved here from the bottom bar)
                    val onProfile = navMode == "MASTER" && selectedTab == 11
                    Surface(
                        modifier = Modifier.size(34.dp).clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null
                        ) { navMode = "MASTER"; selectedTab = 11 },
                        shape = CircleShape,
                        color = if (onProfile) MediumPurple else PolishBorder,
                        border = if (onProfile) androidx.compose.foundation.BorderStroke(2.dp, MediumPurple) else null
                    ) {
                        if (profilePicUrl != null) {
                            coil.compose.AsyncImage(
                                model = profilePicUrl, contentDescription = "Profile",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop
                            )
                        } else {
                            Icon(Icons.Default.Person, contentDescription = "Profile", modifier = Modifier.padding(6.dp), tint = if (onProfile) androidx.compose.ui.graphics.Color.White else PolishTextSecondary)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
            AnimatedContent(
                targetState = navMode,
                transitionSpec = {
                    if (targetState != "MASTER") {
                        (slideInHorizontally { it } + fadeIn() + scaleIn(initialScale = 0.92f)).togetherWith(slideOutHorizontally { -it } + fadeOut())
                    } else {
                        (slideInHorizontally { -it } + fadeIn()).togetherWith(slideOutHorizontally { it } + fadeOut() + scaleOut(targetScale = 0.92f))
                    }
                },
                label = "modeTransition"
            ) { mode ->
                when (mode) {
                    "MASTER" -> {
                        when (selectedTab) {
                            0 -> HomeHubTab(
                                viewModel = viewModel,
                                calendarViewModel = calendarViewModel,
                                onNavigateToFinance = { navMode = "FINANCE"; selectedTab = 2 },
                                onNavigateToTasks = { navMode = "TASKS"; selectedTab = 8 },
                                onNavigateToCalendar = { navMode = "CALENDAR"; selectedTab = 13 },
                                onNavigateToSavings = { navMode = "SAVINGS"; selectedTab = 20 },
                                onNavigateToCards = { navMode = "FINANCE"; selectedTab = 12 }
                            )
                            5 -> ChatTab(viewModel)
                            11 -> ProfileTab(viewModel)
                            else -> HomeHubTab(
                                viewModel = viewModel,
                                calendarViewModel = calendarViewModel,
                                onNavigateToFinance = { navMode = "FINANCE"; selectedTab = 2 },
                                onNavigateToTasks = { navMode = "TASKS"; selectedTab = 8 },
                                onNavigateToCalendar = { navMode = "CALENDAR"; selectedTab = 13 },
                                onNavigateToSavings = { navMode = "SAVINGS"; selectedTab = 20 },
                                onNavigateToCards = { navMode = "FINANCE"; selectedTab = 12 }
                            )
                        }
                    }
                    "FINANCE" -> {
                        when (selectedTab) {
                            2 -> DashboardTab(viewModel, snackbarHostState = snackbarHostState)
                            3 -> LogExpenseTab(viewModel, snackbarHostState = snackbarHostState)
                            4 -> LogIncomeTab(viewModel, snackbarHostState = snackbarHostState)
                            6 -> FinanceSettingsTab(viewModel)
                            12 -> CreditCardTab(viewModel, snackbarHostState = snackbarHostState)
                            else -> DashboardTab(viewModel, snackbarHostState = snackbarHostState)
                        }
                    }
                    "SAVINGS" -> SavingsTab(viewModel, savingsViewModel, tab = selectedTab, onTab = { selectedTab = it }, snackbarHostState = snackbarHostState)
                    "CALENDAR" -> {
                        when (selectedTab) {
                            13 -> EventsListScreen(calendarViewModel)
                            14 -> ConnectedAccountsScreen(
                                viewModel = calendarViewModel,
                                onAddAccount = {
                                    val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN)
                                        .requestEmail()
                                        .requestScopes(com.google.android.gms.common.api.Scope("https://www.googleapis.com/auth/calendar"))
                                        .build()
                                    val client = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(context, gso)
                                    client.signOut().addOnCompleteListener {
                                        calendarSignInLauncher.launch(client.signInIntent)
                                    }
                                },
                                onManageCalendars = { email ->
                                    selectedEmailForCalendars = email
                                    selectedTab = 15
                                }
                            )
                            15 -> {
                                selectedEmailForCalendars?.let { email ->
                                    CalendarSelectionScreen(
                                        email = email,
                                        viewModel = calendarViewModel,
                                        onBack = { selectedTab = 14 }
                                    )
                                } ?: run { selectedTab = 14 }
                            }
                            else -> EventsListScreen(calendarViewModel)
                        }
                    }
                    "TASKS" -> {
                        when (selectedTab) {
                            7 -> TasksTab(viewModel, workspace = "Office", snackbarHostState = snackbarHostState)
                            8 -> TasksTab(viewModel, workspace = "Freelance", snackbarHostState = snackbarHostState)
                            9 -> TasksTab(viewModel, workspace = "Personal", snackbarHostState = snackbarHostState)
                            10 -> TaskSettingsTab()
                            else -> TasksTab(viewModel, workspace = "Freelance", snackbarHostState = snackbarHostState)
                        }
                    }
                }
            }

            // Floating Nav Bar
            Box(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 28.dp, vertical = 14.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shadowElevation = 14.dp,
                    tonalElevation = 0.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MediumPurple.copy(alpha = 0.18f))
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val fullWidth = maxWidth
                        val currentItemsCount = when(navMode) {
                            "MASTER" -> 5
                            "FINANCE" -> 5
                            "CALENDAR" -> 2
                            "SAVINGS" -> 3
                            else -> 4
                        }
                        val itemWidth = fullWidth / currentItemsCount
                        
                        val indicatorIndex = if (navMode == "MASTER") {
                            when {
                                selectedTab == 0 -> 0f
                                selectedTab in listOf(1, 7, 8, 9, 10) -> 1f // Tasks
                                selectedTab in 2..4 || selectedTab == 6 || selectedTab == 12 -> 2f // Finance
                                selectedTab in 13..16 -> 3f // Calendar
                                selectedTab in 20..22 || selectedTab == 5 -> 4f // Savings (took the AI chat slot)
                                selectedTab == 11 -> 5f // Profile
                                else -> 0f
                            }
                        } else if (navMode == "FINANCE") {
                            when(selectedTab) {
                                2 -> 0f
                                3 -> 1f
                                4 -> 2f
                                6 -> 3f
                                12 -> 4f
                                else -> 0f
                            }
                        } else if (navMode == "CALENDAR") {
                            when(selectedTab) {
                                13 -> 0f
                                14 -> 1f
                                else -> 0f
                            }
                        } else if (navMode == "SAVINGS") {
                            when (selectedTab) { 21 -> 1f; 22 -> 2f; else -> 0f }
                        } else {
                            when(selectedTab) {
                                7 -> 0f
                                8 -> 1f
                                9 -> 2f
                                10 -> 3f
                                else -> 1f
                            }
                        }
                        
                        val indicatorOffset by animateDpAsState(
                            targetValue = itemWidth * indicatorIndex,
                            animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioLowBouncy),
                            label = "indicatorOffset"
                        )

                        if (!(navMode == "MASTER" && selectedTab == 11)) Box(modifier = Modifier.offset(x = indicatorOffset).width(itemWidth).fillMaxHeight().padding(vertical = 7.dp, horizontal = 6.dp).clip(CircleShape).background(MediumPurple.copy(alpha = 0.20f)))

                        AnimatedContent(
                            targetState = navMode,
                            transitionSpec = {
                                if (targetState != "MASTER") {
                                    // Explosion: Grow outward
                                    (fadeIn(animationSpec = tween(400, easing = FastOutSlowInEasing)) + 
                                     scaleIn(initialScale = 0.0f, animationSpec = tween(400, easing = FastOutSlowInEasing)))
                                        .togetherWith(
                                            scaleOut(targetScale = 2.5f, animationSpec = tween(400, easing = FastOutSlowInEasing)) + 
                                            fadeOut(animationSpec = tween(400))
                                        )
                                } else {
                                    // Vacuum: Shrink back inward
                                    (fadeIn(animationSpec = tween(400)) + 
                                     scaleIn(initialScale = 2.5f, animationSpec = tween(400, easing = FastOutSlowInEasing)))
                                        .togetherWith(
                                            scaleOut(targetScale = 0.0f, animationSpec = tween(400, easing = FastOutSlowInEasing)) +
                                            fadeOut(animationSpec = tween(400))
                                        )
                                }
                            },
                            label = "centerExpansion",
                            modifier = Modifier.fillMaxSize()
                        ) { mode ->
                            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                if (mode == "MASTER") {
                                    NavItem(icon = if (selectedTab == 0) Icons.Filled.Dashboard else Icons.Outlined.Dashboard, selected = selectedTab == 0, onClick = { selectedTab = 0 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab in listOf(1, 7, 8, 9, 10)) Icons.AutoMirrored.Filled.Assignment else Icons.AutoMirrored.Outlined.Assignment, selected = selectedTab in listOf(1, 7, 8, 9, 10), onClick = { navMode = "TASKS"; selectedTab = 8 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab in 2..4 || selectedTab == 6 || selectedTab == 12) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet, selected = selectedTab in 2..4 || selectedTab == 6 || selectedTab == 12, onClick = { navMode = "FINANCE"; selectedTab = 2 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab in 13..16) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth, selected = selectedTab in 13..16, onClick = { navMode = "CALENDAR"; selectedTab = 13 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab in 20..22) Icons.Filled.Savings else Icons.Outlined.Savings, selected = selectedTab in 20..22, onClick = { navMode = "SAVINGS"; selectedTab = 20 }, modifier = Modifier.weight(1f))
                                } else if (mode == "FINANCE") {
                                    NavItem(icon = if (selectedTab == 2) Icons.Filled.Dashboard else Icons.Outlined.Dashboard, selected = selectedTab == 2, onClick = { selectedTab = 2 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 3) Icons.Filled.TrendingDown else Icons.Outlined.TrendingDown, selected = selectedTab == 3, onClick = { selectedTab = 3 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 4) Icons.Filled.TrendingUp else Icons.Outlined.TrendingUp, selected = selectedTab == 4, onClick = { selectedTab = 4 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 6) Icons.Filled.Settings else Icons.Outlined.Settings, selected = selectedTab == 6, onClick = { selectedTab = 6 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 12) Icons.Filled.CreditCard else Icons.Outlined.CreditCard, selected = selectedTab == 12, onClick = { selectedTab = 12 }, modifier = Modifier.weight(1f))
                                } else if (mode == "SAVINGS") {
                                    NavItem(icon = if (selectedTab == 20) Icons.Filled.Savings else Icons.Outlined.Savings, selected = selectedTab == 20, onClick = { selectedTab = 20 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 21) Icons.Filled.Bolt else Icons.Outlined.Bolt, selected = selectedTab == 21, onClick = { selectedTab = 21 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 22) Icons.Filled.Insights else Icons.Outlined.Insights, selected = selectedTab == 22, onClick = { selectedTab = 22 }, modifier = Modifier.weight(1f))
                                } else if (mode == "CALENDAR") {
                                    NavItem(icon = if (selectedTab == 13) Icons.Filled.EventNote else Icons.Outlined.EventNote, selected = selectedTab == 13, onClick = { selectedTab = 13 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 14) Icons.Filled.GroupAdd else Icons.Outlined.GroupAdd, selected = selectedTab == 14, onClick = { selectedTab = 14 }, modifier = Modifier.weight(1f))
                                } else {
                                    NavItem(icon = Icons.Default.Business, selected = selectedTab == 7, onClick = { selectedTab = 7 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = Icons.Default.CurrencyRupee, selected = selectedTab == 8, onClick = { selectedTab = 8 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = Icons.Default.Person, selected = selectedTab == 9, onClick = { selectedTab = 9 }, modifier = Modifier.weight(1f))
                                    NavItem(icon = if (selectedTab == 10) Icons.Filled.Settings else Icons.Outlined.Settings, selected = selectedTab == 10, onClick = { selectedTab = 10 }, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FinanceSettingsTab(viewModel: FinanceViewModel) {
    var showImportDialog by remember { mutableStateOf(false) }
    var showScanDialog by remember { mutableStateOf(false) }
    var selectedImageUri by remember { mutableStateOf<android.net.Uri?>(null) }
    
    val context = LocalContext.current
    
    val imagePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            showScanDialog = true
        }
    }

    if (showScanDialog && selectedImageUri != null) {
        GeminiScanDialog(
            viewModel = viewModel,
            imageUri = selectedImageUri!!,
            onDismiss = {
                showScanDialog = false
                selectedImageUri = null
            }
        )
    }

    val createDocumentLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val csvContent = viewModel.getTransactionsCsvString()
                val outputStream = context.contentResolver.openOutputStream(uri)
                outputStream?.use { 
                    it.write(csvContent.toByteArray())
                }
                android.widget.Toast.makeText(context, "Data exported successfully!", android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "Export failed: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    val sampleTemplateLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val sampleContent = "Type,Date,Amount,CategoryOrSource,Account,Description\n" +
                                   "Expense,2026-07-12,250.00,Food,Cash,Work Lunch Sample\n" +
                                   "Income,2026-07-01,5000.00,Salary,Bank,Monthly Pay Sample"
                context.contentResolver.openOutputStream(uri)?.use { 
                    it.write(sampleContent.toByteArray())
                }
                android.widget.Toast.makeText(context, "Sample template saved!", android.widget.Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "Failed to save sample: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showImportDialog) {
        CsvImportExportDialog(
            viewModel = viewModel,
            defaultType = "Expense",
            onDismiss = { showImportDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 140.dp)
    ) {
        item {
            Column {
                CapsLabel("Configuration")
                Text("Settings & categories", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp, color = PolishTextPrimary)
            }
        }
        item {
            FinanceToolsCard(
                onImport = { showImportDialog = true },
                onExport = { createDocumentLauncher.launch("zenith_backup.csv") },
                onScan = { imagePickerLauncher.launch("image/*") },
                onDownloadSample = { sampleTemplateLauncher.launch("zenith_sample_template.csv") },
                onCleanupDuplicates = {
                    viewModel.cleanupDuplicates { count ->
                        android.widget.Toast.makeText(context, "Removed $count duplicate entries.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            )
        }
        item { AutoDetectSettingsCard() }
        item { SmartMessageParserCard(viewModel = viewModel) }
        item { CategoryManagementCard(viewModel = viewModel) }
    }
}

@Composable
fun FinanceToolsCard(
    onImport: () -> Unit,
    onExport: () -> Unit,
    onScan: () -> Unit,
    onDownloadSample: () -> Unit,
    onCleanupDuplicates: () -> Unit
) {
    var showTemplate by remember { mutableStateOf(false) }
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                ZenithCardTitle(Icons.Default.Build, "Data & scanning tools", "CSV import/export and receipt scanning", modifier = Modifier.weight(1f))
                
                IconButton(onClick = onCleanupDuplicates, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.AutoDelete, contentDescription = "Clean Duplicates", tint = PolishTextSecondary, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            
            // AI Scan Section
            Button(
                onClick = onScan,
                modifier = Modifier.fillMaxWidth().height(48.dp).padding(bottom = 8.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MediumPurple.copy(alpha = 0.14f), contentColor = MediumPurple)
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Receipt / Screenshot", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onImport,
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple, contentColor = MaterialTheme.colorScheme.onPrimary)
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onExport,
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            TextButton(
                onClick = { showTemplate = !showTemplate },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    if (showTemplate) "Hide Template" else "View Required CSV Format",
                    fontSize = 11.sp, color = MediumPurple, fontWeight = FontWeight.Bold
                )
            }

            if (showTemplate) {
                val sampleText = "Type,Date,Amount,CategoryOrSource,Account,Description\n" +
                               "Expense,2026-07-12,250.00,Food,Credit Card,Lunch\n" +
                               "Income,2026-07-01,5000.00,Salary,Bank,Salary"

                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("SAMPLE FORMAT:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(onClick = {
                                    clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(sampleText))
                                    android.widget.Toast.makeText(context, "Copied to clipboard!", android.widget.Toast.LENGTH_SHORT).show()
                                }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = MediumPurple, modifier = Modifier.size(14.dp))
                                }
                                IconButton(onClick = onDownloadSample, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.FileDownload, contentDescription = "Download Sample", tint = MediumPurple, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = sampleText,
                            fontSize = 10.sp, color = PolishTextSecondary, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, lineHeight = 14.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("* Dates should be YYYY-MM-DD. Type must be 'Income' or 'Expense'.", fontSize = 9.sp, color = MediumPurple)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = PolishBorder.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(12.dp))

            TextButton(
                onClick = onCleanupDuplicates,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = SoftRed)
            ) {
                Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Deduplicate My Records", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun TaskSettingsTab() {
    Box(modifier = Modifier.fillMaxSize().padding(bottom = 120.dp), contentAlignment = Alignment.Center) {
        Text("Task Settings - Under Construction", color = PolishTextSecondary, fontSize = 14.sp)
    }
}

@Composable
fun NavItem(
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(targetValue = if (selected) 1.08f else 1.0f, animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioLowBouncy))
    val tint by animateColorAsState(targetValue = if (selected) MediumPurple else PolishTextSecondary)
    Box(modifier = modifier.fillMaxHeight().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { onClick() }, contentAlignment = Alignment.Center) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp).graphicsLayer(scaleX = scale, scaleY = scale))
    }
}
