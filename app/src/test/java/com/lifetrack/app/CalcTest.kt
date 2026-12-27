package com.lifetrack.app

import com.lifetrack.app.data.Account
import com.lifetrack.app.data.AccountType
import com.lifetrack.app.data.Category
import com.lifetrack.app.data.CategoryKind
import com.lifetrack.app.data.RepeatUnit
import com.lifetrack.app.data.TaskCompletion
import com.lifetrack.app.data.TaskOps
import com.lifetrack.app.data.Txn
import com.lifetrack.app.data.TxnSplit
import com.lifetrack.app.data.TxnType
import com.lifetrack.app.data.balances
import com.lifetrack.app.data.categoryLabel
import com.lifetrack.app.data.personBalances
import com.lifetrack.app.data.spentByCategory
import com.lifetrack.app.data.totalOf
import org.junit.Assert.assertEquals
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
}
