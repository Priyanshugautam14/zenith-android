package com.example.data.invest

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** A fund or stock found by name. [code] is the mfapi.in scheme code or the Yahoo symbol. */
data class Found(val name: String, val code: String, val kind: String, val note: String = "")

/** The latest price, the one before it, and the day the latest belongs to (YYYY-MM-DD). */
data class Quote(val price: Double, val prev: Double, val date: String)

/**
 * Prices from two free, key-less sources: mfapi.in for mutual fund NAVs (published once a day) and Yahoo Finance's chart
 * endpoint for NSE/BSE stocks (unofficial and a few minutes delayed). Every call returns null / empty on any failure, so
 * a broken feed leaves the last known price in place instead of showing zero.
 */
object InvestPrices {
    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val navCache = mutableMapOf<String, Pair<Long, List<Pair<String, Double>>>>()
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", UA).header("Accept", "application/json").build()).execute().use { r ->
                if (r.isSuccessful) r.body?.string() else null
            }
        }.getOrNull()
    }

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

    /** dd-MM-yyyy (mfapi) -> yyyy-MM-dd */
    private fun isoOf(d: String): String = d.split("-").let { if (it.size == 3) "${it[2]}-${it[1]}-${it[0]}" else d }

    suspend fun searchFunds(q: String): List<Found> {
        val body = get("https://api.mfapi.in/mf/search?q=${enc(q)}") ?: return emptyList()
        return runCatching {
            val a = JSONArray(body)
            (0 until a.length()).map { a.getJSONObject(it) }.map { Found(it.getString("schemeName"), it.get("schemeCode").toString(), "mf") }
                // Direct growth plans first: they are what most people hold through an app.
                .sortedBy { n -> val s = n.name.lowercase(); (if ("direct" in s) 0 else 2) + (if ("growth" in s) 0 else 1) }.take(25)
        }.getOrDefault(emptyList())
    }

    suspend fun searchStocks(q: String): List<Found> {
        val body = get("https://query1.finance.yahoo.com/v1/finance/search?q=${enc(q)}&quotesCount=12&newsCount=0") ?: return emptyList()
        return runCatching {
            val a = JSONObject(body).getJSONArray("quotes")
            (0 until a.length()).map { a.getJSONObject(it) }
                .filter { it.optString("symbol").let { s -> s.endsWith(".NS") || s.endsWith(".BO") } }
                .map { Found(it.optString("longname").ifBlank { it.optString("shortname") }.ifBlank { it.optString("symbol") }, it.optString("symbol"), "stock", it.optString("exchDisp")) }
        }.getOrDefault(emptyList())
    }

    /** A fund's full NAV history, oldest first. Kept in memory for an hour: one fund is a few thousand rows. */
    suspend fun navHistory(code: String): List<Pair<String, Double>> {
        navCache[code]?.let { (at, rows) -> if (System.currentTimeMillis() - at < 3_600_000) return rows }
        val body = get("https://api.mfapi.in/mf/$code") ?: return emptyList()
        val rows = runCatching {
            val a = JSONObject(body).getJSONArray("data")
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i); val v = o.optString("nav").toDoubleOrNull()
                if (v != null && v > 0) isoOf(o.optString("date")) to v else null
            }.sortedBy { it.first }
        }.getOrDefault(emptyList())
        if (rows.isNotEmpty()) navCache[code] = System.currentTimeMillis() to rows
        return rows
    }

    /** A stock's daily closes, oldest first. [range] is a Yahoo range such as "1mo", "6mo", "1y", "5y". */
    suspend fun stockHistory(symbol: String, range: String = "1y"): List<Pair<String, Double>> {
        val body = get("https://query1.finance.yahoo.com/v8/finance/chart/${enc(symbol)}?range=$range&interval=1d") ?: return emptyList()
        return runCatching {
            val r = JSONObject(body).getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            val ts = r.getJSONArray("timestamp")
            val closes = r.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).getJSONArray("close")
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Kolkata") }
            (0 until ts.length()).mapNotNull { i -> if (closes.isNull(i)) null else day.format(Date(ts.getLong(i) * 1000)) to closes.getDouble(i) }
        }.getOrDefault(emptyList())
    }

    suspend fun history(kind: String, code: String, range: String = "1y"): List<Pair<String, Double>> =
        if (code.isBlank()) emptyList() else if (kind == "mf") navHistory(code) else stockHistory(code, range)

    suspend fun quote(kind: String, code: String): Quote? {
        if (code.isBlank()) return null
        val rows = if (kind == "mf") navHistory(code) else stockHistory(code, "5d")
        val last = rows.lastOrNull() ?: return null
        return Quote(last.second, rows.getOrNull(rows.size - 2)?.second ?: 0.0, last.first)
    }
}
