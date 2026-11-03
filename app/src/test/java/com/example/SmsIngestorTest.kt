package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.local.AppDatabase
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.repository.FinanceRepository
import com.example.data.sms.PendingActions
import com.example.data.sms.SmsIngestor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsIngestorTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: FinanceRepository

    private val upi = "Sent Rs.450.00 From HDFC Bank A/C *1234 To Swiggy On 12/05/26 Ref 600000000001 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808"
    private val ts = 1_780_000_000_000L

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = FinanceRepository(db.expenseDao(), db.taskDao(), db.deletedSyncItemDao(), db.pendingTransactionDao())
        runBlocking { db.expenseDao().insertCategoryBudgets(listOf(CategoryBudget("Food", 0.0, true), CategoryBudget("Others", 0.0, true))) }
    }

    @After fun tearDown() { db.close() }

    @Test fun bankSmsBecomesAPendingItemNotALedgerEntry() = runBlocking {
        val item = SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts)!!
        assertEquals(450.0, item.amount, 0.001); assertEquals("Swiggy", item.merchant)
        assertEquals("Food", item.suggestedCategory) // keyword rule, and "Food" exists in budgets
        assertNull(item.rawText) // high confidence: raw text is not kept
        assertEquals(1, repo.pendingTransactions.first().size)
        assertTrue(repo.allExpenses.first().isEmpty())
    }

    @Test fun sameMessageTwiceIsStoredOnce() = runBlocking {
        assertNotNull(SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts))
        assertNull(SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts))
        // the bank re-sending with the same reference (different sender prefix) is also caught
        assertNull(SmsIngestor.ingest(repo, "VM-HDFCBK-T", upi, ts + 5000))
        assertEquals(1, repo.pendingTransactions.first().size)
    }

    @Test fun nonBankPromoOtpAndSelfTransferAreDropped() = runBlocking {
        assertNull(SmsIngestor.ingest(repo, "+919876543210", upi, ts))
        assertNull(SmsIngestor.ingest(repo, "JM-HDFCBN-P", "Get Rs.5000 voucher with Lifetime FREE HDFC Bank Credit Card", ts))
        assertNull(SmsIngestor.ingest(repo, "AD-HDFCBK-S", "123456 is your OTP for payment of Rs 500. Do not share.", ts))
        assertNull(SmsIngestor.ingest(repo, "AD-HDFCBK-S", "Sent Rs.5000.00 From HDFC Bank A/C *1234 To PRIYANSHU GAUTAM On 12/05/26 Ref 600000000009 Not You?", ts))
        assertTrue(repo.pendingTransactions.first().isEmpty())
    }

    @Test fun merchantMemoryBeatsKeywordRules() = runBlocking {
        db.expenseDao().insertExpense(ExpenseEntry(date = "2026-01-01", month = "January", year = 2026, time = "10:00", category = "Others", amount = 10.0, description = "swiggy", source = "Bank"))
        assertEquals("Others", SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts)!!.suggestedCategory)
    }

    @Test fun confirmLogsOnceThenRefusesAgain() = runBlocking {
        val item = SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts)!!
        assertTrue(PendingActions.confirm(repo, item, "Food"))
        assertFalse(PendingActions.confirm(repo, item, "Food")) // double tap / notification + app
        val e = repo.allExpenses.first().single()
        assertEquals(450.0, e.amount, 0.001); assertEquals("Food", e.category); assertEquals("Bank", e.source)
        assertEquals("Swiggy", e.description); assertEquals("2026-05-12", e.date); assertEquals("May", e.month.take(3)); assertEquals(2026, e.year)
        assertTrue(repo.pendingTransactions.first().isEmpty())
        // a re-delivered copy of an already-logged message is still not added again
        assertNull(SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts))
    }

    @Test fun descriptionCanBeEditedBeforeLogging() = runBlocking {
        val item = SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts)!!
        assertTrue(PendingActions.confirm(repo, item, "Food", "  Dinner with Rahul  "))
        assertEquals("Dinner with Rahul", repo.allExpenses.first().single().description)
    }

    @Test fun blankDescriptionFallsBackToMerchant() = runBlocking {
        val item = SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts)!!
        assertTrue(PendingActions.confirm(repo, item, "Food", "   "))
        assertEquals("Swiggy", repo.allExpenses.first().single().description)
    }

    @Test fun dismissHidesItAndKeepsItBlocked() = runBlocking {
        val item = SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts)!!
        assertTrue(PendingActions.dismiss(repo, item.id))
        assertFalse(PendingActions.confirm(repo, item, null))
        assertTrue(repo.allExpenses.first().isEmpty())
        assertNull(SmsIngestor.ingest(repo, "AD-HDFCBK-S", upi, ts))
    }

    @Test fun incomeGoesToTheRightAccount() = runBlocking {
        val item = SmsIngestor.ingest(repo, "JM-HDFCBK-S", "Credit Alert! Rs.890.00 credited to HDFC Bank A/c XX1234 on 28-10-26 from VPA *ab12@okicici (UPI 600000000003)", ts)!!
        assertEquals("Income", item.type)
        assertTrue(PendingActions.confirm(repo, item, "Others"))
        val i = repo.allIncomes.first().single()
        assertEquals("Bank", i.destination); assertEquals("Others", i.source); assertEquals(890.0, i.amount, 0.001)
    }
}
