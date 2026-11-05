package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.CardInfo
import com.example.data.model.CardPayment
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.IncomeCategory
import com.example.data.model.InvestmentItem
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import android.content.Context
import android.net.Uri
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import com.example.data.api.GrokChatRequest
import com.example.data.api.GrokMessage
import com.example.data.api.GrokRetrofitClient
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class FinanceViewModel(private val repository: FinanceRepository) : ViewModel() {

    // --- Theme State ---
    // 0: System Default, 1: Light, 2: Dark
    val themeMode = MutableStateFlow(0)

    fun setThemeMode(mode: Int, context: android.content.Context? = null) {
        themeMode.value = mode
        context?.let {
            val prefs = it.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
            prefs.edit().putInt("theme_mode", mode).apply()
        }
        updateWidget() // widget follows the app theme
    }

    fun loadThemeMode(context: android.content.Context) {
        val prefs = context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
        themeMode.value = prefs.getInt("theme_mode", 0)
        isAppLockEnabled.value = prefs.getBoolean("app_lock_enabled", false)
    }

    // --- App Lock State ---
    val isAppLockEnabled = MutableStateFlow(false)
    val isAuthenticated = MutableStateFlow(false)

    fun setAppLockEnabled(enabled: Boolean, context: android.content.Context) {
        android.util.Log.d("Zenith_Auth", "Setting App Lock to: $enabled")
        isAppLockEnabled.value = enabled
        val prefs = context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().putBoolean("app_lock_enabled", enabled).commit() // Use commit to ensure it's saved immediately
    }

    fun setAuthenticated(auth: Boolean) {
        isAuthenticated.value = auth
    }

    // Deprecated, for backward compatibility if used in UI
    val isDarkMode = themeMode.map { it == 2 }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // --- Gemini AI Enable/Disable State ---
    val isGeminiEnabled = MutableStateFlow(true)

    fun setGeminiEnabled(enabled: Boolean) {
        isGeminiEnabled.value = enabled
    }

    // --- AI Provider State ---
    // 0: Gemini, 1: Grok
    val aiProvider = MutableStateFlow(0)

    fun setAiProvider(provider: Int) {
        aiProvider.value = provider
    }

    // --- Sync State ---
    val isDataDirty = MutableStateFlow(false)

    // Navigation trigger from external intents (e.g. Widget)
    // Mode: "MASTER", "FINANCE", "TASKS" | Tab: Int
    private val _navigationTrigger = MutableStateFlow<Pair<String, Int>?>(null)
    val navigationTrigger: StateFlow<Pair<String, Int>?> = _navigationTrigger

    fun triggerNavigation(mode: String, tab: Int) {
        _navigationTrigger.value = Pair(mode, tab)
    }

    fun consumeNavigationTrigger() {
        _navigationTrigger.value = null
    }

    // --- Insights State ---
    private val _isGeneratingInsight = MutableStateFlow(false)
    val isGeneratingInsight: StateFlow<Boolean> = _isGeneratingInsight

    private val _lastInsight = MutableStateFlow<String?>(null)
    val lastInsight: StateFlow<String?> = _lastInsight

    fun fetchDailyInsight(userApiKey: String?, onError: (String) -> Unit) {
        if (!isGeminiEnabled.value) return
        
        _isGeneratingInsight.value = true
        viewModelScope.launch {
            try {
                val provider = aiProvider.value
                val activeKey = if (!userApiKey.isNullOrBlank()) userApiKey else {
                    if (provider == 0) com.example.BuildConfig.GEMINI_API_KEY else ""
                }
                
                if (activeKey.isBlank() || activeKey == "MY_GEMINI_API_KEY") throw Exception("API Key missing")

                val prompt = """
                    Analyze my financial data and provide a concise, actionable daily insight (3-4 bullet points). 
                    
                    Structure:
                    1. **Daily Financial Tip**: Start with one encouraging or cautionary tip for today.
                    2. **Suggestions & Warnings**: Highlight any overspending or potential savings.
                    3. **Data Analysis**: 
                       * Top spending category this month.
                       * Status of my emergency fund vs expenses.
                    
                    Data Context (All amounts in Indian Rupees - Rs.):
                    ${getFinanceContext().replace("$", "Rs. ")}
                    
                    IMPORTANT:
                    - Use 'Rs. ' or '₹' for all currency mentions. DO NOT use '$'.
                    - Use '* ' for bullet points.
                    - Use '**' for bolding important headers or numbers.
                    - Do not use '#' for headers.
                    - Keep it very readable and clean.
                """.trimIndent()

                val responseText = if (provider == 0) {
                    // Gemini logic
                    val request = com.example.data.api.GenerateContentRequest(
                        contents = listOf(com.example.data.api.Content(parts = listOf(com.example.data.api.Part(text = prompt)))),
                        generationConfig = com.example.data.api.GenerationConfig(temperature = 0.7f)
                    )
                    val response = com.example.data.api.GeminiRetrofitClient.service.generateContent(activeKey, request)
                    response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        ?: throw Exception("No response from Gemini")
                } else {
                    // Grok logic
                    val request = GrokChatRequest(
                        messages = listOf(
                            GrokMessage("system", "You are a financial advisor."),
                            GrokMessage("user", prompt)
                        )
                    )
                    val response = GrokRetrofitClient.service.generateChatCompletion("Bearer $activeKey", request)
                    response.choices?.firstOrNull()?.message?.content
                        ?: throw Exception("No response from Grok")
                }

                _lastInsight.value = responseText
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Failed to generate insight")
            } finally {
                _isGeneratingInsight.value = false
            }
        }
    }

    fun fetchDaySummary(userApiKey: String?, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        if (!isGeminiEnabled.value) {
            onError("AI is disabled in settings.")
            return
        }
        viewModelScope.launch {
            try {
                val provider = aiProvider.value
                val activeKey = if (!userApiKey.isNullOrBlank()) userApiKey else {
                    if (provider == 0) com.example.BuildConfig.GEMINI_API_KEY else ""
                }
                
                if (activeKey.isBlank() || activeKey == "MY_GEMINI_API_KEY") throw Exception("API Key missing")

                val financeContext = getFinanceContext()
                val tasks = allTasks.value.filter { it.status != "Completed" }.joinToString("\n") { 
                    "- ${it.title} (${it.workspace}) Priority: ${it.priority} Due: ${it.dueDate}" 
                }

                val prompt = """
                    Act as my Personal Life Manager 'Zenith'. Provide a concise 'Morning Briefing' summary for my day.
                    
                    Data to crunch:
                    1. **Finances**: ${financeContext.replace("$", "Rs. ")}
                    2. **Pending Tasks**:
                    $tasks
                    
                    Instructions:
                    - Be extremely concise (4-5 bullet points total).
                    - Highlight 1 critical task I should focus on.
                    - Mention my spending status for the month.
                    - Keep the tone premium, encouraging, and highly efficient.
                    - Use Indian currency symbols (₹).
                """.trimIndent()

                val responseText = if (provider == 0) {
                    val request = com.example.data.api.GenerateContentRequest(
                        contents = listOf(com.example.data.api.Content(parts = listOf(com.example.data.api.Part(text = prompt)))),
                        generationConfig = com.example.data.api.GenerationConfig(temperature = 0.7f)
                    )
                    val response = com.example.data.api.GeminiRetrofitClient.service.generateContent(activeKey, request)
                    response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        ?: throw Exception("No response from Gemini")
                } else {
                    val request = GrokChatRequest(
                        messages = listOf(
                            GrokMessage("system", "You are an AI assistant named Zenith."),
                            GrokMessage("user", prompt)
                        )
                    )
                    val response = GrokRetrofitClient.service.generateChatCompletion("Bearer $activeKey", request)
                    response.choices?.firstOrNull()?.message?.content
                        ?: throw Exception("No response from Grok")
                }
                onSuccess(responseText)
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Summary failed")
            }
        }
    }

    // --- Shared Image Uri State ---
    private val _sharedImageUri = MutableStateFlow<Uri?>(null)
    val sharedImageUri: StateFlow<Uri?> = _sharedImageUri

    fun setSharedImageUri(uri: Uri?) {
        _sharedImageUri.value = uri
    }

    fun consumeSharedImageUri() {
        _sharedImageUri.value = null
    }

    // --- Filter State ---
    val selectedMonth: MutableStateFlow<String>
    val selectedYear: MutableStateFlow<Int>
    // 0: Monthly, 1: Yearly, 2: All-Time
    val dashboardFilterMode = MutableStateFlow(0)

    init {
        val cal = Calendar.getInstance()
        // Ensure month name matches the list in DashboardTab (e.g. "July")
        val currentMonth = cal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: "July"
        val currentYear = cal.get(Calendar.YEAR)
        selectedMonth = MutableStateFlow(currentMonth)
        selectedYear = MutableStateFlow(currentYear)
        
        // Auto-load preferences on startup
        val context = com.example.FinanceApplication.instance
        val prefs = context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
        themeMode.value = prefs.getInt("theme_mode", 0)
        val lockEnabled = prefs.getBoolean("app_lock_enabled", false)
        isAppLockEnabled.value = lockEnabled
        android.util.Log.d("Zenith_Auth", "Loaded from Prefs: themeMode=${themeMode.value}, isAppLockEnabled=$lockEnabled")
        
        
    }

    // --- Raw Data Flows ---
    val allExpenses: StateFlow<List<ExpenseEntry>> = repository.allExpenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allIncomes: StateFlow<List<IncomeEntry>> = repository.allIncomes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCardPayments: StateFlow<List<CardPayment>> = repository.allCardPayments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCards: StateFlow<List<CardInfo>> = repository.allCards
        .map { com.example.data.withPrimary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.data.withPrimary(emptyList()))

    val allCategoryBudgets: StateFlow<List<CategoryBudget>> = repository.allCategoryBudgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allIncomeCategories: StateFlow<List<IncomeCategory>> = repository.allIncomeCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allInvestments: StateFlow<List<InvestmentItem>> = repository.allInvestments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTasks: StateFlow<List<com.example.data.model.Task>> = repository.allTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Freelance Metrics ---
    val freelanceTasks = allTasks.map { tasks ->
        tasks.filter { it.workspace.equals("Freelance", ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalFreelanceHours = freelanceTasks.map { tasks ->
        tasks.sumOf { it.hours }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val totalFreelanceBilled = freelanceTasks.map { tasks ->
        // Logic: Completed tasks are billed. (Hours * Hourly Rate)
        tasks.filter { it.status == "Completed" }.sumOf { it.hours * it.hourlyRate }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val totalFreelanceReceived = allIncomes.map { incomes ->
        // Logic: Received is income from "Freelance" source
        incomes.filter { it.source.equals("Freelance", ignoreCase = true) }.sumOf { it.amount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // --- Filtered Transaction Flows ---
    val filteredExpenses = combine(allExpenses, selectedMonth, selectedYear, dashboardFilterMode) { expenses, m, y, mode ->
        expenses.filter {
            when(mode) {
                0 -> it.month.equals(m, ignoreCase = true) && it.year == y
                1 -> it.year == y
                else -> true
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredIncomes = combine(allIncomes, selectedMonth, selectedYear, dashboardFilterMode) { incomes, m, y, mode ->
        incomes.filter {
            when(mode) {
                0 -> it.month.equals(m, ignoreCase = true) && it.year == y
                1 -> it.year == y
                else -> true
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedTrendPeriod = MutableStateFlow("7D")

    // --- Home Hub Trends ---
    val expenseTrend = combine(allExpenses, selectedTrendPeriod) { expenses, period ->
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val cal = java.util.Calendar.getInstance()
        val trend = mutableListOf<Pair<String, Double>>()
        
        val days = when(period) {
            "7D" -> 7
            "1M" -> 30
            "3M" -> 90
            else -> 7
        }
        
        for (i in 0 until days) {
            val dateStr = sdf.format(cal.time)
            val dayTotal = expenses.filter { it.date == dateStr }.sumOf { it.amount }
            trend.add(Pair(dateStr, dayTotal))
            cal.add(java.util.Calendar.DATE, -1)
        }
        trend.reversed()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingTasksSummary = allTasks.map { tasks ->
        tasks.filter { it.status != "Completed" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- KPI calculations ---

    val totalIncome = filteredIncomes.map { incomes ->
        incomes.sumOf { it.amount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val totalExpenses = filteredExpenses.map { expenses ->
        expenses.sumOf { it.amount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** How many calendar months have any income or expense (at least 1). Budgets are monthly, so all-time views scale by this. */
    val monthsWithData = combine(allIncomes, allExpenses) { incomes, expenses ->
        (incomes.map { it.year to it.month.lowercase() } + expenses.map { it.year to it.month.lowercase() }).toSet().size.coerceAtLeast(1)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    // Left to Budget = Total Income (for selected period) - Total Monthly Budget * months
    val leftToBudget = combine(totalIncome, allCategoryBudgets, dashboardFilterMode, monthsWithData) { income, budgets, mode, dataMonths ->
        val monthsCount = when(mode) {
            0 -> 1 // Monthly
            1 -> 12 // Yearly
            else -> dataMonths // All-time: one budget per month that has data
        }
        val totalMonthlyBudget = budgets.sumOf { it.budgetAmount }
        income - (totalMonthlyBudget * monthsCount)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // Left to Spend = Total Income - Total Expenses (for selected period)
    val leftToSpend = combine(totalIncome, totalExpenses) { income, expenses ->
        income - expenses
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // Net Cash Flow = Total money in - Total money out (for selected period)
    val overallCashFlow = combine(totalIncome, totalExpenses) { income, expenses ->
        income - expenses
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // Bank Balance = opening balance on 1 Nov 2026 + Bank income - Bank expenses - credit card bill payments,
    // counted from that date on (independent of the period filter).
    val bankBalance = combine(allIncomes, allExpenses, allCardPayments) { incomes, expenses, payments ->
        val from = com.example.data.BANK_FROM
        val incomeSum = incomes.filter { it.destination == "Bank" && it.date > from }.sumOf { it.amount }
        val expenseSum = expenses.filter { it.source == "Bank" && it.date >= from }.sumOf { it.amount }
        val cardBills = payments.filter { it.date >= from }.sumOf { it.amount }
        com.example.data.BANK_OPENING + incomeSum - expenseSum - cardBills
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // Credit Card Due = card spending since CARD_DUE_FROM (earlier dues are cleared) minus the bill payments
    // recorded on the Credit Card tab. Card spending is kept out of Bank/Cash balances.
    val creditCardSpent = allExpenses.map { expenses ->
        expenses.filter { com.example.data.isCardSource(it.source) && it.date >= com.example.data.CARD_DUE_FROM }.sumOf { it.amount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val creditCardPaid = allCardPayments.map { p -> p.sumOf { it.amount } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val creditCardDue = combine(creditCardSpent, creditCardPaid) { spent, paid -> spent - paid }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // Emergency Fund = (Saving category expenses) + (Income - Expenses), all time
    val emergencyFund = combine(allIncomes, allExpenses) { incomes, expenses ->
        val left = incomes.sumOf { it.amount } - expenses.sumOf { it.amount }
        val savingExpenses = expenses.filter { 
            it.category.equals("Saving", ignoreCase = true) || it.category.equals("Savings", ignoreCase = true) 
        }.sumOf { it.amount }
        savingExpenses + left
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // Cash in Hand = Income to Cash - Expense from Cash (ALL TIME, independent of the period filter)
    val cashBalance = combine(allIncomes, allExpenses) { incomes, expenses ->
        val incomeSum = incomes.filter { it.destination == "Cash" }.sumOf { it.amount }
        val expenseSum = expenses.filter { it.source == "Cash" }.sumOf { it.amount }
        incomeSum - expenseSum
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // --- Breakdowns ---
    data class BreakdownItem(
        val category: String,
        val budget: Double,
        val actual: Double,
        val left: Double,
        val spendPercentage: Double
    )

    val billsBreakdown = combine(allCategoryBudgets, filteredExpenses, totalIncome, dashboardFilterMode, monthsWithData) { budgets, expenses, income, mode, dataMonths ->
        val multiplier = when(mode) {
            0 -> 1.0 // Monthly
            1 -> 12.0 // Yearly
            else -> dataMonths.toDouble() // All-time
        }
        
        // 1. Get explicitly budgeted bills
        val budgetedBills = budgets.filter { !it.isVariable }
        
        // 2. Identify categories in expenses that aren't in ANY budget list
        val allBudgetedNames = budgets.map { it.category }.toSet()
        val uniqueExpenseCategories = expenses.map { it.category }.distinct()
        
        // We only care about categories that are NOT in the budget settings
        val unbudgeted = uniqueExpenseCategories.filter { it !in allBudgetedNames }

        // 3. Map budgeted items
        budgetedBills.map { b ->
            val actual = expenses.filter { it.category == b.category }.sumOf { it.amount }
            val scaledBudget = b.budgetAmount * multiplier
            val left = scaledBudget - actual
            // User formula: actual / total income * 100
            val percent = if (income > 0) (actual / income) * 100.0 else 0.0
            BreakdownItem(b.category, scaledBudget, actual, left, percent)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val variableBreakdown = combine(allCategoryBudgets, filteredExpenses, totalIncome, dashboardFilterMode, monthsWithData) { budgets, expenses, income, mode, dataMonths ->
        val multiplier = when(mode) {
            0 -> 1.0
            1 -> 12.0
            else -> dataMonths.toDouble()
        }
        
        val budgetedVariable = budgets.filter { it.isVariable }
        val allBudgetedNames = budgets.map { it.category }.toSet()
        val uniqueExpenseCategories = expenses.map { it.category }.distinct()
        
        // Items that appear in expenses but have NO budget record at all
        val unbudgetedNames = uniqueExpenseCategories.filter { it !in allBudgetedNames }

        val list = budgetedVariable.map { b ->
            val actual = expenses.filter { it.category == b.category }.sumOf { it.amount }
            val scaledBudget = b.budgetAmount * multiplier
            val left = scaledBudget - actual
            // User formula: actual / total income * 100
            val percent = if (income > 0) (actual / income) * 100.0 else 0.0
            BreakdownItem(b.category, scaledBudget, actual, left, percent)
        }.toMutableList()
        
        // Add unbudgeted ones
        unbudgetedNames.forEach { name ->
            val actual = expenses.filter { it.category == name }.sumOf { it.amount }
            val percent = if (income > 0) (actual / income) * 100.0 else 0.0
            list.add(BreakdownItem(name, 0.0, actual, -actual, percent))
        }
        
        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Bank-SMS detected transactions (waiting for confirmation) ---
    val pendingTransactions: StateFlow<List<com.example.data.model.PendingTransaction>> = repository.pendingTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun confirmPending(item: com.example.data.model.PendingTransaction, category: String?, description: String? = null) {
        viewModelScope.launch {
            com.example.data.sms.PendingActions.confirm(repository, item, category, description)
            com.example.data.sms.DetectedNotifier.cancel(com.example.FinanceApplication.instance, item.id)
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun dismissPending(item: com.example.data.model.PendingTransaction) {
        viewModelScope.launch {
            com.example.data.sms.PendingActions.dismiss(repository, item.id)
            com.example.data.sms.DetectedNotifier.cancel(com.example.FinanceApplication.instance, item.id)
        }
    }

    // --- Database Operations ---
    fun addExpense(
        date: String,
        category: String,
        amount: Double,
        description: String,
        source: String
    ) {
        viewModelScope.launch {
            // Parse month, year, time from the input date or use current
            val (m, y, t) = parseDateAndTime(date)
            val expense = ExpenseEntry(
                date = date,
                month = m,
                year = y,
                time = t,
                category = category,
                amount = amount,
                description = description,
                source = source
            )
            repository.insertExpense(expense)
            repository.removeDeletedItemRecord(expense.syncId)
            isDataDirty.value = true
            updateWidget()

            // If category is "Investment", let's update or sync the investedAmount in investments
            if (category == "Investment") {
                syncInvestment(description, amount)
            }
        }
    }

    fun updateExpense(expense: ExpenseEntry) {
        viewModelScope.launch {
            val (m, y, _) = parseDateAndTime(expense.date)
            val updated = expense.copy(month = m, year = y, updatedAt = System.currentTimeMillis())
            val old = repository.allExpenses.first().find { it.id == expense.id }
            repository.updateExpense(updated)
            // Keep the investments table in step with the edited expense
            if (old != null && old.category == "Investment") removeFromInvestment(old.description, old.amount)
            if (updated.category == "Investment") syncInvestment(updated.description, updated.amount)
            isDataDirty.value = true
            updateWidget()
        }
    }

    private fun updateWidget() {
        viewModelScope.launch {
            try {
                // Small delay to ensure Room flow has emitted the new data
                kotlinx.coroutines.delay(500)
                val context = com.example.FinanceApplication.instance
                com.example.ui.widget.ZenithWidget.refreshAll(context)
            } catch (e: Exception) {
                // Widget might not be placed
            }
        }
    }

    // Reverses syncInvestment() when an Investment expense is edited or deleted. Never goes below zero.
    private suspend fun removeFromInvestment(name: String, amount: Double) {
        val cleanName = if (name.isBlank()) "General SIP" else name
        val existing = repository.allInvestments.first().find { it.name.equals(cleanName, ignoreCase = true) } ?: return
        repository.insertInvestment(
            existing.copy(
                investedAmount = (existing.investedAmount - amount).coerceAtLeast(0.0),
                currentValue = (existing.currentValue - amount).coerceAtLeast(0.0)
            )
        )
    }

    private suspend fun syncInvestment(name: String, amount: Double) {
        // Find if this investment exists, otherwise create
        val cleanName = if (name.isBlank()) "General SIP" else name
        val existingList = repository.allInvestments.first()
        val existing = existingList.find { it.name.equals(cleanName, ignoreCase = true) }
        if (existing != null) {
            repository.insertInvestment(
                existing.copy(
                    investedAmount = existing.investedAmount + amount,
                    currentValue = existing.currentValue + amount // assume same growth initially
                )
            )
        } else {
            repository.insertInvestment(
                InvestmentItem(
                    name = cleanName,
                    investedAmount = amount,
                    currentValue = amount
                )
            )
        }
    }

    fun addCardPayment(date: String, amount: Double, note: String, source: String = "Credit Card") {
        if (amount <= 0) return
        viewModelScope.launch {
            val (m, y, t) = parseDateAndTime(date)
            repository.insertCardPayment(CardPayment(date = date, month = m, year = y, time = t, amount = amount, note = note.ifBlank { "Credit card bill payment" }, source = source))
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun saveCard(card: CardInfo) {
        viewModelScope.launch {
            repository.saveCard(card.copy(updatedAt = System.currentTimeMillis()))
            isDataDirty.value = true
        }
    }

    fun deleteCard(card: CardInfo) {
        if (card.source == "Credit Card") return // the first card stays
        viewModelScope.launch {
            repository.deleteCardById(card.id)
            isDataDirty.value = true
        }
    }

    fun deleteCardPayment(payment: CardPayment) {
        viewModelScope.launch {
            repository.deleteCardPaymentById(payment.id)
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun deleteExpense(expense: ExpenseEntry) {
        viewModelScope.launch {
            repository.deleteExpenseById(expense.id)
            repository.recordDeletedItem(expense.syncId, "expense")
            if (expense.category == "Investment") removeFromInvestment(expense.description, expense.amount)
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun addIncome(
        date: String,
        source: String,
        destination: String,
        amount: Double,
        description: String
    ) {
        viewModelScope.launch {
            val (m, y, t) = parseDateAndTime(date)
            val income = IncomeEntry(
                date = date,
                month = m,
                year = y,
                time = t,
                source = source,
                destination = destination,
                amount = amount,
                description = description
            )
            repository.insertIncome(income)
            repository.removeDeletedItemRecord(income.syncId)
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun updateIncome(income: IncomeEntry) {
        viewModelScope.launch {
            val (m, y, _) = parseDateAndTime(income.date)
            val updated = income.copy(month = m, year = y, updatedAt = System.currentTimeMillis())
            repository.updateIncome(updated)
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun deleteIncome(income: IncomeEntry) {
        viewModelScope.launch {
            repository.deleteIncomeById(income.id)
            repository.recordDeletedItem(income.syncId, "income")
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun updateBudget(category: String, budgetAmount: Double, isVariable: Boolean) {
        viewModelScope.launch {
            repository.insertCategoryBudget(
                CategoryBudget(category, budgetAmount, isVariable)
            )
            repository.removeDeletedItemRecord(category)
            isDataDirty.value = true
        }
    }

    fun renameCategoryBudget(oldCategory: String, newCategory: String, budgetAmount: Double, isVariable: Boolean) {
        viewModelScope.launch {
            if (oldCategory != newCategory) {
                repository.insertCategoryBudget(
                    CategoryBudget(newCategory, budgetAmount, isVariable)
                )
                repository.removeDeletedItemRecord(newCategory)
                repository.updateExpenseCategoryNames(oldCategory, newCategory)
                repository.deleteCategoryBudgetByName(oldCategory)
                repository.recordDeletedItem(oldCategory, "budget")
            } else {
                repository.insertCategoryBudget(
                    CategoryBudget(newCategory, budgetAmount, isVariable)
                )
                repository.removeDeletedItemRecord(newCategory)
            }
            isDataDirty.value = true
        }
    }

    fun deleteCategoryBudget(category: String) {
        viewModelScope.launch {
            repository.deleteCategoryBudgetByName(category)
            repository.recordDeletedItem(category, "budget")
            isDataDirty.value = true
        }
    }

    fun addIncomeCategory(name: String) {
        viewModelScope.launch {
            if (name.isNotBlank()) {
                val trimmed = name.trim()
                repository.insertIncomeCategory(IncomeCategory(trimmed))
                repository.removeDeletedItemRecord(trimmed)
                isDataDirty.value = true
            }
        }
    }

    fun deleteIncomeCategory(name: String) {
        viewModelScope.launch {
            repository.deleteIncomeCategoryByName(name)
            repository.recordDeletedItem(name, "income_category")
            isDataDirty.value = true
        }
    }

    fun addInvestment(name: String, invested: Double, current: Double) {
        viewModelScope.launch {
            val trimmed = name.trim()
            repository.insertInvestment(
                InvestmentItem(trimmed, invested, current)
            )
            repository.removeDeletedItemRecord(trimmed)
            isDataDirty.value = true
        }
    }

    fun deleteInvestment(name: String) {
        viewModelScope.launch {
            repository.deleteInvestmentByName(name)
            repository.recordDeletedItem(name, "investment")
            isDataDirty.value = true
        }
    }

    // --- Task Operations ---
    fun addTask(
        title: String, 
        projectName: String,
        description: String, 
        dueDate: String, 
        priority: Int, 
        workspace: String,
        hours: Double = 0.0,
        rate: Double = 500.0,
        status: String = "Pending",
        dueTime: String = ""
    ) {
        viewModelScope.launch {
            val task = com.example.data.model.Task(
                title = title,
                projectName = projectName,
                description = description,
                dueDate = dueDate,
                dueTime = if (dueDate.isBlank()) "" else dueTime,
                priority = priority,
                workspace = workspace,
                hours = hours,
                hourlyRate = rate,
                status = status
            )
            repository.insertTask(task)
            repository.removeDeletedItemRecord(task.syncId)
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun updateTaskStatus(task: com.example.data.model.Task, newStatus: String) {
        viewModelScope.launch {
            repository.updateTask(task.copy(status = newStatus, updatedAt = System.currentTimeMillis()))
            isDataDirty.value = true
            updateWidget()
        }
    }

    fun updateTask(
        task: com.example.data.model.Task,
        title: String,
        projectName: String,
        description: String,
        hours: Double,
        rate: Double,
        dueDate: String = task.dueDate,   // the defaults keep the existing due date when only hours are logged
        dueTime: String = task.dueTime
    ) {
        viewModelScope.launch {
            repository.updateTask(task.copy(
                title = title,
                projectName = projectName,
                description = description,
                dueDate = dueDate,
                dueTime = if (dueDate.isBlank()) "" else dueTime,
                hours = hours,
                hourlyRate = rate,
                updatedAt = System.currentTimeMillis()
            ))
            isDataDirty.value = true
            updateWidget()
        }
    }


    fun receiveFreelancePayment(amount: Double, description: String, date: String) {
        viewModelScope.launch {
            addIncome(
                date = date,
                source = "Freelance",
                destination = "Bank",
                amount = amount,
                description = description
            )
            isDataDirty.value = true
        }
    }
    
    fun updateFreelancePayment(income: IncomeEntry, amount: Double, description: String) {
        viewModelScope.launch {
            repository.updateIncome(income.copy(
                amount = amount,
                description = description,
                updatedAt = System.currentTimeMillis()
            ))
            isDataDirty.value = true
        }
    }

    fun deleteFreelancePayment(income: IncomeEntry) {
        viewModelScope.launch {
            repository.deleteIncomeById(income.id)
            repository.recordDeletedItem(income.syncId, "income")
            isDataDirty.value = true
        }
    }

    fun deleteTask(task: com.example.data.model.Task) {
        viewModelScope.launch {
            repository.deleteTaskById(task.id)
            repository.recordDeletedItem(task.syncId, "task")
            isDataDirty.value = true
            updateWidget()
        }
    }

    // --- CSV Export / Import Operations ---

    private fun escapeCsvField(field: String): String {
        val clean = field.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains("\n") || clean.contains("\r")) {
            "\"$clean\""
        } else {
            clean
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        var currentField = java.lang.StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    currentField.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == ',' && !inQuotes) {
                result.add(currentField.toString())
                currentField = java.lang.StringBuilder()
            } else {
                currentField.append(c)
            }
            i++
        }
        result.add(currentField.toString())
        return result
    }

    /**
     * Parses a date in any of the supported formats into "yyyy-MM-dd", or null if it can't be read.
     * Day-first formats are tried before month-first, since this app is used with Indian dates.
     */
    private fun normalizeDateOrNull(dateStr: String): String? {
        val input = dateStr.trim()
        if (input.isEmpty()) return null
        val formats = listOf(
            "yyyy-MM-dd", "dd-MM-yyyy", "dd/MM/yyyy", "yyyy/MM/dd",
            "d/M/yyyy", "d-M-yyyy", "dd/MM/yy", "dd-MM-yy", "MM/dd/yyyy"
        )
        for (format in formats) {
            try {
                val sdf = SimpleDateFormat(format, Locale.US)
                sdf.isLenient = false
                val parsedDate = sdf.parse(input) ?: continue
                val cal = Calendar.getInstance().apply { time = parsedDate }
                if (cal.get(Calendar.YEAR) < 1990) continue // e.g. "05/06/25" read as year 25 by a 4-digit pattern
                return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parsedDate)
            } catch (e: Exception) {
                // try next format
            }
        }
        return null
    }

    // Used where a date is optional (e.g. AI scans): falls back to today.
    private fun normalizeDateToYyyyMmDd(dateStr: String): String =
        normalizeDateOrNull(dateStr) ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())

    // Accepts "14:35", "2:35 PM" or "02:35 pm" and returns 24-hour "HH:mm"; null if unreadable.
    private fun normalizeTimeOrNull(raw: String): String? {
        val m = Regex("""^(\d{1,2}):(\d{2})\s*([AaPp][Mm])?$""").find(raw.trim()) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        val ap = m.groupValues[3].lowercase()
        if (min > 59 || h > 23) return null
        if (ap == "pm" && h < 12) h += 12
        if (ap == "am" && h == 12) h = 0
        return String.format(Locale.US, "%02d:%02d", h, min)
    }

    /** Parses a whole CSV document: handles quoted fields, escaped quotes and newlines inside quotes. */
    private fun parseCsv(text: String): List<List<String>> {
        val src = text.removePrefix("﻿")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = java.lang.StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < src.length) {
            val c = src[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < src.length && src[i + 1] == '"') { field.append('"'); i++ } else inQuotes = false
                } else field.append(c)
            } else if (c == '"') {
                inQuotes = true
            } else if (c == ',') {
                row.add(field.toString()); field.setLength(0)
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < src.length && src[i + 1] == '\n') i++
                row.add(field.toString()); field.setLength(0)
                rows.add(row); row = mutableListOf()
            } else field.append(c)
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    fun getTransactionsCsvString(): String {
        val builder = java.lang.StringBuilder()
        builder.append("Type,Date,Month,Year,Time,Amount,CategoryOrSource,Account,Description\n")
        // toPlainString avoids scientific notation such as "1.0E7" for large amounts
        fun plain(d: Double) = java.math.BigDecimal.valueOf(d).toPlainString()

        allIncomes.value.forEach { income ->
            val row = listOf(
                "Income", income.date, income.month, income.year.toString(), income.time,
                plain(income.amount), income.source, income.destination, income.description
            ).joinToString(",") { escapeCsvField(it) }
            builder.append(row).append("\n")
        }

        allExpenses.value.forEach { expense ->
            val row = listOf(
                "Expense", expense.date, expense.month, expense.year.toString(), expense.time,
                plain(expense.amount), expense.category, expense.source, expense.description
            ).joinToString(",") { escapeCsvField(it) }
            builder.append(row).append("\n")
        }

        return builder.toString()
    }

    fun getCsvHeaders(context: Context, uri: Uri): List<String> {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val reader = BufferedReader(InputStreamReader(inputStream))
                val headerLine = reader.readLine()
                if (headerLine != null) {
                    parseCsvLine(headerLine.removePrefix("﻿")).map { it.trim() }.filter { it.isNotEmpty() }
                } else {
                    emptyList()
                }
            } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Imports parsed CSV rows. Returns (incomes, expenses, skipped).
     * Re-importing the same file is safe: the sync id is derived from the row content plus its
     * occurrence number, so identical purchases on one day are kept and repeated imports replace
     * the same rows instead of adding duplicates (syncId is a unique index).
     */
    private suspend fun importRows(
        rows: List<List<String>>,
        fieldIndices: Map<String, Int>,
        defaultType: String
    ): Triple<Int, Int, Int> {
        var incomesImported = 0
        var expensesImported = 0
        var skipped = 0
        val occurrences = HashMap<String, Int>()
        val existingExpenseIds = repository.allExpenses.first().map { it.syncId }.toHashSet()

        for (parts in rows) {
            fun value(field: String): String? {
                val index = fieldIndices[field]
                return if (index != null && index < parts.size) parts[index].trim() else null
            }

            val type = value("Type")?.takeIf { it.isNotBlank() } ?: defaultType
            val date = normalizeDateOrNull(value("Date") ?: "")
            val amount = value("Amount")?.replace(Regex("[^0-9.\\-]"), "")?.toDoubleOrNull()
            val isIncome = type.equals("Income", ignoreCase = true)
            val isExpense = type.equals("Expense", ignoreCase = true)
            if (date == null || amount == null || amount <= 0.0 || (!isIncome && !isExpense)) {
                skipped++
                continue
            }

            val categoryOrSource = value("CategoryOrSource")?.takeIf { it.isNotBlank() } ?: "Others"
            val account = value("Account")?.takeIf { it.isNotBlank() } ?: "Cash"
            val description = value("Description") ?: ""
            // Month/year always come from the date itself so they match the dashboard filter
            val (month, year, nowTime) = parseDateAndTime(date)
            val time = value("Time")?.let { normalizeTimeOrNull(it) } ?: nowTime

            val key = "${type.lowercase()}_${date}_${amount}_${categoryOrSource}_${description}_${account}".replace(" ", "_")
            val n = (occurrences[key] ?: 0) + 1
            occurrences[key] = n
            val syncId = java.util.UUID.nameUUIDFromBytes("${key}_$n".toByteArray()).toString()

            if (isIncome) {
                repository.insertIncome(
                    IncomeEntry(
                        date = date, month = month, year = year, time = time,
                        source = categoryOrSource, destination = account,
                        amount = amount, description = description, syncId = syncId
                    )
                )
                incomesImported++
            } else {
                repository.insertExpense(
                    ExpenseEntry(
                        date = date, month = month, year = year, time = time,
                        category = categoryOrSource, amount = amount,
                        description = description, source = account, syncId = syncId
                    )
                )
                if (categoryOrSource.equals("Investment", ignoreCase = true) && syncId !in existingExpenseIds) {
                    syncInvestment(description, amount)
                }
                expensesImported++
            }
        }
        return Triple(incomesImported, expensesImported, skipped)
    }

    private fun finishImport(
        result: Triple<Int, Int, Int>,
        onSuccess: (incomesCount: Int, expensesCount: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        val (incomes, expenses, skipped) = result
        if (incomes + expenses == 0 && skipped > 0) {
            onError("No rows could be imported ($skipped skipped: check the date, amount and type columns).")
            return
        }
        isDataDirty.value = true
        updateWidget()
        onSuccess(incomes, expenses)
    }

    fun importCsvWithMapping(
        context: Context,
        uri: Uri,
        mapping: Map<String, String>, // App Field -> CSV Header Name
        defaultType: String, // "Expense" or "Income" if Type is not mapped
        onSuccess: (incomesCount: Int, expensesCount: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                // File reading, parsing and database writes run off the main thread
                val result = withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                        ?: throw Exception("Could not open the selected file")
                    val rows = parseCsv(text)
                    if (rows.isEmpty()) throw Exception("Empty CSV file")
                    val headers = rows.first().map { it.trim() }
                    val fieldIndices = mapping.mapValues { (_, headerName) -> headers.indexOf(headerName) }
                        .filterValues { it != -1 }
                    importRows(rows.drop(1), fieldIndices, defaultType)
                }
                finishImport(result, onSuccess, onError)
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Unknown error occurred during import")
            }
        }
    }

    fun importCsv(
        context: Context,
        uri: Uri,
        onSuccess: (incomesCount: Int, expensesCount: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                        ?: throw Exception("Could not open the selected file")
                    val rows = parseCsv(text)
                    if (rows.isEmpty()) throw Exception("Empty CSV file")
                    // Fixed layout produced by getTransactionsCsvString()
                    val positional = mapOf(
                        "Type" to 0, "Date" to 1, "Time" to 4, "Amount" to 5,
                        "CategoryOrSource" to 6, "Account" to 7, "Description" to 8
                    )
                    importRows(rows.drop(1).filter { it.size >= 9 }, positional, "Expense")
                }
                finishImport(result, onSuccess, onError)
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Unknown error occurred during import")
            }
        }
    }

    // Helper to parse "YYYY-MM-DD" into Month (e.g. "July"), Year (e.g. 2026), and Current Time
    private fun parseDateAndTime(dateStr: String): Triple<String, Int, String> {
        val cleanDate = dateStr.trim()
        val parts = cleanDate.split("-", "/")
        var mName = ""
        var yVal = 0

        if (parts.size == 3 && parts[0].length == 4) {
            yVal = parts[0].toIntOrNull() ?: 2026
            val mNum = parts[1].toIntOrNull() ?: 1
            val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
            mName = months.getOrElse((mNum - 1).coerceIn(0, 11)) { "July" }
        }

        if (mName.isBlank() || yVal == 0) {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdfDate.timeZone = TimeZone.getTimeZone("UTC")
            try {
                val date = sdfDate.parse(cleanDate)
                if (date != null) cal.time = date
            } catch (e: Exception) { }
            mName = cal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US) ?: "July"
            yVal = cal.get(Calendar.YEAR)
        }

        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val sdfTime = SimpleDateFormat("HH:mm", Locale.US)
        sdfTime.timeZone = ist
        val timeStr = sdfTime.format(Calendar.getInstance(ist).time)

        return Triple(mName, yVal, timeStr)
    }


    private fun getCompressedBase64FromUri(context: Context, uri: Uri): Pair<String, String>? {
        return try {
            val mimeType = "image/jpeg"
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
                if (bitmap != null) {
                    val outputStream = java.io.ByteArrayOutputStream()
                    val maxDimension = 1024
                    val width = bitmap.width
                    val height = bitmap.height
                    val scaledBitmap = if (width > maxDimension || height > maxDimension) {
                        val ratio = width.toFloat() / height.toFloat()
                        val (newWidth, newHeight) = if (ratio > 1) {
                            Pair(maxDimension, (maxDimension / ratio).toInt())
                        } else {
                            Pair((maxDimension * ratio).toInt(), maxDimension)
                        }
                        android.graphics.Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
                    } else {
                        bitmap
                    }
                    scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, outputStream)
                    val base64 = android.util.Base64.encodeToString(outputStream.toByteArray(), android.util.Base64.NO_WRAP)
                    Pair(mimeType, base64)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    fun analyzeTransactionImage(
        context: Context,
        uri: Uri,
        useAi: Boolean = false,
        userApiKey: String? = null,
        onSuccess: (com.example.data.api.TransactionAnalysisResult) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            if (useAi) {
                // AI Logic (Gemini)
                try {
                    val apiKey = if (!userApiKey.isNullOrBlank()) userApiKey else com.example.BuildConfig.GEMINI_API_KEY
                    if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") throw Exception("Gemini API key missing")

                    val imagePair = withContext(Dispatchers.IO) { getCompressedBase64FromUri(context, uri) } ?: throw Exception("Failed to load image.")
                    val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    val currentDateStr = sdfDate.format(Calendar.getInstance().time)

                    val prompt = """
                        Analyze this transaction screenshot/receipt. Output JSON with:
                        - type: "Expense" or "Income"
                        - amount: double
                        - categoryOrSource: String
                        - account: "Bank", "Emergency Fund", "Cash"
                        - description: String
                        - date: YYYY-MM-DD (default: $currentDateStr)
                        - time: HH:MM format
                        - explanation: 1-sentence reason.
                        
                        Return raw JSON only.
                    """.trimIndent()

                    val request = com.example.data.api.GenerateContentRequest(
                        contents = listOf(
                            com.example.data.api.Content(
                                parts = listOf(
                                    com.example.data.api.Part(text = prompt),
                                    com.example.data.api.Part(
                                        inlineData = com.example.data.api.InlineData(mimeType = imagePair.first, data = imagePair.second)
                                    )
                                )
                            )
                        ),
                        generationConfig = com.example.data.api.GenerationConfig(responseMimeType = "application/json", temperature = 0.2f)
                    )

                    val response = com.example.data.api.GeminiRetrofitClient.service.generateContent(apiKey, request)
                    val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: throw Exception("No AI response")
                    val parsedResult = com.example.data.api.GeminiRetrofitClient.transactionAdapter.fromJson(responseText) ?: throw Exception("JSON parse failed")
                    onSuccess(parsedResult)
                } catch (e: Exception) {
                    onError("AI Analysis Failed: ${e.localizedMessage}")
                }
            } else {
                // Local Logic
                try {
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    val image = InputImage.fromFilePath(context, uri)
                    
                    recognizer.process(image)
                        .addOnSuccessListener { visionText ->
                            val fullText = visionText.text
                            if (fullText.isBlank()) {
                                onError("No text found. Try AI Scan if the text is hard to read.")
                                return@addOnSuccessListener
                            }
                            
                            val parsed = com.example.data.LocalParserEngine.parseMessage(fullText)
                            when (parsed) {
                                is com.example.data.ParserResult.Success -> {
                                    val tr = parsed.transaction
                                    onSuccess(
                                        com.example.data.api.TransactionAnalysisResult(
                                            type = tr.type, amount = tr.amount, categoryOrSource = "Others", 
                                            account = tr.account, description = tr.merchant, date = tr.date,
                                            time = "", explanation = "Locally recognized (Private)."
                                        )
                                    )
                                }
                                is com.example.data.ParserResult.Failure -> onError(parsed.reason + " Try AI Scan for better results.")
                            }
                        }
                        .addOnFailureListener { e -> onError("Local processing failed: ${e.localizedMessage}") }
                } catch (e: Exception) {
                    onError("Failed to load image locally.")
                }
            }
        }
    }

    fun insertAnalyzedTransaction(
        result: com.example.data.api.TransactionAnalysisResult,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val date = normalizeDateToYyyyMmDd(result.date)
            val (parsedMonth, parsedYear, defaultTime) = parseDateAndTime(date)
            val finalTime = result.time.ifBlank { defaultTime }

            if (result.type.equals("Income", ignoreCase = true)) {
                val income = IncomeEntry(
                    date = date,
                    month = parsedMonth,
                    year = parsedYear,
                    time = finalTime,
                    source = result.categoryOrSource.ifBlank { "Others" },
                    destination = result.account.ifBlank { "Bank" },
                    amount = result.amount,
                    description = result.description
                )
                repository.insertIncome(income)
                isDataDirty.value = true
                updateWidget()
            } else {
                val expense = ExpenseEntry(
                    date = date,
                    month = parsedMonth,
                    year = parsedYear,
                    time = finalTime,
                    category = result.categoryOrSource.ifBlank { "Others" },
                    amount = result.amount,
                    description = result.description,
                    source = result.account.ifBlank { "Bank" }
                )
                repository.insertExpense(expense)
                isDataDirty.value = true
                updateWidget()
                if (result.categoryOrSource.equals("Investment", ignoreCase = true)) {
                    syncInvestment(result.description, result.amount)
                }
            }
            onSuccess()
        }
    }

    // --- Firebase Sync ---
    val currentUser = com.example.data.firebase.FirebaseService.currentUserState
    val isSyncing = MutableStateFlow(false)

    /** Live sync status for the top-bar pill: OFF / CONNECTING / LIVE / OFFLINE. */
    val liveStatus = com.example.data.sync.LiveSync.status
    /** Changes saved on this phone that the server hasn't confirmed yet. */
    val pendingWrites = com.example.data.sync.CloudWriter.pending

    /**
     * Sync is live now: changes are sent the moment they're made and cloud changes stream in while the app
     * is open (see data/sync/LiveSync.kt). This only (re)connects — and, the first time on a phone, moves the
     * account from the old batch sync onto live sync.
     */
    fun syncWithFirebase(onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (isSyncing.value) return
        if (com.example.data.sync.SyncPause.isPaused) {
            onError("Cloud sync is paused — resume it in Profile.")
            return
        }
        val user = currentUser.value
        if (user == null) {
            onError("Please log in to sync data with the cloud.")
            return
        }
        viewModelScope.launch {
            isSyncing.value = true
            try {
                val live = com.example.data.sync.LiveSync
                if (!live.isMigrated(user.uid)) {
                    android.util.Log.d("ZenithSync", "migrating account to live sync")
                    val legacy = repository.getDeletedItems().map { it.syncId to it.type }
                    live.migrate(user.uid, legacy)
                    repository.clearDeletedItems()
                }
                live.restart(user.uid)
                isDataDirty.value = false
                updateWidget()
                onSuccess()
            } catch (e: Exception) {
                android.util.Log.w("ZenithSync", "connect failed", e)
                onError(e.localizedMessage ?: "Couldn't reach the cloud — your changes are saved and will upload automatically.")
            } finally {
                isSyncing.value = false
            }
        }
    }

    /** Start/stop listening with the app's visibility (Android blocks background network anyway). */
    fun startLiveSync() {
        com.example.data.sync.SyncPause.checkExpiry()
        if (com.example.data.sync.SyncPause.isPaused) return
        val user = currentUser.value ?: return
        val live = com.example.data.sync.LiveSync
        if (live.isMigrated(user.uid)) live.start(user.uid) else syncWithFirebase({}, {})
    }
    fun stopLiveSync() = com.example.data.sync.LiveSync.stop()

    /** Pause/resume all cloud traffic (Profile → Cloud database). */
    val syncPausedUntil = com.example.data.sync.SyncPause.pausedUntil
    fun pauseSync(untilMs: Long) = com.example.data.sync.SyncPause.pause(untilMs)
    fun resumeSync() {
        com.example.data.sync.SyncPause.resume()
        startLiveSync()
    }

    fun cleanupDuplicates(onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            var totalDeleted = 0
            
            // 1. Cleanup Expenses
            val expenses = repository.allExpenses.first()
            val expenseGroups = expenses.groupBy { 
                "${it.date}_${it.amount}_${it.category}_${it.description}_${it.source}"
            }
            expenseGroups.forEach { (_, group) ->
                if (group.size > 1) {
                    // Keep the first one, delete others
                    group.drop(1).forEach { duplicate ->
                        repository.deleteExpenseById(duplicate.id)
                        repository.recordDeletedItem(duplicate.syncId, "expense")
                        totalDeleted++
                    }
                }
            }

            // 2. Cleanup Incomes
            val incomes = repository.allIncomes.first()
            val incomeGroups = incomes.groupBy { 
                "${it.date}_${it.amount}_${it.source}_${it.description}_${it.destination}"
            }
            incomeGroups.forEach { (_, group) ->
                if (group.size > 1) {
                    group.drop(1).forEach { duplicate ->
                        repository.deleteIncomeById(duplicate.id)
                        repository.recordDeletedItem(duplicate.syncId, "income")
                        totalDeleted++
                    }
                }
            }
            
            if (totalDeleted > 0) {
                isDataDirty.value = true
                updateWidget()
            }
            onComplete(totalDeleted)
        }
    }

    fun signOutAndClearData() {
        viewModelScope.launch {
            // Local data is wiped, so forget the live-sync cursors too: the next sign-in downloads everything again.
            currentUser.value?.uid?.let { com.example.data.sync.LiveSync.forget(it) }
            com.example.data.sync.LiveSync.stop()
            com.example.data.firebase.FirebaseService.auth?.signOut()
            repository.clearAllData()
            isDataDirty.value = false
        }
    }

    // --- Chat State ---
    data class ChatMessage(
        val role: String, // "user" or "model"
        val text: String,
        val timestamp: Long = System.currentTimeMillis()
    )

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages

    private val _chatLoading = MutableStateFlow(false)
    val chatLoading: StateFlow<Boolean> = _chatLoading

    fun clearChat() {
        _chatMessages.value = emptyList()
    }

    fun getFinanceContext(): String {
        val bank = bankBalance.value
        val emergency = emergencyFund.value
        val cash = cashBalance.value
        val flow = overallCashFlow.value
        val totalIncVal = totalIncome.value
        val totalExpVal = totalExpenses.value
        val leftToBud = leftToBudget.value
        val leftToSpnd = leftToSpend.value

        val expenses = allExpenses.value.take(20).joinToString("\n") { 
            "- ${it.date} (${it.month}): ${it.category} - Rs. ${it.amount} from ${it.source} (${it.description})"
        }
        val incomes = allIncomes.value.take(20).joinToString("\n") { 
            "- ${it.date} (${it.month}): ${it.source} - Rs. ${it.amount} to ${it.destination} (${it.description})"
        }
        val budgets = allCategoryBudgets.value.joinToString("\n") { 
            "- ${it.category}: Rs. ${it.budgetAmount} (${if (it.isVariable) "Variable" else "Fixed"})"
        }
        val investments = allInvestments.value.joinToString("\n") { 
            "- ${it.name}: Rs. ${it.currentValue} (Invested: Rs. ${it.investedAmount})"
        }

        return """
            User's current financial context:
            - Bank Account Balance (all time): Rs. $bank
            - Emergency Fund: Rs. $emergency
            - Cash Balance (all time): Rs. $cash
                - Credit Card Due (all-time card spending): Rs. ${creditCardDue.value}
            - Total Income (Selected Month): Rs. $totalIncVal
            - Total Expenses (Selected Month): Rs. $totalExpVal
            - Overall Cash Flow (Selected Month): Rs. $flow
            - Left to Budget: Rs. $leftToBud
            - Left to Spend: Rs. $leftToSpnd

            Budgets:
            $budgets

            Investments:
            $investments

            Recent Income Entries (up to 20):
            $incomes

            Recent Expense Entries (up to 20):
            $expenses
        """.trimIndent()
    }

    fun sendChatMessage(
        userMessage: String,
        userApiKey: String?,
        onError: (String) -> Unit
    ) {
        if (userMessage.isBlank()) return
        if (!isGeminiEnabled.value) {
            onError("AI is currently disabled in Settings.")
            return
        }

        val currentList = _chatMessages.value.toMutableList()
        currentList.add(ChatMessage("user", userMessage))
        
        // Add an empty model response that we will populate
        val modelPlaceholder = ChatMessage("model", "")
        currentList.add(modelPlaceholder)
        _chatMessages.value = currentList

        _chatLoading.value = true

        viewModelScope.launch {
            try {
                val provider = aiProvider.value
                val activeKey = if (!userApiKey.isNullOrBlank()) userApiKey else {
                    if (provider == 0) com.example.BuildConfig.GEMINI_API_KEY else ""
                }

                if (activeKey.isBlank() || activeKey == "MY_GEMINI_API_KEY") {
                    throw Exception("No API key available. Please configure your API key.")
                }

                val systemInstructionText = """
                    You are a personalized, friendly, and expert financial advisor chatbot for a user in India. You help the user manage their budget, analyze their expenses/incomes, give advice on saving and investments, and answer questions about their personal finance data.
                    
                    Rules for formatting:
                    - Use 'Rs. ' or '₹' for all currency mentions. DO NOT use '$'.
                    - Use Indian Standard Time (IST) for time mentions if applicable.
                    - Keep answers concise, actionable, and visually appealing.
                    - Use '* ' for bullet points.
                    - Use '**' for bolding important words or numbers.
                    - Do not use '#' for headers.
                    - Make the layout very clean and readable.
                    
                    ${getFinanceContext().replace("$", "Rs. ")}
                """.trimIndent()

                val responseText = if (provider == 0) {
                    // Gemini logic
                    val contentsList = _chatMessages.value.dropLast(1).map { msg ->
                        com.example.data.api.Content(
                            parts = listOf(com.example.data.api.Part(text = msg.text)),
                            role = if (msg.role == "user") "user" else "model"
                        )
                    }

                    val request = com.example.data.api.GenerateContentRequest(
                        contents = contentsList,
                        generationConfig = com.example.data.api.GenerationConfig(temperature = 0.5f),
                        systemInstruction = com.example.data.api.Content(
                            parts = listOf(com.example.data.api.Part(text = systemInstructionText))
                        )
                    )

                    val response = com.example.data.api.GeminiRetrofitClient.service.generateContent(activeKey, request)
                    response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        ?: throw Exception("No response received from Gemini API.")
                } else {
                    // Grok logic
                    val messages = mutableListOf<GrokMessage>()
                    messages.add(GrokMessage("system", systemInstructionText))
                    
                    _chatMessages.value.dropLast(1).forEach { msg ->
                        messages.add(GrokMessage(if (msg.role == "user") "user" else "assistant", msg.text))
                    }

                    val request = GrokChatRequest(
                        messages = messages,
                        temperature = 0.5f
                    )

                    val response = GrokRetrofitClient.service.generateChatCompletion("Bearer $activeKey", request)
                    response.choices?.firstOrNull()?.message?.content
                        ?: throw Exception("No response received from Grok API.")
                }

                // Update the last placeholder message in-place
                val updatedList = _chatMessages.value.toMutableList()
                if (updatedList.isNotEmpty() && updatedList.last().role == "model") {
                    updatedList[updatedList.lastIndex] = updatedList.last().copy(text = responseText)
                    _chatMessages.value = updatedList
                }
            } catch (e: Exception) {
                // If failed, roll back the empty placeholder and alert user
                val updatedList = _chatMessages.value.toMutableList()
                if (updatedList.isNotEmpty() && updatedList.last().role == "model" && updatedList.last().text.isEmpty()) {
                    updatedList.removeAt(updatedList.lastIndex)
                    _chatMessages.value = updatedList
                }
                onError(e.localizedMessage ?: "Unknown error occurred")
            } finally {
                _chatLoading.value = false
            }
        }
    }

    // --- Deep Work Timer State ---
    private val _timerSeconds = MutableStateFlow(0L)
    val timerSeconds: StateFlow<Long> = _timerSeconds

    private val _isTimerRunning = MutableStateFlow(false)
    val isTimerRunning: StateFlow<Boolean> = _isTimerRunning

    private var timerJob: kotlinx.coroutines.Job? = null

    fun startTimer(minutes: Int) {
        stopTimer()
        _timerSeconds.value = minutes * 60L
        _isTimerRunning.value = true
        timerJob = viewModelScope.launch {
            while (_timerSeconds.value > 0) {
                kotlinx.coroutines.delay(1000)
                _timerSeconds.value -= 1
            }
            _isTimerRunning.value = false
        }
    }

    fun stopTimer() {
        timerJob?.cancel()
        _isTimerRunning.value = false
    }

    fun resetTimer() {
        stopTimer()
        _timerSeconds.value = 0
    }
}

class FinanceViewModelFactory(
    private val application: android.app.Application,
    private val repository: com.example.data.repository.FinanceRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(FinanceViewModel::class.java) -> {
                @Suppress("UNCHECKED_CAST")
                FinanceViewModel(repository) as T
            }
            modelClass.isAssignableFrom(SavingsViewModel::class.java) -> {
                @Suppress("UNCHECKED_CAST")
                SavingsViewModel(repository) as T
            }
            modelClass.isAssignableFrom(com.example.presentation.calendar.viewmodel.CalendarViewModel::class.java) -> {
                val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                val googleApi = com.example.data.calendar.remote.GoogleCalendarApi(application)
                val calendarRepo = com.example.data.calendar.repository.CalendarRepositoryImpl(firestore, googleApi)
                
                @Suppress("UNCHECKED_CAST")
                com.example.presentation.calendar.viewmodel.CalendarViewModel(
                    getConnectedAccountsUseCase = com.example.domain.calendar.usecase.GetConnectedAccountsUseCase(calendarRepo),
                    addAccountUseCase = com.example.domain.calendar.usecase.AddAccountUseCase(calendarRepo),
                    removeAccountUseCase = com.example.domain.calendar.usecase.RemoveAccountUseCase(calendarRepo),
                    fetchRemoteCalendarsUseCase = com.example.domain.calendar.usecase.FetchRemoteCalendarsUseCase(calendarRepo),
                    getSelectedCalendarsUseCase = com.example.domain.calendar.usecase.GetSelectedCalendarsUseCase(calendarRepo),
                    toggleCalendarSelectionUseCase = com.example.domain.calendar.usecase.ToggleCalendarSelectionUseCase(calendarRepo),
                    fetchEventsUseCase = com.example.domain.calendar.usecase.FetchEventsUseCase(calendarRepo)
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
