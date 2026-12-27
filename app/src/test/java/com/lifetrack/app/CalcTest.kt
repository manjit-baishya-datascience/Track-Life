package com.lifetrack.app

import com.lifetrack.app.data.Account
import com.lifetrack.app.data.AccountType
import com.lifetrack.app.data.Category
import com.lifetrack.app.data.CategoryKind
import com.lifetrack.app.data.FitnessOps
import com.lifetrack.app.data.InvestEntry
import com.lifetrack.app.data.InvestEntryType
import com.lifetrack.app.data.InvestOps
import com.lifetrack.app.data.Investment
import com.lifetrack.app.data.RepeatUnit
import com.lifetrack.app.data.TaskCompletion
import com.lifetrack.app.data.TaskOps
import com.lifetrack.app.data.Txn
import com.lifetrack.app.data.TxnSplit
import com.lifetrack.app.data.TxnType
import com.lifetrack.app.data.Workout
import com.lifetrack.app.data.WorkoutSet
import com.lifetrack.app.data.balances
import com.lifetrack.app.data.categoryLabel
import com.lifetrack.app.data.formatPercent
import com.lifetrack.app.data.personBalances
import com.lifetrack.app.data.spentByCategory
import com.lifetrack.app.data.totalOf
import com.lifetrack.app.ui.projects.deadlineText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CalcTest {
    private val bank = Account(id = "bank", name = "Bank", type = AccountType.BANK, openingBalance = 1_000_00)
    private val card = Account(id = "card", name = "Card", type = AccountType.CARD, openingBalance = -200_00)

    private fun txn(type: TxnType, amount: Long, date: Long = 100, to: String? = null, person: String? = null, id: String = "$type$amount$date") =
        Txn(id = id, date = date, type = type, amount = amount, accountId = "bank", toAccountId = to, personId = person)

    @Test
    fun `balances follow money in and out`() {
        val txns = listOf(
            txn(TxnType.EXPENSE, 250_50),
            txn(TxnType.INCOME, 500_00),
            txn(TxnType.LENT, 100_00, person = "p"),
            txn(TxnType.BORROWED, 50_00, person = "p"),
        )
        val b = balances(listOf(bank, card), txns)
        assertEquals(1_000_00L - 250_50 + 500_00 - 100_00 + 50_00, b["bank"])
        assertEquals(-200_00L, b["card"])
    }

    @Test
    fun `a transfer moves money between accounts without changing the total`() {
        val b = balances(listOf(bank, card), listOf(txn(TxnType.TRANSFER, 150_00, to = "card")))
        assertEquals(850_00L, b["bank"])
        assertEquals(-50_00L, b["card"])
        assertEquals(800_00L, b.values.sum())
    }

    @Test
    fun `transactions on a deleted account are ignored`() {
        val b = balances(listOf(card), listOf(txn(TxnType.EXPENSE, 10_00)))
        assertEquals(mapOf("card" to -200_00L), b)
    }

    @Test
    fun `spending per category counts only expenses inside the period`() {
        val inside = txn(TxnType.EXPENSE, 300_00, date = 10, id = "a")
        val split = txn(TxnType.EXPENSE, 100_00, date = 12, id = "b")
        val outside = txn(TxnType.EXPENSE, 999_00, date = 50, id = "c")
        val income = txn(TxnType.INCOME, 700_00, date = 11, id = "d")
        val splits = listOf(
            TxnSplit(txnId = "a", categoryId = "food", amount = 300_00),
            TxnSplit(txnId = "b", categoryId = "food", amount = 40_00),
            TxnSplit(txnId = "b", categoryId = "bills", amount = 60_00),
            TxnSplit(txnId = "c", categoryId = "food", amount = 999_00),
            TxnSplit(txnId = "d", categoryId = "salary", amount = 700_00),
        )
        val txns = listOf(inside, split, outside, income)
        assertEquals(mapOf("food" to 340_00L, "bills" to 60_00L), spentByCategory(txns, splits, 1, 31))
        assertEquals(400_00L, totalOf(txns, TxnType.EXPENSE, 1, 31))
        assertEquals(700_00L, totalOf(txns, TxnType.INCOME, 1, 31))
    }

    @Test
    fun `person balance is positive when they owe you`() {
        val txns = listOf(
            txn(TxnType.LENT, 500_00, person = "a"),
            txn(TxnType.RECEIVED_BACK, 200_00, person = "a"),
            txn(TxnType.BORROWED, 300_00, person = "b"),
            txn(TxnType.PAID_BACK, 100_00, person = "b"),
            txn(TxnType.EXPENSE, 50_00),
        )
        assertEquals(mapOf("a" to 300_00L, "b" to -200_00L), personBalances(txns))
    }

    @Test
    fun `sub-category label includes its parent`() {
        val food = Category(id = "food", name = "Food", kind = CategoryKind.EXPENSE)
        val out = Category(id = "out", name = "Eating out", kind = CategoryKind.EXPENSE, parentId = "food")
        assertEquals("Food", categoryLabel(food, listOf(food, out)))
        assertEquals("Food › Eating out", categoryLabel(out, listOf(food, out)))
    }

    @Test
    fun `repeat intervals add days weeks and months`() {
        fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
        assertEquals(day(2026, 12, 30), TaskOps.addInterval(day(2026, 12, 27), 3, RepeatUnit.DAY))
        assertEquals(day(2027, 1, 10), TaskOps.addInterval(day(2026, 12, 27), 2, RepeatUnit.WEEK))
        assertEquals(day(2027, 2, 28), TaskOps.addInterval(day(2027, 1, 31), 1, RepeatUnit.MONTH))
        // An interval of 0 or less is treated as 1.
        assertEquals(day(2026, 12, 28), TaskOps.addInterval(day(2026, 12, 27), 0, RepeatUnit.DAY))
    }

    @Test
    fun `habit streak counts unbroken days up to today or yesterday`() {
        fun done(vararg days: Long) = days.map { TaskCompletion(taskId = "h", doneDate = it) }
        val today = 1000L
        assertEquals(0, TaskOps.streak("h", emptyList(), today))
        assertEquals(3, TaskOps.streak("h", done(1000, 999, 998), today))
        assertEquals(2, TaskOps.streak("h", done(999, 998), today))
        assertEquals(0, TaskOps.streak("h", done(998, 997), today))
        assertEquals(1, TaskOps.streak("h", done(1000, 998, 997), today))
        assertEquals(0, TaskOps.streak("other", done(1000, 999), today))
    }

    // ---------- Fitness ----------

    private fun set(workout: String, exercise: String, no: Int, kg: Int, reps: Int, done: Boolean = true) =
        WorkoutSet(workoutId = workout, exerciseId = exercise, exIndex = 0, setNo = no, weightG = kg * 1000, reps = reps, done = done)

    private val older = Workout(id = "w1", date = 100, name = "A", startedAt = 1)
    private val newer = Workout(id = "w2", date = 107, name = "B", startedAt = 2)
    private val logged = listOf(
        set("w1", "bench", 0, 40, 10), set("w1", "bench", 1, 40, 8),
        set("w2", "bench", 0, 45, 10), set("w2", "bench", 1, 45, 9), set("w2", "bench", 2, 50, 5, done = false),
        set("w1", "squat", 0, 60, 5),
    )

    @Test
    fun `weeks start on Sunday`() {
        fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
        assertEquals(day(2026, 12, 27), FitnessOps.weekStart(day(2026, 12, 27))) // a Sunday
        assertEquals(day(2026, 12, 27), FitnessOps.weekStart(day(2027, 1, 2)))   // the Saturday after
        assertEquals(day(2027, 1, 3), FitnessOps.weekStart(day(2027, 1, 3)))
    }

    @Test
    fun `last time is the newest session with ticked sets`() {
        val last = FitnessOps.lastSets("bench", null, listOf(older, newer), logged)
        assertEquals(listOf(45_000 to 10, 45_000 to 9), last.map { it.weightG to it.reps })
        // While you are in session w2, "last time" means the one before it.
        assertEquals(listOf(10, 8), FitnessOps.lastSets("bench", "w2", listOf(older, newer), logged).map { it.reps })
        assertEquals(emptyList<WorkoutSet>(), FitnessOps.lastSets("curl", null, listOf(older, newer), logged))
    }

    @Test
    fun `sets are summarised by weight`() {
        assertEquals("40 kg × 10, 8", FitnessOps.summary(logged.take(2)))
        assertEquals("40 kg × 10 · 42.5 kg × 8", FitnessOps.summary(listOf(set("w", "e", 0, 40, 10), set("w", "e", 1, 0, 8).copy(weightG = 42_500))))
        assertEquals("12, 10 reps", FitnessOps.summary(listOf(set("w", "e", 0, 0, 12), set("w", "e", 1, 0, 10))))
    }

    @Test
    fun `a routine prepares its sets with the weights from last time`() {
        val sets = FitnessOps.prepareSets("new", "bench", 2, count = 3, reps = 12, listOf(older, newer), logged)
        assertEquals(listOf(45_000, 45_000, 45_000), sets.map { it.weightG })
        assertEquals(listOf(12, 12, 12), sets.map { it.reps })
        assertEquals(listOf(0, 1, 2), sets.map { it.setNo })
        assertEquals(true, sets.all { it.exIndex == 2 && !it.done && it.workoutId == "new" })
    }

    @Test
    fun `an exercise added on the spot repeats last time or starts with one empty set`() {
        val again = FitnessOps.prepareSets("new", "bench", 0, count = null, reps = 10, listOf(older, newer), logged)
        assertEquals(listOf(45_000 to 10, 45_000 to 9), again.map { it.weightG to it.reps })
        val first = FitnessOps.prepareSets("new", "curl", 0, count = null, reps = 10, listOf(older, newer), logged)
        assertEquals(listOf(0 to 10), first.map { it.weightG to it.reps })
    }

    // ---------- Investments ----------

    private fun entry(inv: String, type: InvestEntryType, rupees: Long) =
        InvestEntry(investmentId = inv, date = 100, type = type, amount = rupees * 100)

    private val fund = Investment(id = "fund", name = "Index fund", currentValue = 13_000_00)
    private val deposit = Investment(id = "fd", name = "Deposit")
    private val moves = listOf(
        entry("fund", InvestEntryType.BUY, 10_000), entry("fund", InvestEntryType.BUY, 2_000),
        entry("fund", InvestEntryType.SELL, 1_000), entry("fund", InvestEntryType.DIVIDEND, 500),
        entry("fd", InvestEntryType.BUY, 50_000),
    )

    @Test
    fun `gain counts withdrawals and dividends`() {
        val t = InvestOps.totals(fund, moves)
        assertEquals(12_000_00L, t.bought)
        assertEquals(11_000_00L, t.invested)
        // worth 13,000 + took out 1,000 + dividends 500 - put in 12,000
        assertEquals(2_500_00L, t.gain)
        assertEquals("20.8%", formatPercent(t.returnPercent!!))
    }

    @Test
    fun `no gain is shown until a current value is entered`() {
        val t = InvestOps.totals(deposit, moves)
        assertEquals(50_000_00L, t.invested)
        assertNull(t.gain)
        assertNull(t.returnPercent)
    }

    @Test
    fun `the total counts holdings without a value at the money inside them`() {
        val (total, hasValues) = InvestOps.portfolio(listOf(fund, deposit), moves)
        assertEquals(61_000_00L, total.invested)
        assertEquals(63_000_00L, total.value)
        assertEquals(2_500_00L, total.gain)
        assertEquals(true, hasValues)
        assertEquals(false, InvestOps.portfolio(listOf(deposit), moves).second)
    }

    @Test
    fun `sip dates move month by month and fit short months`() {
        fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
        assertEquals(day(2027, 1, 5), InvestOps.sipDateOnOrAfter(day(2026, 12, 28), 5))
        assertEquals(day(2026, 12, 28), InvestOps.sipDateOnOrAfter(day(2026, 12, 28), 28))
        assertEquals(day(2027, 2, 5), InvestOps.nextSipDate(day(2027, 1, 5), 5))
        assertEquals(day(2027, 2, 28), InvestOps.nextSipDate(day(2027, 1, 31), 31))
        assertEquals(day(2027, 3, 31), InvestOps.nextSipDate(day(2027, 2, 28), 31))
    }

    // ---------- Projects ----------

    @Test
    fun `deadlines read naturally`() {
        assertEquals("Due today", deadlineText(100, 100))
        assertEquals("Due tomorrow", deadlineText(101, 100))
        assertEquals("Due in 5 days", deadlineText(105, 100))
        assertEquals("1 day late", deadlineText(99, 100))
        assertEquals("3 days late", deadlineText(97, 100))
    }
}
