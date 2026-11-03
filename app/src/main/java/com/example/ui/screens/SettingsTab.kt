package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import com.example.data.firebase.FirebaseService
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import android.app.Activity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.GoogleAuthProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.compose.ui.window.Dialog
import com.example.data.LocalParserEngine
import com.example.data.ParsedTransaction
import com.example.data.ParserResult
import com.example.ui.theme.*
import com.example.viewmodel.FinanceViewModel
import java.text.NumberFormat
import java.util.Locale
import androidx.compose.ui.draw.clip

@Composable
fun SettingsTab(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null
) {
    // Empty as requested, logic moved to Sidebar/Modals
}

@Composable
fun CategoryManagementCard(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val categoryBudgets by viewModel.allCategoryBudgets.collectAsStateWithLifecycle()
    val incomeCategories by viewModel.allIncomeCategories.collectAsStateWithLifecycle()
    var selectedSubTab by remember { mutableIntStateOf(0) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ZenithCardTitle(Icons.Default.Category, "Categories & sources", "Budgets for expenses, sources for income")
            Spacer(modifier = Modifier.height(12.dp))

            TabRow(
                selectedTabIndex = selectedSubTab,
                containerColor = Color.Transparent,
                contentColor = MediumPurple,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedSubTab == 0,
                    onClick = { selectedSubTab = 0 },
                    text = { Text("Expenses", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedSubTab == 1,
                    onClick = { selectedSubTab = 1 },
                    text = { Text("Incomes", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (selectedSubTab == 0) {
                // Expense Categories list and add
                var editingCategory by remember { mutableStateOf<com.example.data.model.CategoryBudget?>(null) }
                var newCategoryName by remember { mutableStateOf("") }
                var newBudgetAmount by remember { mutableStateOf("") }
                var isVariableExpense by remember { mutableStateOf(true) }

                // Scrollable list of categories
                Box(modifier = Modifier.heightIn(max = 240.dp)) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(categoryBudgets) { cb ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cb.category,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PolishTextPrimary
                                    )
                                    Text(
                                        text = "${if (cb.isVariable) "Variable" else "Bills"} • Budget: ${formatCurrency(cb.budgetAmount)}",
                                        fontSize = 11.sp,
                                        color = PolishTextSecondary
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            editingCategory = cb
                                            newCategoryName = cb.category
                                            newBudgetAmount = cb.budgetAmount.toInt().toString()
                                            isVariableExpense = cb.isVariable
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit / Rename",
                                            tint = MediumPurple,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { 
                                            if (snackbarHostState != null) {
                                                val deletedItem = cb
                                                viewModel.deleteCategoryBudget(cb.category)
                                                coroutineScope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Category deleted",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        viewModel.updateBudget(
                                                            deletedItem.category,
                                                            deletedItem.budgetAmount,
                                                            deletedItem.isVariable
                                                        )
                                                    }
                                                }
                                            } else {
                                                viewModel.deleteCategoryBudget(cb.category)
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tint = SoftRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = PolishBorder.copy(alpha = 0.5f))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingCategory != null) "Edit Category & Assign Budget" else "Add New Expense Category",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MediumPurple
                    )
                    if (editingCategory != null) {
                        TextButton(
                            onClick = {
                                editingCategory = null
                                newCategoryName = ""
                                newBudgetAmount = ""
                                isVariableExpense = true
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Cancel Edit", color = SoftRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = PolishTextPrimary,
                        unfocusedTextColor = PolishTextPrimary,
                        focusedBorderColor = MediumPurple,
                        unfocusedBorderColor = PolishBorder,
                        focusedLabelColor = MediumPurple,
                        unfocusedLabelColor = PolishTextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("new_expense_category_name_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newBudgetAmount,
                    onValueChange = { newBudgetAmount = it },
                    label = { Text("Budget Amount (₹)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = PolishTextPrimary,
                        unfocusedTextColor = PolishTextPrimary,
                        focusedBorderColor = MediumPurple,
                        unfocusedBorderColor = PolishBorder,
                        focusedLabelColor = MediumPurple,
                        unfocusedLabelColor = PolishTextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("new_expense_category_budget_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Type: ${if (isVariableExpense) "Variable / Spend" else "Bills / Fixed"}", fontSize = 12.sp, color = PolishTextPrimary)
                    Switch(
                        checked = isVariableExpense,
                        onCheckedChange = { isVariableExpense = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = AccentWhite,
                            checkedTrackColor = MediumPurple,
                            uncheckedThumbColor = PolishTextSecondary,
                            uncheckedTrackColor = PolishBorder
                        )
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (newCategoryName.isNotBlank()) {
                            val budgetVal = newBudgetAmount.toDoubleOrNull() ?: 0.0
                            val currentEditing = editingCategory
                            if (currentEditing != null) {
                                viewModel.renameCategoryBudget(
                                    oldCategory = currentEditing.category,
                                    newCategory = newCategoryName.trim(),
                                    budgetAmount = budgetVal,
                                    isVariable = isVariableExpense
                                )
                                editingCategory = null
                            } else {
                                viewModel.updateBudget(newCategoryName.trim(), budgetVal, isVariableExpense)
                            }
                            newCategoryName = ""
                            newBudgetAmount = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (editingCategory != null) "Update Category" else "Add Expense Category",
                        color = AccentWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

            } else {
                // Income Categories list and add
                var newIncomeName by remember { mutableStateOf("") }

                // Scrollable list of categories
                Box(modifier = Modifier.heightIn(max = 240.dp)) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(incomeCategories) { ic ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ic.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PolishTextPrimary
                                )
                                IconButton(
                                    onClick = { 
                                        if (snackbarHostState != null) {
                                            val deletedItem = ic
                                            viewModel.deleteIncomeCategory(ic.name)
                                            coroutineScope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Source deleted",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    viewModel.addIncomeCategory(deletedItem.name)
                                                }
                                            }
                                        } else {
                                            viewModel.deleteIncomeCategory(ic.name)
                                        }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = SoftRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = PolishBorder.copy(alpha = 0.5f))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Add New Income Source", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MediumPurple)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newIncomeName,
                    onValueChange = { newIncomeName = it },
                    label = { Text("Income Source Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = PolishTextPrimary,
                        unfocusedTextColor = PolishTextPrimary,
                        focusedBorderColor = MediumPurple,
                        unfocusedBorderColor = PolishBorder,
                        focusedLabelColor = MediumPurple,
                        unfocusedLabelColor = PolishTextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("new_income_category_name_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (newIncomeName.isNotBlank()) {
                            viewModel.addIncomeCategory(newIncomeName.trim())
                            newIncomeName = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Add Income Source", color = AccentWhite, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun FirebaseSyncCard(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    val sharedPrefs = remember { context.getSharedPreferences("google_auth_prefs", Context.MODE_PRIVATE) }
    var webClientId by remember {
        mutableStateOf(
            sharedPrefs.getString("web_client_id", "") ?: ""
        )
    }
    var isAuthOperationLoading by remember { mutableStateOf(false) }

    // Automatically resolve default web client ID from resources if not set
    LaunchedEffect(Unit) {
        val defaultIdResId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (defaultIdResId != 0) {
            val defaultId = context.getString(defaultIdResId)
            android.util.Log.d("GoogleSignIn", "Found default Web Client ID: $defaultId")
            if (defaultId.isNotEmpty() && webClientId != defaultId) {
                webClientId = defaultId
                sharedPrefs.edit().putString("web_client_id", defaultId).apply()
            }
        } else {
            android.util.Log.w("GoogleSignIn", "default_web_client_id resource not found!")
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isAuthOperationLoading = false
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)
                val idToken = account.idToken
                if (idToken != null) {
                    val authInstance = com.example.data.firebase.FirebaseService.auth
                    if (authInstance != null) {
                        isAuthOperationLoading = true
                        val credential = GoogleAuthProvider.getCredential(idToken, null)
                        authInstance.signInWithCredential(credential)
                            .addOnCompleteListener { authTask ->
                                isAuthOperationLoading = false
                                if (authTask.isSuccessful) {
                                    Toast.makeText(context, "Signed in successfully with Google!", Toast.LENGTH_SHORT).show()
                                    // Trigger immediate sync to pull cloud data
                                    viewModel.syncWithFirebase(onSuccess = {}, onError = {})
                                } else {
                                    Toast.makeText(context, "Firebase Authentication failed: ${authTask.exception?.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                    } else {
                        Toast.makeText(context, "Firebase not initialized.", Toast.LENGTH_LONG).show()
                    }
                } else {
                    Toast.makeText(context, "Failed to retrieve Google ID Token. Ensure your Web Client ID is correct.", Toast.LENGTH_LONG).show()
                }
            } catch (e: ApiException) {
                val statusMessage = when (e.statusCode) {
                    10 -> "Developer Error (Status 10):\n1. Ensure SHA-1 fingerprint is added in Firebase project settings.\n2. Ensure Google provider is enabled in Firebase Console.\n3. Verify your Web Client ID."
                    7 -> "Network Error (Status 7): Please check your internet connection."
                    12500 -> "Sign-in cancelled or configuration mismatch (Status 12500)."
                    else -> "Google sign-in failed (Code: ${e.statusCode}): ${e.localizedMessage ?: "Unknown Error"}"
                }
                android.util.Log.e("GoogleSignIn", "ApiException: ${e.statusCode} - ${e.localizedMessage}")
                Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
            }
        } else {
            val msg = if (result.resultCode == Activity.RESULT_CANCELED) {
                "Sign-in cancelled. If you didn't cancel, check if SHA-1 is added to Firebase."
            } else {
                "Sign-in failed with result code: ${result.resultCode}"
            }
            android.util.Log.e("GoogleSignIn", "Result Code: ${result.resultCode}")
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Cloud,
                    contentDescription = null,
                    tint = MediumPurple,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "FIREBASE CLOUD SYNC",
                    style = MaterialTheme.typography.labelMedium,
                    color = MediumPurple,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            val user = currentUser
            if (user != null) {
                // User is Signed In
                Text(
                    text = "Backup & Restore with Firestore",
                    fontSize = 12.sp,
                    color = PolishTextSecondary,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // User Info Card
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = LightPurple.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = MediumPurple
                        ) {
                            if (user.photoUrl != null) {
                                coil.compose.AsyncImage(
                                    model = user.photoUrl.toString(),
                                    contentDescription = "Profile",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = (user.displayName ?: user.email ?: "G").take(1).uppercase(),
                                        color = AccentWhite,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connected via Google",
                                fontSize = 11.sp,
                                color = PolishTextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = user.displayName ?: user.email ?: "Google User",
                                fontSize = 14.sp,
                                color = PolishTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Sync Enabled",
                            tint = EmeraldGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            viewModel.syncWithFirebase(
                                onSuccess = {
                                    Toast.makeText(context, "Cloud sync complete!", Toast.LENGTH_SHORT).show()
                                },
                                onError = { err ->
                                    Toast.makeText(context, "Sync error: $err", Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        enabled = !isSyncing,
                        modifier = Modifier.weight(1f).height(44.dp).testTag("sync_firebase_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = AccentWhite,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            try {
                                com.example.data.firebase.FirebaseService.auth?.signOut()
                                Toast.makeText(context, "Signed out successfully", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Sign out failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.height(44.dp).testTag("sign_out_firebase_button"),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftRed)
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = "Sign Out", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sign Out", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // User is Signed Out
                Text(
                    text = "Link your Google account to securely backup and synchronize your expenses and incomes in real-time.",
                    fontSize = 12.sp,
                    color = PolishTextSecondary,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Google Sign In Button
                Button(
                    onClick = {
                        val authInstance = com.example.data.firebase.FirebaseService.auth
                        if (authInstance == null) {
                            Toast.makeText(context, "Firebase configuration missing or not initialized yet.", Toast.LENGTH_LONG).show()
                            return@Button
                        }
                        if (webClientId.trim().isEmpty()) {
                            Toast.makeText(context, "Please configure your Web Client ID in the Developer settings below first.", Toast.LENGTH_LONG).show()
                            return@Button
                        }
                        isAuthOperationLoading = true
                        try {
                            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                .requestIdToken(webClientId.trim())
                                .requestEmail()
                                .build()
                            val googleSignInClient = GoogleSignIn.getClient(context, gso)
                            // Sign out of Google first to force account selector
                            googleSignInClient.signOut().addOnCompleteListener {
                                launcher.launch(googleSignInClient.signInIntent)
                            }
                        } catch (e: Exception) {
                            isAuthOperationLoading = false
                            Toast.makeText(context, "Failed to initialize Google Sign In client: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled = !isAuthOperationLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_auth_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (isAuthOperationLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = AccentWhite,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Google Logo",
                                tint = AccentWhite,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign In with Google", color = AccentWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ThemeConfigurationCard(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = MediumPurple,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "APPEARANCE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MediumPurple,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeOption(
                    text = "System",
                    isSelected = themeMode == 0,
                    onClick = { viewModel.setThemeMode(0, context) },
                    modifier = Modifier.weight(1f)
                )
                ThemeOption(
                    text = "Light",
                    isSelected = themeMode == 1,
                    onClick = { viewModel.setThemeMode(1, context) },
                    modifier = Modifier.weight(1f)
                )
                ThemeOption(
                    text = "Dark",
                    isSelected = themeMode == 2,
                    onClick = { viewModel.setThemeMode(2, context) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun ThemeOption(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) MediumPurple else Color.Transparent,
        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else PolishTextSecondary
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun GeminiApiKeyCard(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("chatbot_prefs", Context.MODE_PRIVATE) }
    val isGeminiEnabled by viewModel.isGeminiEnabled.collectAsStateWithLifecycle()
    val activeProvider by viewModel.aiProvider.collectAsStateWithLifecycle()
    
    var showConfigDialog by remember { mutableStateOf(false) }

    // Load initial enable state and provider
    LaunchedEffect(Unit) {
        viewModel.setGeminiEnabled(sharedPrefs.getBoolean("is_gemini_enabled", true))
        viewModel.setAiProvider(sharedPrefs.getInt("active_ai_provider", 0))
    }

    if (showConfigDialog) {
        AiConfigurationDialog(
            viewModel = viewModel,
            onDismiss = { showConfigDialog = false }
        )
    }

    Card(
        onClick = { showConfigDialog = true },
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = if (isGeminiEnabled) MediumPurple.copy(alpha = 0.1f) else PolishBorder.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (isGeminiEnabled) MediumPurple else PolishTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "AI CONFIGURATION",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isGeminiEnabled) MediumPurple else PolishTextSecondary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = if (isGeminiEnabled) "Provider: ${if (activeProvider == 0) "Gemini" else "Grok"}" else "AI features are disabled",
                        fontSize = 12.sp,
                        color = PolishTextSecondary
                    )
                }
            }
            
            Switch(
                checked = isGeminiEnabled,
                onCheckedChange = { 
                    viewModel.setGeminiEnabled(it)
                    sharedPrefs.edit().putBoolean("is_gemini_enabled", it).apply()
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AccentWhite,
                    checkedTrackColor = MediumPurple,
                    uncheckedThumbColor = PolishTextSecondary,
                    uncheckedTrackColor = PolishBorder
                )
            )
        }
    }
}

@Composable
fun AiConfigurationDialog(
    viewModel: FinanceViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("chatbot_prefs", Context.MODE_PRIVATE) }
    
    var geminiKey by remember {
        mutableStateOf(sharedPrefs.getString("user_gemini_api_key", "") ?: "")
    }
    var grokKey by remember {
        mutableStateOf(sharedPrefs.getString("user_grok_api_key", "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") ?: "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")
    }
    
    val activeProvider by viewModel.aiProvider.collectAsStateWithLifecycle()
    var isKeyVisible by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "AI Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = PolishTextPrimary
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text("Preferred Provider", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PolishTextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeProvider == 0,
                        onClick = { 
                            viewModel.setAiProvider(0)
                            sharedPrefs.edit().putInt("active_ai_provider", 0).apply()
                        },
                        label = { Text("Gemini", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = activeProvider == 1,
                        onClick = { 
                            viewModel.setAiProvider(1)
                            sharedPrefs.edit().putInt("active_ai_provider", 1).apply()
                        },
                        label = { Text("Grok", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (activeProvider == 0) {
                    OutlinedTextField(
                        value = geminiKey,
                        onValueChange = { geminiKey = it.trim() },
                        label = { Text("Gemini API Key") },
                        singleLine = true,
                        visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                Icon(
                                    imageVector = if (isKeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = null,
                                    tint = PolishTextSecondary
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MediumPurple,
                            unfocusedBorderColor = PolishBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = grokKey,
                        onValueChange = { grokKey = it.trim() },
                        label = { Text("Grok API Key") },
                        singleLine = true,
                        visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                Icon(
                                    imageVector = if (isKeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = null,
                                    tint = PolishTextSecondary
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MediumPurple,
                            unfocusedBorderColor = PolishBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Cancel", color = PolishTextSecondary)
                    }
                    Button(
                        onClick = {
                            sharedPrefs.edit()
                                .putString("user_gemini_api_key", geminiKey)
                                .putString("user_grok_api_key", grokKey)
                                .apply()
                            Toast.makeText(context, "Keys saved locally", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MediumPurple),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Save", color = AccentWhite)
                    }
                }
            }
        }
    }
}

@Composable
fun SmartMessageParserCard(
    viewModel: com.example.viewmodel.FinanceViewModel,
    modifier: Modifier = Modifier
) {
    var messageText by remember { mutableStateOf("") }
    var parseResult by remember { mutableStateOf<ParserResult?>(null) }
    val context = LocalContext.current

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ZenithCardTitle(Icons.Default.FlashOn, "Magic paste", "Log a bank SMS in one tap", tint = EmeraldGreen)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Paste a bank SMS or transaction notification here to automatically log it without typing.",
                fontSize = 12.sp,
                color = PolishTextSecondary,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            OutlinedTextField(
                value = messageText,
                onValueChange = { 
                    messageText = it
                    parseResult = if (it.isBlank()) null else LocalParserEngine.parseMessage(it)
                },
                placeholder = { Text("Paste bank message here...", fontSize = 13.sp) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MediumPurple,
                    unfocusedBorderColor = PolishBorder
                )
            )

            parseResult?.let { result ->
                Spacer(modifier = Modifier.height(16.dp))
                when (result) {
                    is ParserResult.Success -> {
                        val transaction = result.transaction
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (transaction.type == "Expense") ErrorRed.copy(alpha = 0.05f) else EmeraldGreen.copy(alpha = 0.05f)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (transaction.type == "Expense") ErrorRed.copy(alpha = 0.2f) else EmeraldGreen.copy(alpha = 0.2f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Detected ${transaction.type}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (transaction.type == "Expense") ErrorRed else EmeraldGreen
                                    )
                                    Text(text = transaction.date, fontSize = 11.sp, color = PolishTextSecondary)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "₹${transaction.amount}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PolishTextPrimary
                                )
                                Text(
                                    text = "Source: ${transaction.merchant}",
                                    fontSize = 13.sp,
                                    color = PolishTextSecondary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        if (transaction.type == "Expense") {
                                            viewModel.addExpense(
                                                date = transaction.date,
                                                category = "Others",
                                                amount = transaction.amount,
                                                description = transaction.merchant,
                                                source = transaction.account
                                            )
                                        } else {
                                            viewModel.addIncome(
                                                date = transaction.date,
                                                source = transaction.merchant,
                                                destination = transaction.account,
                                                amount = transaction.amount,
                                                description = "Magic Log"
                                            )
                                        }
                                        Toast.makeText(context, "Logged successfully!", Toast.LENGTH_SHORT).show()
                                        messageText = ""
                                        parseResult = null
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (transaction.type == "Expense") ErrorRed else EmeraldGreen
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Confirm & Log", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    is ParserResult.Failure -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                Text(
                                    text = result.reason,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.error,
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


