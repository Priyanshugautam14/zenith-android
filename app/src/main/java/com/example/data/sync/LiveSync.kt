package com.example.data.sync

import android.content.Context
import android.util.Log
import com.example.data.local.ExpenseDao
import com.example.data.model.CardInfo
import com.example.data.model.CardPayment
import com.example.data.model.CategoryBudget
import com.example.data.model.ExpenseEntry
import com.example.data.model.IncomeCategory
import com.example.data.model.IncomeEntry
import com.example.data.model.InvestmentItem
import com.example.data.model.SavingsGoal
import com.example.data.model.SavingsSettingsRow
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Date

/*
 * Live, incremental cloud sync.
 *
 *  - Every local change is written to Firestore straight away (CloudWriter). Firestore keeps writes made
 *    offline on the phone and sends them by itself when the connection is back.
 *  - Every cloud document carries `serverUpdatedAt` (set by Google's server, so device clocks don't matter).
 *  - Deletes are "tombstones": the document stays with `deleted: true`, so every device sees the delete as
 *    an ordinary change instead of guessing from a missing document.
 *  - While the app is open, LiveSync listens to `serverUpdatedAt > last seen` for each collection and applies
 *    the changes to Room — so only changed documents are ever downloaded.
 */

/** The synced collections. */
enum class Col(val path: String) {
    EXPENSES("expenses"), INCOMES("incomes"),
    BUDGETS("budgets"), INCOME_CATEGORIES("income_categories"), INVESTMENTS("investments"),
    CARD_PAYMENTS("card_payments"), CARDS("cards"),
    SAVINGS_GOALS("savings_goals"), SAVINGS_SETTINGS("savings_settings"),
    INV_HOLDINGS("inv_holdings"), INV_TXNS("inv_txns"), INV_SIPS("inv_sips")
}

/** Writes local changes to Firestore immediately (fire-and-forget; Firestore queues them while offline). */
object CloudWriter {
    private const val TAG = "CloudWriter"
    private val db: FirebaseFirestore? get() = com.example.data.firebase.FirebaseService.firestore
    private val uid: String? get() = com.example.data.firebase.FirebaseService.currentUserState.value?.uid

    /** Writes not yet confirmed by the server. */
    val pending = MutableStateFlow(0)

    private fun put(col: Col, id: String, data: Map<String, Any?>) {
        val db = db ?: return; val uid = uid ?: return
        if (id.isBlank()) return
        pending.value += 1
        db.collection("users").document(uid).collection(col.path).document(id)
            .set(data + mapOf("deleted" to false, "serverUpdatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .addOnCompleteListener { t ->
                pending.value = (pending.value - 1).coerceAtLeast(0)
                if (!t.isSuccessful) Log.w(TAG, "write ${col.path}/$id failed: ${t.exception?.message}")
            }
    }

    fun delete(col: Col, id: String) {
        val db = db ?: return; val uid = uid ?: return
        if (id.isBlank()) return
        pending.value += 1
        db.collection("users").document(uid).collection(col.path).document(id)
            .set(mapOf("deleted" to true, "updatedAt" to System.currentTimeMillis(), "serverUpdatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .addOnCompleteListener { t ->
                pending.value = (pending.value - 1).coerceAtLeast(0)
                if (!t.isSuccessful) Log.w(TAG, "delete ${col.path}/$id failed: ${t.exception?.message}")
            }
    }

    fun expense(e: ExpenseEntry) = put(Col.EXPENSES, e.syncId, Mappers.expense(e))
    fun income(i: IncomeEntry) = put(Col.INCOMES, i.syncId, Mappers.income(i))
    fun card(c: CardInfo) = put(Col.CARDS, c.syncId, Mappers.card(c))
    fun savingsGoal(g: SavingsGoal) = put(Col.SAVINGS_GOALS, g.syncId, Mappers.savingsGoal(g))
    fun savingsSettings(s: SavingsSettingsRow) = put(Col.SAVINGS_SETTINGS, s.key, Mappers.savingsSettings(s))
    fun cardPayment(p: CardPayment) = put(Col.CARD_PAYMENTS, p.syncId, Mappers.cardPayment(p))
    fun budget(b: CategoryBudget) = put(Col.BUDGETS, b.category, Mappers.budget(b))
    fun incomeCategory(c: IncomeCategory) = put(Col.INCOME_CATEGORIES, c.name, Mappers.incomeCategory(c))
    fun investment(i: InvestmentItem) = put(Col.INVESTMENTS, i.name, Mappers.investment(i))
    fun invHolding(h: com.example.data.model.InvHolding) = put(Col.INV_HOLDINGS, h.syncId, Mappers.invHolding(h))
    fun invTxn(t: com.example.data.model.InvTxn) = put(Col.INV_TXNS, t.syncId, Mappers.invTxn(t))
    fun invSip(s: com.example.data.model.InvSip) = put(Col.INV_SIPS, s.syncId, Mappers.invSip(s))
}

/** Room entity <-> Firestore document (same field names the web app and the old sync use). */
object Mappers {
    fun expense(e: ExpenseEntry) = mapOf(
        "date" to e.date, "month" to e.month, "year" to e.year, "time" to e.time, "category" to e.category,
        "amount" to e.amount, "description" to e.description, "source" to e.source, "syncId" to e.syncId, "updatedAt" to e.updatedAt
    )
    fun income(i: IncomeEntry) = mapOf(
        "date" to i.date, "month" to i.month, "year" to i.year, "time" to i.time, "source" to i.source,
        "destination" to i.destination, "amount" to i.amount, "description" to i.description, "syncId" to i.syncId, "updatedAt" to i.updatedAt
    )
    fun cardPayment(p: CardPayment) = mapOf(
        "date" to p.date, "month" to p.month, "year" to p.year, "time" to p.time, "amount" to p.amount,
        "note" to p.note, "source" to p.source, "syncId" to p.syncId, "updatedAt" to p.updatedAt
    )
    fun card(c: CardInfo) = mapOf(
        "name" to c.name, "last4" to c.last4, "source" to c.source, "limit" to c.creditLimit, "statementDay" to c.statementDay,
        "dueDay" to c.dueDay, "monthlyBudget" to c.monthlyBudget, "syncId" to c.syncId, "updatedAt" to c.updatedAt
    )
    fun savingsGoal(g: SavingsGoal) = mapOf(
        "name" to g.name, "target" to g.target, "targetDate" to g.targetDate, "createdAt" to g.createdAt, "lockUntil" to g.lockUntil,
        "coolDown" to g.coolDown, "wdAmount" to g.wdAmount, "wdAt" to g.wdAt,
        "lockMode" to g.lockMode, "reqKind" to g.reqKind, "reqRef" to g.reqRef, "reqAt" to g.reqAt, "brokenAt" to g.brokenAt, "syncId" to g.syncId, "updatedAt" to g.updatedAt
    )
    /** Rules and dismissed leaks are real arrays in Firestore (the web app reads them that way); Room keeps them as JSON text. */
    fun savingsSettings(s: SavingsSettingsRow) = mapOf(
        "autoOn" to s.autoOn, "percent" to s.percent, "source" to s.source, "buffer" to s.buffer, "lastAutoMonth" to s.lastAutoMonth,
        "roundOn" to s.roundOn, "roundTo" to s.roundTo, "roundSince" to s.roundSince,
        "rules" to com.example.data.rulesFromJson(s.rulesJson).map {
            mapOf("syncId" to it.syncId, "label" to it.label, "keywords" to it.keywords, "amount" to it.amount, "on" to it.on, "since" to it.since)
        },
        "smtOn" to s.smtOn, "smtStep" to s.smtStep, "smtNext" to s.smtNext,
        "dismissed" to com.example.data.stringsFromJson(s.dismissedJson), "challengeSince" to s.challengeSince, "updatedAt" to s.updatedAt
    )
    fun budget(b: CategoryBudget) = mapOf("category" to b.category, "budgetAmount" to b.budgetAmount, "isVariable" to b.isVariable, "updatedAt" to b.updatedAt)
    fun incomeCategory(c: IncomeCategory) = mapOf("name" to c.name, "updatedAt" to c.updatedAt)
    fun investment(i: InvestmentItem) = mapOf("name" to i.name, "investedAmount" to i.investedAmount, "currentValue" to i.currentValue)

    private fun DocumentSnapshot.num(k: String) = (get(k) as? Number)?.toDouble()
    fun toExpense(d: DocumentSnapshot) = ExpenseEntry(
        date = d.getString("date") ?: "", month = d.getString("month") ?: "", year = (d.get("year") as? Number)?.toInt() ?: 2026,
        time = d.getString("time") ?: "", category = d.getString("category") ?: "", amount = d.num("amount") ?: 0.0,
        description = d.getString("description") ?: "", source = d.getString("source") ?: "",
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toIncome(d: DocumentSnapshot) = IncomeEntry(
        date = d.getString("date") ?: "", month = d.getString("month") ?: "", year = (d.get("year") as? Number)?.toInt() ?: 2026,
        time = d.getString("time") ?: "", source = d.getString("source") ?: "", destination = d.getString("destination") ?: "",
        amount = d.num("amount") ?: 0.0, description = d.getString("description") ?: "",
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toCardPayment(d: DocumentSnapshot) = CardPayment(
        date = d.getString("date") ?: "", month = d.getString("month") ?: "", year = (d.get("year") as? Number)?.toInt() ?: 2026,
        time = d.getString("time") ?: "", amount = d.num("amount") ?: 0.0, note = d.getString("note") ?: "", source = d.getString("source") ?: "Credit Card",
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toCard(d: DocumentSnapshot) = CardInfo(
        name = d.getString("name") ?: "Credit Card", last4 = d.getString("last4") ?: "", source = d.getString("source") ?: "Credit Card",
        creditLimit = d.num("limit") ?: 0.0, statementDay = (d.get("statementDay") as? Number)?.toInt() ?: 0,
        dueDay = (d.get("dueDay") as? Number)?.toInt() ?: 0, monthlyBudget = d.num("monthlyBudget") ?: 0.0,
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toSavingsGoal(d: DocumentSnapshot) = SavingsGoal(
        name = d.getString("name") ?: "", target = d.num("target") ?: 0.0, targetDate = d.getString("targetDate") ?: "",
        createdAt = d.getString("createdAt") ?: "", lockUntil = d.getString("lockUntil") ?: "", coolDown = d.getBoolean("coolDown") ?: false,
        wdAmount = d.num("wdAmount") ?: 0.0, wdAt = d.getString("wdAt") ?: "",
        lockMode = d.getString("lockMode") ?: "", reqKind = d.getString("reqKind") ?: "", reqRef = d.getString("reqRef") ?: "",
        reqAt = d.getString("reqAt") ?: "", brokenAt = d.getString("brokenAt") ?: "",
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toSavingsSettings(d: DocumentSnapshot): SavingsSettingsRow {
        @Suppress("UNCHECKED_CAST")
        val rules = (d.get("rules") as? List<Map<String, Any?>>).orEmpty().map {
            com.example.data.SavingsRule(
                syncId = it["syncId"] as? String ?: "", label = it["label"] as? String ?: "", keywords = it["keywords"] as? String ?: "",
                amount = (it["amount"] as? Number)?.toDouble() ?: 0.0, on = it["on"] as? Boolean ?: false, since = it["since"] as? String ?: ""
            )
        }
        val dismissed = (d.get("dismissed") as? List<*>).orEmpty().filterIsInstance<String>()
        return SavingsSettingsRow(
            key = "main", autoOn = d.getBoolean("autoOn") ?: false, percent = (d.get("percent") as? Number)?.toInt() ?: 10,
            source = d.getString("source") ?: "Salary", buffer = d.num("buffer") ?: 3500.0, lastAutoMonth = d.getString("lastAutoMonth") ?: "",
            roundOn = d.getBoolean("roundOn") ?: false, roundTo = (d.get("roundTo") as? Number)?.toInt() ?: 10, roundSince = d.getString("roundSince") ?: "",
            rulesJson = com.example.data.rulesToJson(rules), smtOn = d.getBoolean("smtOn") ?: false, smtStep = (d.get("smtStep") as? Number)?.toInt() ?: 1,
            smtNext = d.getString("smtNext") ?: "", dismissedJson = com.example.data.stringsToJson(dismissed),
            challengeSince = d.getString("challengeSince") ?: "", updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
        )
    }
    fun toBudget(d: DocumentSnapshot) = CategoryBudget(
        category = d.getString("category") ?: d.id, budgetAmount = d.num("budgetAmount") ?: 0.0,
        isVariable = d.getBoolean("isVariable") ?: true, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toIncomeCategory(d: DocumentSnapshot) = IncomeCategory(d.getString("name") ?: d.id, (d.get("updatedAt") as? Number)?.toLong() ?: 0L)
    fun toInvestment(d: DocumentSnapshot) = InvestmentItem(d.getString("name") ?: d.id, d.num("investedAmount") ?: 0.0, d.num("currentValue") ?: 0.0)

    fun invHolding(h: com.example.data.model.InvHolding) = mapOf(
        "name" to h.name, "kind" to h.kind, "code" to h.code, "price" to h.price, "prevPrice" to h.prevPrice,
        "priceDate" to h.priceDate, "syncId" to h.syncId, "updatedAt" to h.updatedAt
    )
    fun invTxn(t: com.example.data.model.InvTxn) = mapOf(
        "holdingId" to t.holdingId, "date" to t.date, "amount" to t.amount, "units" to t.units, "kind" to t.kind,
        "sipId" to t.sipId, "linkId" to t.linkId, "estimated" to t.estimated, "syncId" to t.syncId, "updatedAt" to t.updatedAt
    )
    fun invSip(s: com.example.data.model.InvSip) = mapOf(
        "holdingId" to s.holdingId, "amount" to s.amount, "day" to s.day, "active" to s.active, "skipMonth" to s.skipMonth,
        "createdAt" to s.createdAt, "syncId" to s.syncId, "updatedAt" to s.updatedAt
    )
    fun toInvHolding(d: DocumentSnapshot) = com.example.data.model.InvHolding(
        name = d.getString("name") ?: "", kind = d.getString("kind") ?: "mf", code = d.getString("code") ?: "",
        price = d.num("price") ?: 0.0, prevPrice = d.num("prevPrice") ?: 0.0, priceDate = d.getString("priceDate") ?: "",
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toInvTxn(d: DocumentSnapshot) = com.example.data.model.InvTxn(
        holdingId = d.getString("holdingId") ?: "", date = d.getString("date") ?: "", amount = d.num("amount") ?: 0.0,
        units = d.num("units") ?: 0.0, kind = d.getString("kind") ?: "buy", sipId = d.getString("sipId") ?: "",
        linkId = d.getString("linkId") ?: "", estimated = d.getBoolean("estimated") ?: true,
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
    fun toInvSip(d: DocumentSnapshot) = com.example.data.model.InvSip(
        holdingId = d.getString("holdingId") ?: "", amount = d.num("amount") ?: 0.0, day = (d.get("day") as? Number)?.toInt() ?: 1,
        active = d.getBoolean("active") ?: true, skipMonth = d.getString("skipMonth") ?: "", createdAt = d.getString("createdAt") ?: "",
        syncId = d.getString("syncId") ?: d.id, updatedAt = (d.get("updatedAt") as? Number)?.toLong() ?: 0L
    )
}

/** Listens for cloud changes while the app is open and applies them to Room. */
object LiveSync {
    private const val TAG = "LiveSync"
    enum class Status { OFF, CONNECTING, LIVE, OFFLINE }

    private val _status = MutableStateFlow(Status.OFF)
    val status: StateFlow<Status> = _status

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val applyLock = Mutex()
    private val registrations = mutableListOf<ListenerRegistration>()
    private val fromCache = mutableMapOf<Col, Boolean>()
    private var activeUid: String? = null
    private var widgetJob: Job? = null

    private lateinit var appContext: Context
    private lateinit var expenseDao: ExpenseDao
    private var investDao: com.example.data.local.InvestDao? = null

    fun init(context: Context, expenseDao: ExpenseDao, investDao: com.example.data.local.InvestDao? = null) {
        appContext = context.applicationContext
        this.expenseDao = expenseDao
        this.investDao = investDao
    }

    private val prefs get() = appContext.getSharedPreferences("live_sync", Context.MODE_PRIVATE)
    private fun cursorKey(uid: String, c: Col) = "cursor_${uid}_${c.path}"

    @Synchronized
    fun start(uid: String) {
        if (SyncPause.isPaused) { _status.value = Status.OFF; return }
        if (activeUid == uid && registrations.isNotEmpty()) return
        stop()
        val db = com.example.data.firebase.FirebaseService.firestore ?: return
        activeUid = uid
        _status.value = Status.CONNECTING
        Col.values().forEach { col ->
            fromCache[col] = true
            val since = prefs.getLong(cursorKey(uid, col), 0L)
            val q = db.collection("users").document(uid).collection(col.path)
                .whereGreaterThan("serverUpdatedAt", Timestamp(Date(since)))
                .orderBy("serverUpdatedAt", Query.Direction.ASCENDING)
            registrations += q.addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) { Log.w(TAG, "${col.path} listener: ${err.message}"); _status.value = Status.OFFLINE; return@addSnapshotListener }
                if (snap == null) return@addSnapshotListener
                fromCache[col] = snap.metadata.isFromCache
                _status.value = if (fromCache.values.any { it }) Status.OFFLINE else Status.LIVE
                val changes = snap.getDocumentChanges(MetadataChanges.EXCLUDE)
                if (changes.isEmpty()) return@addSnapshotListener
                scope.launch { apply(uid, col, changes) }
            }
        }
        Log.d(TAG, "listening for $uid")
    }

    @Synchronized
    fun stop() {
        registrations.forEach { it.remove() }
        registrations.clear()
        activeUid = null
        _status.value = Status.OFF
    }

    /** Drop this account's cursors and migration flag (after local data is cleared). */
    fun forget(uid: String) {
        prefs.edit().apply { Col.values().forEach { remove(cursorKey(uid, it)) }; remove(migratedKey(uid)) }.apply()
    }

    // ------------------------------------------------------------------ after an erase, and turning sync back on

    private fun cloudWipedKey(uid: String) = "cloud_wiped_$uid"
    private fun phoneWipedKey(uid: String) = "phone_wiped_$uid"

    /** Forget where each collection's download left off (the next listen downloads everything). The account stays migrated. */
    fun resetCursors(uid: String) {
        prefs.edit().apply { Col.values().forEach { remove(cursorKey(uid, it)) } }.apply()
    }

    /** Remember that the cloud, or this phone, was erased while the other side still has data. null = leave as it is. */
    fun setWiped(uid: String, cloud: Boolean?, phone: Boolean?) {
        prefs.edit().apply {
            cloud?.let { putBoolean(cloudWipedKey(uid), it) }
            phone?.let { putBoolean(phoneWipedKey(uid), it) }
        }.apply()
    }

    /** Sends every record on this phone to the cloud (used after the cloud was erased). */
    private suspend fun pushAll(uid: String) {
        val db = com.example.data.firebase.FirebaseService.firestore ?: return
        val base = db.collection("users").document(uid)
        val ops = mutableListOf<Triple<Col, String, Map<String, Any?>>>()
        expenseDao.getAllExpensesOnce().forEach { ops += Triple(Col.EXPENSES, it.syncId, Mappers.expense(it)) }
        expenseDao.getAllIncomesOnce().forEach { ops += Triple(Col.INCOMES, it.syncId, Mappers.income(it)) }
        expenseDao.getAllBudgetsOnce().forEach { ops += Triple(Col.BUDGETS, it.category, Mappers.budget(it)) }
        expenseDao.getAllIncomeCategoriesOnce().forEach { ops += Triple(Col.INCOME_CATEGORIES, it.name, Mappers.incomeCategory(it)) }
        expenseDao.getAllInvestmentsOnce().forEach { ops += Triple(Col.INVESTMENTS, it.name, Mappers.investment(it)) }
        expenseDao.getAllCardPayments().first().forEach { ops += Triple(Col.CARD_PAYMENTS, it.syncId, Mappers.cardPayment(it)) }
        expenseDao.getAllCards().first().forEach { ops += Triple(Col.CARDS, it.syncId, Mappers.card(it)) }
        expenseDao.getAllSavingsGoals().first().forEach { ops += Triple(Col.SAVINGS_GOALS, it.syncId, Mappers.savingsGoal(it)) }
        expenseDao.getSavingsSettings().first()?.let { ops += Triple(Col.SAVINGS_SETTINGS, it.key, Mappers.savingsSettings(it)) }
        investDao?.let { inv ->
            inv.holdingsOnce().forEach { ops += Triple(Col.INV_HOLDINGS, it.syncId, Mappers.invHolding(it)) }
            inv.txnsOnce().forEach { ops += Triple(Col.INV_TXNS, it.syncId, Mappers.invTxn(it)) }
            inv.sipsOnce().forEach { ops += Triple(Col.INV_SIPS, it.syncId, Mappers.invSip(it)) }
        }
        Log.d(TAG, "pushAll: ${ops.size} records")
        ops.filter { it.second.isNotBlank() }.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (col, id, data) ->
                batch.set(base.collection(col.path).document(id), data + mapOf("deleted" to false, "serverUpdatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            }
            CloudWriter.pending.value += chunk.size
            batch.commit().addOnCompleteListener { t ->
                CloudWriter.pending.value = (CloudWriter.pending.value - chunk.size).coerceAtLeast(0)
                if (!t.isSuccessful) Log.w(TAG, "pushAll batch failed: ${t.exception?.message}")
            }
        }
    }

    /**
     * Turns sync back on after a pause.
     *  - [everything] = true: bring the phone and the cloud fully in step. If the cloud was erased, every record on the
     *    phone is uploaded again; if the phone was erased, everything in the cloud is downloaded again.
     *  - [everything] = false ("only from today onwards"): older data is left where it is. Nothing old is uploaded or
     *    downloaded; only changes made from now on travel. A later "everything" still catches up.
     */
    suspend fun resumeAfterPause(uid: String, everything: Boolean) {
        val cloudWiped = prefs.getBoolean(cloudWipedKey(uid), false)
        val phoneWiped = prefs.getBoolean(phoneWipedKey(uid), false)
        if (everything) {
            if (phoneWiped) resetCursors(uid)
            SyncPause.resume()
            if (cloudWiped) runCatching { pushAll(uid) }.onFailure { Log.w(TAG, "pushAll: ${it.message}") }
            setWiped(uid, cloud = false, phone = false)
        } else {
            val now = System.currentTimeMillis()
            prefs.edit().apply { Col.values().forEach { putLong(cursorKey(uid, it), now) } }.apply()
            SyncPause.resume()
            setWiped(uid, cloud = null, phone = false)   // the cloud still lacks the older records until an "everything" sync
        }
        start(uid)
    }

    /** Re-open the listeners (used by the sync pill / "Sync now"). */
    fun restart(uid: String) { stop(); start(uid) }

    private suspend fun apply(uid: String, col: Col, changes: List<DocumentChange>) = applyLock.withLock {
        var maxSeen = prefs.getLong(cursorKey(uid, col), 0L)
        for (ch in changes) {
            val d = ch.document
            // A document leaving this query means it was hard-deleted (old app versions); a tombstone is a normal change.
            val deleted = ch.type == DocumentChange.Type.REMOVED || d.getBoolean("deleted") == true
            runCatching { applyOne(col, d, deleted) }.onFailure { Log.w(TAG, "apply ${col.path}/${d.id}: ${it.message}") }
            d.getTimestamp("serverUpdatedAt")?.toDate()?.time?.let { if (it > maxSeen) maxSeen = it }
        }
        // Step back 1 ms so a document written in the same millisecond is never skipped (re-applying is harmless).
        prefs.edit().putLong(cursorKey(uid, col), (maxSeen - 1).coerceAtLeast(0)).apply()
        scheduleWidgetRefresh()
    }

    private suspend fun applyOne(col: Col, d: DocumentSnapshot, deleted: Boolean) {
        when (col) {
            Col.EXPENSES -> {
                val syncId = d.getString("syncId") ?: d.id
                val local = expenseDao.getExpenseBySyncId(syncId)
                if (deleted) { if (local != null) expenseDao.deleteExpenseById(local.id) }
                else { val e = Mappers.toExpense(d); if (local == null) expenseDao.insertExpense(e) else if (local.copy(id = 0) != e) expenseDao.updateExpense(e.copy(id = local.id)) }
            }
            Col.INCOMES -> {
                val syncId = d.getString("syncId") ?: d.id
                val local = expenseDao.getIncomeBySyncId(syncId)
                if (deleted) { if (local != null) expenseDao.deleteIncomeById(local.id) }
                else { val i = Mappers.toIncome(d); if (local == null) expenseDao.insertIncome(i) else if (local.copy(id = 0) != i) expenseDao.updateIncome(i.copy(id = local.id)) }
            }
            Col.CARD_PAYMENTS -> {
                val syncId = d.getString("syncId") ?: d.id
                val local = expenseDao.getCardPaymentBySyncId(syncId)
                if (deleted) { if (local != null) expenseDao.deleteCardPaymentById(local.id) }
                else { val p = Mappers.toCardPayment(d); if (local == null) expenseDao.insertCardPayment(p) else if (local.copy(id = 0) != p) expenseDao.updateCardPayment(p.copy(id = local.id)) }
            }
            Col.CARDS -> {
                val syncId = d.getString("syncId") ?: d.id
                val local = expenseDao.getCardBySyncId(syncId)
                if (deleted) { if (local != null) expenseDao.deleteCardById(local.id) }
                else { val c = Mappers.toCard(d); if (local == null) expenseDao.insertCard(c) else if (local.copy(id = 0) != c) expenseDao.updateCard(c.copy(id = local.id)) }
            }
            Col.SAVINGS_GOALS -> {
                val syncId = d.getString("syncId") ?: d.id
                val local = expenseDao.getSavingsGoalBySyncId(syncId)
                if (deleted) { if (local != null) expenseDao.deleteSavingsGoalById(local.id) }
                else { val g = Mappers.toSavingsGoal(d); if (local == null) expenseDao.insertSavingsGoal(g) else if (local.copy(id = 0) != g) expenseDao.updateSavingsGoal(g.copy(id = local.id)) }
            }
            Col.SAVINGS_SETTINGS -> if (!deleted) expenseDao.insertSavingsSettings(Mappers.toSavingsSettings(d))
            Col.BUDGETS -> if (deleted) expenseDao.deleteCategoryBudgetByName(d.getString("category") ?: d.id) else expenseDao.insertCategoryBudget(Mappers.toBudget(d))
            Col.INCOME_CATEGORIES -> if (deleted) expenseDao.deleteIncomeCategoryByName(d.getString("name") ?: d.id) else expenseDao.insertIncomeCategory(Mappers.toIncomeCategory(d))
            Col.INVESTMENTS -> if (deleted) expenseDao.deleteInvestmentByName(d.getString("name") ?: d.id) else expenseDao.insertInvestment(Mappers.toInvestment(d))
            Col.INV_HOLDINGS -> investDao?.let { inv ->
                val local = inv.holdingBySyncId(d.getString("syncId") ?: d.id)
                if (deleted) { if (local != null) inv.deleteHoldingById(local.id) }
                else { val h = Mappers.toInvHolding(d); if (local == null) inv.insertHolding(h) else if (local.copy(id = 0) != h) inv.insertHolding(h.copy(id = local.id)) }
            }
            Col.INV_TXNS -> investDao?.let { inv ->
                val local = inv.txnBySyncId(d.getString("syncId") ?: d.id)
                if (deleted) { if (local != null) inv.deleteTxnById(local.id) }
                else { val t = Mappers.toInvTxn(d); if (local == null) inv.insertTxn(t) else if (local.copy(id = 0) != t) inv.insertTxn(t.copy(id = local.id)) }
            }
            Col.INV_SIPS -> investDao?.let { inv ->
                val local = inv.sipBySyncId(d.getString("syncId") ?: d.id)
                if (deleted) { if (local != null) inv.deleteSipById(local.id) }
                else { val s = Mappers.toInvSip(d); if (local == null) inv.insertSip(s) else if (local.copy(id = 0) != s) inv.insertSip(s.copy(id = local.id)) }
            }
        }
    }

    private fun scheduleWidgetRefresh() {
        widgetJob?.cancel()
        widgetJob = scope.launch {
            delay(1500)
            runCatching { com.example.ui.widget.ZenithWidget.refreshAll(appContext) }
        }
    }

    // ------------------------------------------------------------------ one-time migration

    private fun migratedKey(uid: String) = "migrated_v1_$uid"
    fun isMigrated(uid: String) = prefs.getBoolean(migratedKey(uid), false)

    /**
     * Brings an account from the old batch sync onto live sync (safe to re-run):
     *  1. reconcile this phone with the cloud once (newest edit wins; local-only rows are uploaded,
     *     rows deleted elsewhere are removed using the old last-sync rule, pending deletions become tombstones);
     *  2. stamp `serverUpdatedAt` on every cloud document that lacks it;
     *  3. reset the cursors so the first listen downloads the full, now-consistent state.
     */
    suspend fun migrate(uid: String, legacyDeletes: List<Pair<String, String>>) {
        val db = com.example.data.firebase.FirebaseService.firestore ?: throw IllegalStateException("Cloud is not configured")
        val base = db.collection("users").document(uid)
        val lastSyncMs = appContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE).getLong("last_sync_ms_$uid", 0L)
        val writes = mutableListOf<Triple<Col, String, Map<String, Any?>>>()  // full writes
        val stamps = mutableListOf<Pair<Col, String>>()                       // stamp-only

        // Old-style pending deletions -> tombstones
        val deletedIds = mutableSetOf<String>()
        legacyDeletes.forEach { (id, type) ->
            val col = when (type) { "expense" -> Col.EXPENSES; "income" -> Col.INCOMES; "budget" -> Col.BUDGETS
                "income_category" -> Col.INCOME_CATEGORIES; "investment" -> Col.INVESTMENTS; else -> null } ?: return@forEach
            writes += Triple(col, id, mapOf("deleted" to true, "updatedAt" to System.currentTimeMillis()))
            deletedIds += "${col.path}/$id"
        }

        suspend fun cloud(col: Col) = base.collection(col.path).get(Source.SERVER).await().documents
        fun <T> reconcile(col: Col, docs: List<DocumentSnapshot>, local: List<T>, key: (T) -> String, updated: (T) -> Long, map: (T) -> Map<String, Any?>, del: suspend (T) -> Unit, out: MutableList<suspend () -> Unit>) {
            val cloudById = docs.associateBy { it.getString("syncId") ?: it.getString("category") ?: it.getString("name") ?: it.id }
            local.forEach { row ->
                val k = key(row)
                if ("${col.path}/$k" in deletedIds) return@forEach
                val c = cloudById[k]
                when {
                    c == null && updated(row) in 1 until lastSyncMs -> out += { del(row) }          // deleted on another device
                    c == null -> writes += Triple(col, k, map(row))                                   // only on this phone
                    c.getBoolean("deleted") != true && updated(row) > ((c.get("updatedAt") as? Number)?.toLong() ?: 0L) -> writes += Triple(col, k, map(row)) // newer here
                }
            }
            docs.forEach { d -> if (d.get("serverUpdatedAt") == null && writes.none { it.first == col && it.second == d.id }) stamps += col to d.id }
        }

        val localDeletes = mutableListOf<suspend () -> Unit>()
        reconcile(Col.EXPENSES, cloud(Col.EXPENSES), expenseDao.getAllExpensesOnce(), { it.syncId }, { it.updatedAt }, Mappers::expense, { expenseDao.deleteExpenseById(it.id) }, localDeletes)
        reconcile(Col.INCOMES, cloud(Col.INCOMES), expenseDao.getAllIncomesOnce(), { it.syncId }, { it.updatedAt }, Mappers::income, { expenseDao.deleteIncomeById(it.id) }, localDeletes)
        reconcile(Col.BUDGETS, cloud(Col.BUDGETS), expenseDao.getAllBudgetsOnce(), { it.category }, { it.updatedAt }, Mappers::budget, { expenseDao.deleteCategoryBudgetByName(it.category) }, localDeletes)
        reconcile(Col.INCOME_CATEGORIES, cloud(Col.INCOME_CATEGORIES), expenseDao.getAllIncomeCategoriesOnce(), { it.name }, { it.updatedAt }, Mappers::incomeCategory, { expenseDao.deleteIncomeCategoryByName(it.name) }, localDeletes)
        reconcile(Col.INVESTMENTS, cloud(Col.INVESTMENTS), expenseDao.getAllInvestmentsOnce(), { it.name }, { 1L }, Mappers::investment, { }, localDeletes)
        localDeletes.forEach { it() }

        Log.d(TAG, "migrate: ${writes.size} writes, ${stamps.size} stamps, ${localDeletes.size} local deletes")
        // Each op: (doc, data). Tombstones keep deleted=true; everything else is (re)marked live.
        val ops = writes.map { (col, id, data) ->
            base.collection(col.path).document(id) to (data + mapOf("serverUpdatedAt" to FieldValue.serverTimestamp()) +
                (if (data["deleted"] == true) emptyMap() else mapOf("deleted" to false)))
        } + stamps.map { (col, id) ->
            base.collection(col.path).document(id) to mapOf<String, Any?>("serverUpdatedAt" to FieldValue.serverTimestamp(), "deleted" to false)
        }
        // Queue the batches without waiting for the server: Firestore stores them on the phone and sends them
        // when the network allows, and the listener (cursor 0) picks every document up once it's committed.
        ops.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (ref, data) -> batch.set(ref, data, SetOptions.merge()) }
            CloudWriter.pending.value += chunk.size
            batch.commit().addOnCompleteListener { t ->
                CloudWriter.pending.value = (CloudWriter.pending.value - chunk.size).coerceAtLeast(0)
                Log.d(TAG, "migration batch of ${chunk.size}: ${if (t.isSuccessful) "confirmed" else "failed ${t.exception?.message}"}")
            }
        }

        // Fresh cursors: the first listen pulls the whole, now-consistent cloud state once.
        prefs.edit().apply { Col.values().forEach { remove(cursorKey(uid, it)) }; putBoolean(migratedKey(uid), true) }.apply()
    }
}

/**
 * Lets the user pause all cloud traffic for a while (e.g. when Firestore's daily quota is used up).
 * While paused, Firestore's network is switched off: nothing is retried or listened to, and every change keeps
 * being saved on the phone (Firestore queues the writes) until sync is resumed.
 */
object SyncPause {
    private const val KEY_UNTIL = "sync_paused_until"
    private val _pausedUntil = MutableStateFlow(0L)
    /** 0 = running; Long.MAX_VALUE = paused until turned back on; otherwise epoch ms when it resumes by itself. */
    val pausedUntil: StateFlow<Long> = _pausedUntil
    val isPaused: Boolean get() = _pausedUntil.value > System.currentTimeMillis()

    private lateinit var appContext: Context
    private val prefs get() = appContext.getSharedPreferences("live_sync", Context.MODE_PRIVATE)

    /** Call once at app start: restores the saved pause (or ends it if its time has passed). */
    fun init(context: Context) {
        appContext = context.applicationContext
        _pausedUntil.value = prefs.getLong(KEY_UNTIL, 0L)
        if (_pausedUntil.value != 0L && !isPaused) resume() else applyNetwork()
    }

    fun pause(untilMs: Long) {
        prefs.edit().putLong(KEY_UNTIL, untilMs).apply()
        _pausedUntil.value = untilMs
        LiveSync.stop()
        applyNetwork()
    }

    fun resume() {
        prefs.edit().remove(KEY_UNTIL).apply()
        _pausedUntil.value = 0L
        applyNetwork()
    }

    /** Ends a timed pause whose time is up (checked whenever the app comes to the foreground). */
    fun checkExpiry() { if (_pausedUntil.value != 0L && !isPaused) resume() }

    private fun applyNetwork() {
        val db = com.example.data.firebase.FirebaseService.firestore ?: return
        if (isPaused) db.disableNetwork() else db.enableNetwork()
    }
}
