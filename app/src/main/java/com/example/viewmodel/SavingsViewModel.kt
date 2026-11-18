package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeEntry
import com.example.data.model.SavingsGoal
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Savings goals, preferences and the two automatic jobs (payday auto-save and Save More Tomorrow).
 * A save is just an expense (category "Savings"), so the totals come from the normal expense list.
 */
class SavingsViewModel(private val repository: FinanceRepository) : ViewModel() {

    val goals: StateFlow<List<SavingsGoal>> = repository.allSavingsGoals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val prefs: StateFlow<SavingsPrefs> = repository.savingsSettings.map { it?.toPrefs() ?: SavingsPrefs() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SavingsPrefs())

    private var ranAuto = ""
    private var ranSmt = ""
    private val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    init {
        // Runs for as long as the app is open, so payday saving happens even if the Savings tab is never opened.
        viewModelScope.launch {
            combine(repository.allIncomes, repository.savingsSettings, repository.allSavingsGoals) { incomes, row, goals -> Triple(incomes, row?.toPrefs(), goals) }
                .collect { (incomes, p, goals) -> if (p != null) automate(incomes, p, goals) }
        }
    }

    // ------------------------------------------------------------ settings and goals

    fun updatePrefs(change: (SavingsPrefs) -> SavingsPrefs) {
        viewModelScope.launch { saveNow(change) }
    }
    private suspend fun saveNow(change: (SavingsPrefs) -> SavingsPrefs) {
        val cur = repository.savingsSettings.first()?.toPrefs() ?: SavingsPrefs()
        repository.saveSavingsSettings(change(cur).toRow())
    }

    fun saveGoal(goal: SavingsGoal) { viewModelScope.launch { repository.saveSavingsGoal(goal) } }
    fun deleteGoal(syncId: String) { viewModelScope.launch { repository.deleteSavingsGoal(syncId) } }

    // ------------------------------------------------------------ saving money

    private suspend fun addSavingExpense(amount: Double, goal: String, source: String, description: String, syncId: String? = null, category: String = SAVINGS_CATEGORY) {
        val today = todayIso(); val ym = today.take(7)
        val time = nowStamp().substring(11)
        val e = ExpenseEntry(
            date = today, month = months[ym.substring(5, 7).toInt() - 1], year = ym.take(4).toInt(), time = time,
            category = category, amount = amount, description = description, source = source,
            syncId = syncId ?: java.util.UUID.randomUUID().toString()
        )
        repository.insertExpense(e)
    }

    /** A manual save (or round-up sweep when [sweep] is given): an expense in Savings, tagged with the goal. */
    fun save(amount: Double, goal: String, source: String, sweep: PendingAll? = null) {
        viewModelScope.launch {
            val tag = if (goal.isBlank()) "Savings" else goalTag(goal)
            addSavingExpense(amount, goal, source, if (sweep != null) "Round-ups & rules swept" + (if (goal.isBlank()) "" else " · $tag") else tag)
            if (sweep != null) saveNow { sweep.patch(it) }
        }
    }

    /** Takes money back out of a goal: a negative Savings expense, so the bank balance goes back up. */
    fun withdraw(goal: SavingsGoal, amount: Double) {
        viewModelScope.launch {
            addSavingExpense(-amount, goal.name, "Bank", "Withdrawal · ${goalTag(goal.name)}")
            repository.saveSavingsGoal(goal.copy(wdAmount = 0.0, wdAt = ""))
        }
    }

    /**
     * Pays for what the goal is for (the flight for a trip pot), before or after it is full. The amount leaves the pot but still counts
     * as progress. With a [category] the purchase is also logged as a normal expense paid from [paidWith]; null means it is logged already.
     */
    fun spend(goal: SavingsGoal, amount: Double, what: String, category: String?, paidWith: String) {
        viewModelScope.launch {
            addSavingExpense(-amount, goal.name, "Bank", spendDescription(what, goal.name))
            if (category != null) addSavingExpense(amount, goal.name, paidWith, potMark(what.trim(), goal.name), category = category)
        }
    }

    /**
     * A guarded pot pays for one real purchase that is already logged: [amount] leaves the pot (still counted as progress) and the
     * purchase is marked as paid from it. The pot entry's id is fixed per purchase, so it can never be released twice.
     */
    fun claim(goal: SavingsGoal, e: ExpenseEntry, amount: Double) {
        viewModelScope.launch {
            val label = e.description.trim().ifBlank { e.category }
            addSavingExpense(-amount, goal.name, "Bank", spendDescription(label, goal.name), syncId = claimId(e.syncId))
            repository.updateExpense(e.copy(description = potMark(label, goal.name), updatedAt = System.currentTimeMillis()))
            if (goal.reqKind == "claim") repository.saveSavingsGoal(goal.copy(reqKind = "", reqRef = "", reqAt = ""))
        }
    }

    // ------------------------------------------------------------ automatic jobs

    private suspend fun automate(incomes: List<IncomeEntry>, p: SavingsPrefs, goals: List<SavingsGoal>) {
        val ym = todayIso().take(7)
        val smtDue = p.smtOn && p.smtNext.isNotEmpty() && p.smtNext <= ym
        if (smtDue) {
            // Save More Tomorrow: every 3 months the auto-save share goes up by a small step (capped at 30%).
            if (ranSmt != ym) {
                ranSmt = ym
                var pct = p.percent; var next = p.smtNext
                while (next <= ym) { pct = Math.min(30, pct + p.smtStep); next = addMonths(next, 3) }
                saveNow { it.copy(percent = pct, smtNext = next) }
            }
            return // the raise is applied first; this runs again with the new share
        }
        if (!p.autoOn || p.lastAutoMonth >= ym || ranAuto == ym) return
        if (incomes.none { it.date.startsWith(ym) && it.source == p.source }) return
        ranAuto = ym
        autoSave(incomes, p, goals)
    }

    /** Saves this month's share of the income. Fixed ids per month and goal, so the phone and the website can never both add it. */
    private suspend fun autoSave(incomes: List<IncomeEntry>, p: SavingsPrefs, goals: List<SavingsGoal>): String {
        val ym = todayIso().take(7)
        val pay = incomes.filter { it.date.startsWith(ym) && it.source == p.source }.sumOf { it.amount }
        if (pay <= 0) return "No ${p.source} income is recorded for this month yet."
        val total = Math.floor(pay * p.percent / 100)
        if (total <= 0) return "Nothing to save yet."
        splitAuto(total, goals).forEach { (name, amount) ->
            val id = goals.firstOrNull { it.name == name }?.syncId ?: "none"
            addSavingExpense(amount, name, "Bank", "Payday auto-save" + if (name.isBlank()) "" else " · ${goalTag(name)}", syncId = "auto-$ym-$id")
        }
        saveNow { it.copy(lastAutoMonth = ym) }
        return "Saved ${inr0(total)} (${p.percent}% of ${inr0(pay)} ${p.source})."
    }

    /** The "Save this month's share now" button. */
    fun autoSaveNow(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val p = repository.savingsSettings.first()?.toPrefs() ?: SavingsPrefs()
            onResult(autoSave(repository.allIncomes.first(), p, repository.allSavingsGoals.first()))
        }
    }
}
