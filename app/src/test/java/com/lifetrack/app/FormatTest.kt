package com.lifetrack.app

import com.lifetrack.app.util.budgetPeriod
import com.lifetrack.app.util.formatMoney
import com.lifetrack.app.util.formatTime
import com.lifetrack.app.util.moneyInput
import com.lifetrack.app.util.parseMoney
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class FormatTest {
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    @Test
    fun `money uses Indian grouping and drops empty paise`() {
        assertEquals("₹0", formatMoney(0))
        assertEquals("₹250.50", formatMoney(25_050))
        assertEquals("₹1,23,456", formatMoney(1_23_456_00))
        assertEquals("₹49,749.50", formatMoney(49_749_50))
        assertEquals("-₹1,000", formatMoney(-1_000_00))
        assertEquals("₹999", formatMoney(999_00))
        assertEquals("₹12,34,56,789.05", formatMoney(12_34_56_789_05))
    }

    @Test
    fun `typed amounts become paise`() {
        assertEquals(25_050L, parseMoney("250.50"))
        assertEquals(1_00_000_00L, parseMoney("1,00,000"))
        assertEquals(1_01L, parseMoney(" 1.005 "))
        assertEquals(-500_00L, parseMoney("-500"))
        assertNull(parseMoney("abc"))
        assertNull(parseMoney(""))
    }

    @Test
    fun `amounts are shown plainly in input boxes`() {
        assertEquals("", moneyInput(null))
        assertEquals("", moneyInput(0))
        assertEquals("250.5", moneyInput(25_050))
        assertEquals("1000", moneyInput(1_000_00))
    }

    @Test
    fun `time is shown on a 12 hour clock`() {
        assertEquals("12:00 AM", formatTime(0))
        assertEquals("8:30 AM", formatTime(8 * 60 + 30))
        assertEquals("12:05 PM", formatTime(12 * 60 + 5))
        assertEquals("9:00 PM", formatTime(21 * 60))
    }

    @Test
    fun `budget month runs from the start day to the day before the next one`() {
        assertEquals(day(2026, 12, 4) to day(2027, 1, 3), budgetPeriod(4, day(2026, 12, 27)))
        assertEquals(day(2026, 12, 4) to day(2027, 1, 3), budgetPeriod(4, day(2026, 12, 4)))
        assertEquals(day(2026, 11, 4) to day(2026, 12, 3), budgetPeriod(4, day(2026, 12, 3)))
        assertEquals(day(2026, 12, 1) to day(2026, 12, 31), budgetPeriod(1, day(2026, 12, 15)))
    }

    @Test
    fun `budget start day beyond the month length falls on the last day`() {
        assertEquals(day(2027, 1, 31) to day(2027, 2, 27), budgetPeriod(31, day(2027, 2, 15)))
    }
}
