package com.penny.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OwedTest {

    private fun TestLog.addOwed(who: String, cents: Long, note: String? = null): Event =
        apply(Commands.addOwed(log, who, Cents(cents), dateEpochDay = 20_000, note = note))

    @Test
    fun owedTotalExcludesSettledItems() {
        val t = TestLog()
        val a = t.addOwed("Club", 4_520)
        t.addOwed("Alex", 2_000)
        t.addOwed("Sam", 1_005)
        t.apply(Commands.settleOwed(t.log, a.id))

        assertEquals(Cents(3_005), t.log.owedOutstanding())
        assertEquals(3, t.log.owedItems().size)
        assertTrue(t.log.owedItems().first { it.id == a.id }.settled)
    }

    @Test
    fun unsettleMakesItemOutstandingAgain() {
        val t = TestLog()
        val a = t.addOwed("Club", 4_520)
        t.apply(Commands.settleOwed(t.log, a.id))
        t.applyAll(Commands.unsettleOwed(t.log, a.id))
        assertEquals(Cents(4_520), t.log.owedOutstanding())
        assertFalse(t.log.owedItems().single().settled)
    }

    @Test
    fun cannotSettleTwice() {
        val t = TestLog()
        val a = t.addOwed("Club", 100)
        t.apply(Commands.settleOwed(t.log, a.id))
        assertThrows(IllegalArgumentException::class.java) { Commands.settleOwed(t.log, a.id) }
    }

    @Test
    fun itemFieldsAreKept() {
        val t = TestLog()
        t.addOwed("  Alex ", 2_000, note = "  dinner ")
        t.addOwed("Sam", 1_000, note = "   ")
        val (alex, sam) = t.log.owedItems()
        assertEquals("Alex", alex.who)
        assertEquals("dinner", alex.note)
        assertEquals(20_000L, alex.dateEpochDay)
        assertNull(sam.note)
    }

    @Test
    fun owedNeedsWhoAndPositiveAmount() {
        val t = TestLog()
        assertThrows(IllegalArgumentException::class.java) { Commands.addOwed(t.log, " ", Cents(100), 0, null) }
        assertThrows(IllegalArgumentException::class.java) { Commands.addOwed(t.log, "A", Cents.ZERO, 0, null) }
    }

    @Test
    fun owedNeverChangesLaterPool() {
        val t = TestLog()
        t.start(500)
        t.withdraw(10_000)
        val a = t.addOwed("Club", 5_000)
        t.apply(Commands.settleOwed(t.log, a.id))
        assertEquals(Cents.ofDollars(400), t.remaining())
    }

    @Test
    fun widgetUndoSkipsOwedEvents() {
        val t = TestLog()
        t.start(500)
        val w = t.withdraw(10_000)
        val a = t.addOwed("Club", 5_000)
        t.undo()
        assertFalse(t.log.isActive(w.id))
        assertTrue(t.log.isActive(a.id))
        assertEquals(Cents(5_000), t.log.owedOutstanding())
    }

    @Test
    fun owedBeforeFirstCycleHasNoCycleId() {
        val t = TestLog()
        val a = t.addOwed("Club", 100)
        assertNull(a.cycleId)
        val c = t.start(500)
        assertEquals(c.id, t.addOwed("Sam", 100).cycleId)
    }
}
