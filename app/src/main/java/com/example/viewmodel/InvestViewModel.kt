package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.FinanceApplication
import com.example.data.*
import com.example.data.invest.Found
import com.example.data.invest.InvestPrefs
import com.example.data.invest.InvestPrices
import com.example.data.invest.SipEngine
import com.example.data.model.ExpenseEntry
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.data.model.InvTxn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Investments: holdings (mutual funds and stocks), their purchases and sales, and SIPs. The app only records; it never trades. */
class InvestViewModel(private val app: FinanceApplication) : ViewModel() {
    private val repo = app.investRepository

    val holdings: StateFlow<List<InvHolding>> = repo.holdings.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val txns: StateFlow<List<InvTxn>> = repo.txns.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val sips: StateFlow<List<InvSip>> = repo.sips.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val portfolio: StateFlow<Portfolio> = combine(repo.holdings, repo.txns) { h, t -> portfolio(h, t) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, portfolio(emptyList(), emptyList()))

    private val ignored = MutableStateFlow(InvestPrefs.ignored(app))
    /** Investment expenses not tied to any purchase yet. */
    val unmatched: StateFlow<List<ExpenseEntry>> = combine(repo.finance.allExpenses, repo.txns, ignored) { e, t, ig -> unmatchedInvestExpenses(e, t, ig) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val refreshing = MutableStateFlow(false)
    /** true when the last refresh could not reach the price sources. */
    val offline = MutableStateFlow(false)

    init { refresh() }

    /** Fresh prices, then the SIP check (which needs them to work out units). */
    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            runCatching {
                val hs = repo.holdingsOnce()
                if (hs.any { it.code.isNotBlank() }) {
                    repo.refreshPrices()
                    offline.value = hs.first { it.code.isNotBlank() }.let { InvestPrices.quote(it.kind, it.code) == null }
                }
                SipEngine.run(app)
            }
            refreshing.value = false
        }
    }

    suspend fun search(q: String, kind: String): List<Found> =
        if (q.trim().length < 3) emptyList() else if (kind == "mf") InvestPrices.searchFunds(q) else InvestPrices.searchStocks(q)

    /** The price of one unit on [date] for a fund or stock that may not be saved yet. null = not known. */
    suspend fun priceOn(kind: String, code: String, date: String, fallback: Double = 0.0): Double? {
        if (code.isBlank()) return fallback.takeIf { it > 0 }
        val rows = if (kind == "mf") InvestPrices.navHistory(code) else InvestPrices.stockHistory(code, if (daysBetween(date, todayIso()) > 300) "5y" else "1y")
        return priceOn(rows, date) ?: fallback.takeIf { it > 0 }
    }

    suspend fun history(h: InvHolding, range: String) = InvestPrices.history(h.kind, h.code, range)

    /**
     * Records a purchase, creating the holding first when it is new. [sipDay] > 0 also sets up a monthly SIP for the
     * same amount. [done] runs once everything is saved.
     */
    fun recordPurchase(
        existing: InvHolding?, newName: String, newKind: String, newCode: String,
        amount: Double, date: String, units: Double, estimated: Boolean, logExpense: Boolean, sipDay: Int, linkId: String = "", done: () -> Unit = {}
    ) {
        viewModelScope.launch {
            var h = existing ?: repo.holdingsOnce().firstOrNull { (newCode.isNotBlank() && it.code == newCode) || it.name.equals(newName.trim(), ignoreCase = true) }
            if (h == null) {
                val q = InvestPrices.quote(newKind, newCode)
                h = repo.saveHolding(InvHolding(name = newName.trim(), kind = newKind, code = newCode, price = q?.price ?: 0.0, prevPrice = q?.prev ?: 0.0, priceDate = q?.date ?: ""))
            }
            var sipId = ""
            if (sipDay > 0 && repo.sipsOnce().none { it.holdingId == h.syncId }) {
                val sip = InvSip(holdingId = h.syncId, amount = amount, day = sipDay, createdAt = todayIso())
                repo.saveSip(sip); sipId = sip.syncId
            }
            repo.recordPurchase(h, amount, date, units, estimated, logExpense, sipId = sipId, linkId = linkId)
            done()
        }
    }

    fun recordSale(h: InvHolding, units: Double, amount: Double, date: String, logMoney: Boolean, done: () -> Unit = {}) {
        viewModelScope.launch { repo.recordSale(h, units, amount, date, logMoney); done() }
    }

    /** Corrects the units of a purchase. The amount invested is left exactly as it was. */
    fun setUnits(t: InvTxn, units: Double) { viewModelScope.launch { repo.saveTxn(t.copy(units = units, estimated = false)) } }
    /** Corrects a purchase or sale to match a statement: its units and, when it differs, the amount. The expense it is tied to is left as logged. */
    fun correctTxn(t: InvTxn, units: Double, amount: Double) { viewModelScope.launch { repo.saveTxn(t.copy(units = units, amount = amount, estimated = false)) } }
    fun deleteTxn(t: InvTxn) { viewModelScope.launch { repo.deleteTxn(t.syncId) } }
    fun saveHolding(h: InvHolding) { viewModelScope.launch { repo.saveHolding(h) } }
    fun deleteHolding(h: InvHolding) { viewModelScope.launch { repo.deleteHolding(h.syncId) } }
    fun saveSip(s: InvSip) { viewModelScope.launch { repo.saveSip(if (s.createdAt.isBlank()) s.copy(createdAt = todayIso()) else s) } }
    fun deleteSip(s: InvSip) { viewModelScope.launch { repo.deleteSip(s.syncId) } }
    fun skipSip(s: InvSip) { viewModelScope.launch { repo.saveSip(s.copy(skipMonth = todayIso().take(7))) } }

    /** "I paid it": records this month's instalment on its due date, with an Investment expense for it. */
    fun sipPaid(s: InvSip, due: String) {
        viewModelScope.launch {
            val h = repo.holdingsOnce().firstOrNull { it.syncId == s.holdingId } ?: return@launch
            repo.recordPurchase(h, s.amount, due, SipEngine.unitsFor(h, s.amount, due), estimated = true, logExpense = true, sipId = s.syncId)
        }
    }

    fun ignoreExpense(e: ExpenseEntry) { InvestPrefs.ignore(app, e.syncId); ignored.value = InvestPrefs.ignored(app) }
}
