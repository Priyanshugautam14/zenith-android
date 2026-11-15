package com.example

import com.example.data.invest.KiteImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KiteImportTest {
    private val head = "symbol,isin,trade_date,exchange,segment,series,trade_type,auction,quantity,price,trade_id,order_id,order_execution_time"
    private val file = listOf(
        head,
        "SAMPLE INDEX FUND - DIRECT PLAN,INF000A00001,2025-01-01,BSE,MF,,buy,false,37.312000,13.399800,101,101,2025-01-01T00:00:00",
        "SAMPLE INDEX FUND DIRECT PLAN GROWTH,INF000A00001,2025-02-03,BSE,MF,,buy,false,40.000000,12.499375,102,102,2025-02-03T00:00:00",
        "SAMPLE INDEX FUND DIRECT PLAN GROWTH,INF000A00001,2025-03-10,NSE,MF,,sell,false,10.000000,14.000000,103,103,2025-03-10T00:00:00",
        "\"OTHER FUND, SERIES 1\",INF000B00002,2025-01-05,BSE,MF,,buy,false,5.000000,20.000000,201,201,2025-01-05T00:00:00",
        "BROKEN ROW,INF000B00002,2025-01-06,BSE,MF,,buy,false,0,20.000000,202,202,2025-01-06T00:00:00",
    ).joinToString("\n")

    @Test fun groupsByIsinAndKeepsEveryTrade() {
        val p = KiteImport.parse(listOf(file))
        assertEquals(2, p.groups.size); assertEquals(4, p.trades); assertEquals(1, p.skipped)
        val g = p.groups.first { it.isin == "INF000A00001" }
        assertEquals(2, g.buys); assertEquals(1, g.sells); assertEquals(67.312, g.units, 0.0001); assertEquals("mf", g.kind)
        assertEquals("2025-01-01", p.from); assertEquals("2025-03-10", p.to)
        assertEquals("OTHER FUND, SERIES 1", p.groups.first { it.isin == "INF000B00002" }.name)
    }

    @Test fun sameTradeInTwoFilesCountsOnce() = assertEquals(4, KiteImport.parse(listOf(file, file)).trades)

    @Test fun purchaseAmountIsTheRupeesThatLeftTheBank() {
        val g = KiteImport.parse(listOf(file)).groups.first { it.isin == "INF000A00001" }
        assertEquals(500.0, KiteImport.amountOf(g.trades[0], "mf"), 0.0001)   // 37.312 x 13.3998 = 499.97 -> 500
        assertEquals(500.0, KiteImport.amountOf(g.trades[1], "mf"), 0.0001)
        assertEquals(140.0, KiteImport.amountOf(g.trades[2], "mf"), 0.0001)   // a sale is recorded at what was received
    }

    @Test fun expensiveUnitsStillRoundToTheRupeesPaid() {
        val f = head + "\nSAMPLE NIFTY FUND,INF000C00003,2025-01-03,BSE,MF,,buy,false,2.165000,230.920500,301,301,2025-01-03T00:00:00" +
            "\nSAMPLE NIFTY FUND,INF000C00003,2026-01-01,BSE,MF,,buy,false,8.130000,245.977000,302,302,2026-01-01T00:00:00"
        val t = KiteImport.parse(listOf(f)).groups.single().trades
        assertEquals(500.0, KiteImport.amountOf(t[0], "mf"), 0.0001)    // 499.94 of units
        assertEquals(2000.0, KiteImport.amountOf(t[1], "mf"), 0.0001)   // 1999.79 of units
    }

    @Test fun rejectsOtherCsvFiles() {
        val r = runCatching { KiteImport.parse(listOf("Type,Date,Amount\nExpense,2026-01-01,5")) }
        assertTrue(r.isFailure)
    }
}
