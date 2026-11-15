package com.example.data.invest

import com.example.data.INVEST_CATEGORY
import com.example.data.INVEST_INCOME
import com.example.data.holdingStats
import com.example.data.local.InvestDao
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeCategory
import com.example.data.model.IncomeEntry
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.data.model.InvTxn
import com.example.data.nowStamp
import com.example.data.repository.FinanceRepository
import com.example.data.sms.PendingActions
import com.example.data.sync.CloudWriter
import com.example.data.sync.Col
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Reads and writes for Investments. Every change goes to Room and then to the cloud, like the rest of the app. */
class InvestRepository(private val dao: InvestDao, val finance: FinanceRepository) {
    val holdings: Flow<List<InvHolding>> = dao.holdings()
    val txns: Flow<List<InvTxn>> = dao.txns()
    val sips: Flow<List<InvSip>> = dao.sips()

    suspend fun holdingsOnce() = dao.holdingsOnce()
    suspend fun txnsOnce() = dao.txnsOnce()
    suspend fun sipsOnce() = dao.sipsOnce()

    suspend fun saveHolding(h: InvHolding): InvHolding {
        val existing = dao.holdingBySyncId(h.syncId)
        val row = (if (existing != null) h.copy(id = existing.id) else h.copy(id = 0)).copy(updatedAt = System.currentTimeMillis())
        dao.insertHolding(row); CloudWriter.invHolding(row)
        return row
    }

    /** Removes a holding with its purchases, sales and SIPs. The expenses they were tied to stay in the expense list. */
    suspend fun deleteHolding(syncId: String) {
        dao.txnsOnce().filter { it.holdingId == syncId }.forEach { dao.deleteTxnById(it.id); CloudWriter.delete(Col.INV_TXNS, it.syncId) }
        dao.sipsOnce().filter { it.holdingId == syncId }.forEach { dao.deleteSipById(it.id); CloudWriter.delete(Col.INV_SIPS, it.syncId) }
        dao.holdingBySyncId(syncId)?.let { dao.deleteHoldingById(it.id); CloudWriter.delete(Col.INV_HOLDINGS, it.syncId) }
    }

    suspend fun saveTxn(t: InvTxn) {
        val existing = dao.txnBySyncId(t.syncId)
        val row = (if (existing != null) t.copy(id = existing.id) else t.copy(id = 0)).copy(updatedAt = System.currentTimeMillis())
        dao.insertTxn(row); CloudWriter.invTxn(row)
    }

    suspend fun deleteTxn(syncId: String) {
        dao.txnBySyncId(syncId)?.let { dao.deleteTxnById(it.id); CloudWriter.delete(Col.INV_TXNS, it.syncId) }
    }

    suspend fun saveSip(s: InvSip) {
        val existing = dao.sipBySyncId(s.syncId)
        val row = (if (existing != null) s.copy(id = existing.id) else s.copy(id = 0)).copy(updatedAt = System.currentTimeMillis())
        dao.insertSip(row); CloudWriter.invSip(row)
    }

    suspend fun deleteSip(syncId: String) {
        dao.sipBySyncId(syncId)?.let { dao.deleteSipById(it.id); CloudWriter.delete(Col.INV_SIPS, it.syncId) }
    }

    /**
     * Records a purchase. With [logExpense] an "Investment" expense for the same amount is added (from the bank), so cash
     * flow stays right; pass [linkId] instead when the expense already exists. [units] <= 0 means "not known yet".
     */
    suspend fun recordPurchase(
        holding: InvHolding, amount: Double, date: String, units: Double, estimated: Boolean,
        logExpense: Boolean, sipId: String = "", linkId: String = ""
    ) {
        var link = linkId
        if (link.isBlank() && logExpense) {
            val (month, year) = PendingActions.monthAndYear(date)
            val e = ExpenseEntry(
                date = date, month = month, year = year, time = nowStamp().substring(11), category = INVEST_CATEGORY,
                amount = amount, description = holding.name, source = "Bank"
            )
            finance.insertExpense(e); link = e.syncId
        }
        saveTxn(InvTxn(holdingId = holding.syncId, date = date, amount = amount, units = units.coerceAtLeast(0.0), kind = "buy", sipId = sipId, linkId = link, estimated = estimated))
    }

    /**
     * Records a sale made elsewhere. With [logMoney] the money is put back in the bank the way a savings withdrawal is:
     * what was originally paid for those units (the oldest ones first) comes back as a negative Investment expense, and only the profit is
     * added as income, so income is not inflated by money that was yours all along.
     */
    suspend fun recordSale(holding: InvHolding, units: Double, amount: Double, date: String, logMoney: Boolean) {
        val st = holdingStats(holding, dao.txnsOnce())
        val sold = units.coerceAtMost(st.units)
        val basis = com.example.data.fifoBasis(st.txns, sold)
        val profit = amount - basis
        var link = ""
        if (logMoney) {
            val (month, year) = PendingActions.monthAndYear(date)
            val time = nowStamp().substring(11)
            val back = ExpenseEntry(
                date = date, month = month, year = year, time = time, category = INVEST_CATEGORY,
                amount = -(if (profit > 0) basis else amount), description = "Sold · ${holding.name}", source = "Bank"
            )
            finance.insertExpense(back); link = back.syncId
            if (profit > 0.5) {
                if (finance.allIncomeCategories.first().none { it.name == INVEST_INCOME }) finance.insertIncomeCategory(IncomeCategory(INVEST_INCOME))
                finance.insertIncome(
                    IncomeEntry(date = date, month = month, year = year, time = time, source = INVEST_INCOME, destination = "Bank", amount = profit, description = "Profit · ${holding.name}")
                )
            }
        }
        saveTxn(InvTxn(holdingId = holding.syncId, date = date, amount = amount, units = sold, kind = "sell", linkId = link, estimated = false))
    }

    /** Fetches fresh prices for every holding that has a code. Returns how many changed. */
    suspend fun refreshPrices(): Int {
        var changed = 0
        for (h in dao.holdingsOnce()) {
            val q = InvestPrices.quote(h.kind, h.code) ?: continue
            if (q.price > 0 && (q.date != h.priceDate || Math.abs(q.price - h.price) > 0.0001)) {
                // A new day's price: yesterday's becomes the comparison. The same day again (a stock moving): keep the comparison.
                val prev = if (q.prev > 0) q.prev else if (q.date != h.priceDate) h.price else h.prevPrice
                saveHolding(h.copy(price = q.price, prevPrice = prev, priceDate = q.date)); changed++
            }
        }
        return changed
    }
}
