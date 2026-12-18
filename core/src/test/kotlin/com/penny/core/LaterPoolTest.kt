package com.penny.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LaterPoolTest {

    @Test
    fun remainingIsNullBeforeFirstCycle() {
        val t = TestLog()
        assertNull(t.remaining())
        assertNull(Commands.undo(t.log))
    }

    @Test
    fun remainingAfterWithdrawals() {
        val t = TestLog()
        t.start(500)
        t.withdraw(10_000)
        t.withdraw(2_550)
        assertEquals(Cents(37_450), t.remaining())
        assertEquals(Cents(12_550), t.log.laterPool().spent)
    }

    @Test
    fun withdrawingWithoutCycleFails() {
        val t = TestLog()
        assertThrows(IllegalStateException::class.java) { Commands.withdraw(t.log, Cents(100)) }
    }

    @Test
    fun withdrawalMustBePositive() {
        val t = TestLog()
        t.start(500)
        assertThrows(IllegalArgumentException::class.java) { Commands.withdraw(t.log, Cents.ZERO) }
        assertThrows(IllegalArgumentException::class.java) { Commands.withdraw(t.log, Cents(-100)) }
    }

    @Test
    fun negativeRemainingIsShownNotBlocked() {
        val t = TestLog()
        t.start(100)
        t.withdraw(10_000)
        t.withdraw(5_000)
        assertEquals(Cents(-5_000), t.remaining())
        assertEquals("−$50", t.remaining()!!.format())
    }

    @Test
    fun undoOfWithdrawal() {
        val t = TestLog()
        t.start(500)
        val w = t.withdraw(10_000)
        val undo = t.undo()
        assertEquals(Cents.ofDollars(500), t.remaining())
        assertEquals(Payload.Voided(w.id), undo.payload)
        assertFalse(t.log.isActive(w.id))
        // The withdrawal is still in the log; nothing is deleted.
        assertTrue(t.events.any { it.id == w.id })
    }

    @Test
    fun repeatedUndoWalksBackOneActionAtATime() {
        val t = TestLog()
        t.start(500)
        t.withdraw(10_000)
        t.withdraw(5_000)
        t.undo()
        assertEquals(Cents.ofDollars(400), t.remaining())
        t.undo()
        assertEquals(Cents.ofDollars(500), t.remaining())
        t.undo() // undoes the very first reset
        assertNull(t.remaining())
        assertNull(Commands.undo(t.log))
    }

    @Test
    fun resetStartsNewCycleAndKeepsHistory() {
        val t = TestLog()
        val c1 = t.start(500)
        t.withdraw(10_000)
        val c2 = t.start(300)
        assertEquals(Cents.ofDollars(300), t.remaining())
        assertEquals(c2.id, c2.cycleId)
        assertEquals(listOf(c1.id, c2.id), t.log.cycles().map { it.id })
        assertEquals(Cents.ofDollars(100), t.log.spentIn(c1.id))
    }

    @Test
    fun withdrawalsAreTaggedWithCurrentCycle() {
        val t = TestLog()
        val c1 = t.start(500)
        val w = t.withdraw(100)
        assertEquals(c1.id, w.cycleId)
    }

    @Test
    fun undoOfResetRestoresPreviousCycle() {
        val t = TestLog()
        val c1 = t.start(500)
        t.withdraw(10_000)
        t.start(300)
        t.undo()
        assertEquals(c1.id, t.log.currentCycle()?.id)
        assertEquals(Cents.ofDollars(400), t.remaining())
    }

    @Test
    fun undoReachesResetOnlyAfterItsWithdrawals() {
        val t = TestLog()
        t.start(500)
        t.withdraw(10_000)
        t.start(300)
        t.withdraw(2_000)
        t.undo()
        assertEquals(Cents.ofDollars(300), t.remaining())
        t.undo()
        assertEquals(Cents.ofDollars(400), t.remaining())
    }

    @Test
    fun undoOfUndoBringsActionBack() {
        val t = TestLog()
        t.start(500)
        val w = t.withdraw(10_000)
        val undo = t.undo()
        assertEquals(Cents.ofDollars(500), t.remaining())

        t.apply(Commands.void(t.log, undo.id))
        assertEquals(Cents.ofDollars(400), t.remaining())
        assertTrue(t.log.isActive(w.id))

        // The restored withdrawal is the most recent action again.
        t.undo()
        assertEquals(Cents.ofDollars(500), t.remaining())
    }

    @Test
    fun cannotVoidAnAlreadyCancelledEvent() {
        val t = TestLog()
        t.start(500)
        val w = t.withdraw(100)
        t.undo()
        assertThrows(IllegalArgumentException::class.java) { Commands.void(t.log, w.id) }
    }

    @Test
    fun voidBeforeItsTargetIsIgnored() {
        val t = TestLog()
        t.start(500)
        val w = t.withdraw(10_000)
        // A malformed void ordered before its target (e.g. from a bad sync) has no effect.
        val bogus = w.copy(id = "bogus", timestampMs = 0, counter = 0, payload = Payload.Voided(w.id))
        val log = Projection(t.events + bogus)
        assertTrue(log.isActive(w.id))
    }

    @Test
    fun newActionIsLatestEvenIfClockGoesBack() {
        val t = TestLog(startMs = 10_000)
        t.start(500)
        val w1 = t.withdraw(100)
        t.nowMs = 0 // phone clock moved back
        val w2 = t.withdraw(200)
        assertTrue(w2.timestampMs >= w1.timestampMs)
        assertTrue(w2.counter > w1.counter)
        assertEquals(w2.id, t.log.lastUndoableLaterPoolEvent()?.id)
    }

    @Test
    fun everyEventCarriesSyncFields() {
        val t = TestLog(deviceId = "phone")
        t.start(500)
        t.withdraw(100)
        t.undo()
        t.events.forEach {
            assertTrue(it.id.isNotBlank())
            assertEquals("phone", it.deviceId)
            assertTrue(it.counter > 0)
            assertTrue(it.cycleId != null)
            assertEquals(Ledger.ME, it.ledger)
        }
        assertEquals(t.events.map { it.counter }.distinct(), t.events.map { it.counter })
    }

    @Test
    fun familyLedgerNeverMixesIntoMine() {
        val t = TestLog()
        t.start(500)
        t.apply(Commands.startCycle(Cents.ofDollars(9_000), Ledger.FAMILY))
        assertEquals(Cents.ofDollars(500), t.remaining())
        assertEquals(Cents.ofDollars(9_000), t.log.laterPool(Ledger.FAMILY).remaining)
    }
}
