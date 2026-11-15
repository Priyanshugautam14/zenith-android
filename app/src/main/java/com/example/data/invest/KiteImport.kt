package com.example.data.invest

import com.example.data.model.InvHolding
import com.example.data.model.InvTxn
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Imports a Zerodha (Kite / Coin) tradebook: the CSV from Console → Reports → Tradebook. Every row is one purchase or
 * sale with its exact units and price, so nothing is estimated.
 *
 *  - Trades are grouped by ISIN (the file spells the same fund several ways).
 *  - Each trade gets the id "kite-<trade_id>", so importing the same file twice, or two files that overlap, adds nothing twice.
 *  - No expense or income entries are created: this only fills Investments.
 */
object KiteImport {

    /** One row of the tradebook. */
    data class Trade(val isin: String, val name: String, val date: String, val segment: String, val exchange: String, val buy: Boolean, val units: Double, val price: Double, val tradeId: String)

    /** What one fund or stock in the file adds up to. */
    data class Group(val isin: String, val name: String, val kind: String, val trades: List<Trade>) {
        val buys get() = trades.count { it.buy }
        val sells get() = trades.count { !it.buy }
        val units get() = trades.sumOf { if (it.buy) it.units else -it.units }
    }

    data class Parsed(val groups: List<Group>, val skipped: Int) {
        val trades get() = groups.sumOf { it.trades.size }
        val from get() = groups.flatMap { it.trades }.minOfOrNull { it.date } ?: ""
        val to get() = groups.flatMap { it.trades }.maxOfOrNull { it.date } ?: ""
    }

    /** Splits one CSV line, honouring quoted fields. */
    internal fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>(); val cur = StringBuilder(); var quoted = false; var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out.map { it.trim() }
    }

    /** Reads one or more tradebook files. Rows that are not a clean buy or sell are counted in [Parsed.skipped]. Throws if a file is not a tradebook. */
    fun parse(files: List<String>): Parsed {
        val trades = LinkedHashMap<String, Trade>()   // by trade id: the same trade in two files counts once
        var skipped = 0
        for (text in files) {
            val lines = text.removePrefix("﻿").lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val head = splitCsv(lines.first()).map { it.lowercase() }
            fun col(name: String) = head.indexOf(name)
            val need = listOf("symbol", "isin", "trade_date", "trade_type", "quantity", "price", "trade_id")
            val missing = need.filter { col(it) < 0 }
            require(missing.isEmpty()) { "This does not look like a Zerodha tradebook (missing: ${missing.joinToString()})." }
            for (line in lines.drop(1)) {
                val f = splitCsv(line)
                fun v(name: String) = f.getOrNull(col(name)).orEmpty()
                val units = v("quantity").toDoubleOrNull(); val price = v("price").toDoubleOrNull()
                val type = v("trade_type").lowercase(); val date = v("trade_date").take(10)
                val isin = v("isin").uppercase(); val id = v("trade_id")
                if (units == null || price == null || units <= 0 || price <= 0 || type !in setOf("buy", "sell") ||
                    !Regex("""\d{4}-\d{2}-\d{2}""").matches(date) || isin.isBlank() || id.isBlank()) { skipped++; continue }
                trades.getOrPut(id) { Trade(isin, v("symbol"), date, v("segment").uppercase(), v("exchange").uppercase(), type == "buy", units, price, id) }
            }
        }
        val groups = trades.values.groupBy { it.isin }.map { (isin, rows) ->
            val sorted = rows.sortedWith(compareBy({ it.date }, { !it.buy }, { it.tradeId }))
            Group(isin, sorted.last().name, if (sorted.first().segment == "MF") "mf" else "stock", sorted)
        }.sortedBy { it.name }
        return Parsed(groups, skipped)
    }

    /**
     * The money for a trade. A fund purchase of ₹500 buys ₹499.975 of units (0.005% stamp duty), so when the value of
     * the units is that close to a whole number of rupees, the whole number that left the bank is recorded.
     */
    internal fun amountOf(t: Trade, kind: String): Double {
        val value = t.units * t.price
        if (t.buy && kind == "mf") {
            val gross = value / 0.99995
            val whole = Math.round(gross).toDouble()
            // Units are printed to 3 decimals, so the value can be off by up to half a thousandth of a unit.
            if (Math.abs(gross - whole) < 0.06 + 0.0006 * t.price) return whole
        }
        return Math.round(value * 100) / 100.0
    }

    // Funds whose code was checked by hand against their ISIN; everything else is looked up when importing.
    private val knownFunds = mapOf(
        "INF0R8F01018" to ("152156" to "Zerodha Nifty LargeMidcap 250 Index Fund - Direct Growth"),
        "INF179KC1BG0" to ("148986" to "HDFC Banking & Financial Services Fund - Direct Growth"),
        "INF179K01VX0" to ("119132" to "HDFC Gold ETF Fund of Fund - Direct Growth"),
        "INF179K01WM1" to ("119063" to "HDFC Nifty 50 Index Fund - Direct Growth"),
    )

    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    /** The ISINs mfapi.in lists for a scheme code (growth and IDCW), or empty when it cannot be reached. */
    private suspend fun isinsOf(code: String): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url("https://api.mfapi.in/mf/$code/latest").build()).execute().use { r ->
                val meta = JSONObject(r.body?.string() ?: return@use emptySet<String>()).getJSONObject("meta")
                setOf(meta.optString("isin_growth"), meta.optString("isin_div_reinvestment")).filter { it.isNotBlank() && it != "null" }.toSet()
            }
        }.getOrDefault(emptySet())
    }

    /** Finds the price code and a clean name for a group. A blank code means "no live price": the holding is then valued at what was paid. */
    private suspend fun resolve(g: Group): Pair<String, String> {
        if (g.kind != "mf") {
            // Yahoo symbols: NSE shares end in .NS, BSE in .BO.
            val symbol = g.name.substringBefore(' ').uppercase()
            return (symbol + if (g.trades.last().exchange == "BSE") ".BO" else ".NS") to g.name
        }
        knownFunds[g.isin]?.let { return it }
        val words = g.name.replace(Regex("[^A-Za-z0-9 ]"), " ").split(" ").filter { it.isNotBlank() && it.uppercase() !in setOf("AND", "FUND", "DIRECT", "PLAN", "GROWTH", "OPTION") }
        for (n in listOf(4, 3, 2)) {
            for (found in InvestPrices.searchFunds(words.take(n).joinToString(" ")).take(12)) {
                if (g.isin in isinsOf(found.code)) return found.code to found.name
            }
        }
        return "" to g.name
    }

    data class Result(val holdingsAdded: Int, val tradesAdded: Int, val tradesAlreadyThere: Int, val noLivePrice: List<String>)

    /** Saves everything in [parsed] through the normal Investments code, so it syncs like anything typed in by hand. */
    suspend fun import(repo: InvestRepository, parsed: Parsed): Result {
        val holdings = repo.holdingsOnce().toMutableList()
        val existingIds = repo.txnsOnce().map { it.syncId }.toSet()
        var holdingsAdded = 0; var added = 0; var already = 0
        val noPrice = mutableListOf<String>()
        for (g in parsed.groups) {
            val (code, name) = resolve(g)
            // The same fund or stock already in Investments (typed in, or from an earlier import) is reused.
            var holding = holdings.firstOrNull { it.syncId == "kite-${g.isin}" } ?: holdings.firstOrNull { code.isNotBlank() && it.kind == g.kind && it.code == code }
            if (holding == null) {
                holding = repo.saveHolding(InvHolding(name = name, kind = g.kind, code = code, syncId = "kite-${g.isin}"))
                holdings += holding; holdingsAdded++
            }
            if (holding.code.isBlank()) noPrice += holding.name
            for (t in g.trades) {
                val id = "kite-${t.tradeId}"
                if (id in existingIds) { already++; continue }
                repo.saveTxn(InvTxn(holdingId = holding.syncId, date = t.date, amount = amountOf(t, g.kind), units = t.units, kind = if (t.buy) "buy" else "sell", estimated = false, syncId = id))
                added++
            }
        }
        runCatching { repo.refreshPrices() }
        return Result(holdingsAdded, added, already, noPrice.distinct())
    }
}
