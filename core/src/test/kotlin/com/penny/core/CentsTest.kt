package com.penny.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CentsTest {

    @Test
    fun formatsWholeDollarsWithoutDecimals() {
        assertEquals("$0", Cents.ZERO.format())
        assertEquals("$300", Cents(30_000).format())
        assertEquals("$1,000", Cents(100_000).format())
        assertEquals("$1,234,567", Cents(123_456_700).format())
    }

    @Test
    fun formatsCentsWithTwoDecimals() {
        assertEquals("$0.05", Cents(5).format())
        assertEquals("$0.50", Cents(50).format())
        assertEquals("$300.50", Cents(30_050).format())
        assertEquals("$1,234.05", Cents(123_405).format())
    }

    @Test
    fun formatsNegativeWithMinusSign() {
        assertEquals("−$20", Cents(-2_000).format())
        assertEquals("−$0.01", Cents(-1).format())
        assertEquals("−$1,000.10", Cents(-100_010).format())
    }

    @Test
    fun formatsExtremesWithoutOverflow() {
        assertEquals("−$92,233,720,368,547,758.08", Cents(Long.MIN_VALUE).format())
        assertEquals("$92,233,720,368,547,758.07", Cents(Long.MAX_VALUE).format())
    }

    @Test
    fun parsesTypedAmounts() {
        assertEquals(Cents(1_200), Cents.parse("12"))
        assertEquals(Cents(1_250), Cents.parse("12.5"))
        assertEquals(Cents(1_205), Cents.parse("12.05"))
        assertEquals(Cents(1_200), Cents.parse("12."))
        assertEquals(Cents(75), Cents.parse(".75"))
        assertEquals(Cents(120_005), Cents.parse(" $1,200.05 "))
        assertEquals(Cents.ZERO, Cents.parse("0"))
    }

    @Test
    fun rejectsInvalidAmounts() {
        listOf("", " ", ".", "$", "abc", "1.234", "-5", "1e3", "1.2.3", "12 34", "99999999999999999999")
            .forEach { assertNull("'$it' should not parse", Cents.parse(it)) }
    }

    @Test
    fun arithmetic() {
        assertEquals(Cents(150), Cents(100) + Cents(50))
        assertEquals(Cents(-50), Cents(50) - Cents(100))
        assertEquals(Cents(300), listOf(Cents(100), Cents(200)).sum())
        assertEquals(Cents(50_000), Cents.ofDollars(500))
    }

    @Test
    fun payloadsRoundTripThroughJson() {
        val payloads = listOf(
            Payload.CycleStarted(Cents(50_000)),
            Payload.Withdrawn(Cents(10_000)),
            Payload.OwedAdded("Alex", Cents(2_050), 20_000, "dinner"),
            Payload.OwedAdded("Sam", Cents(1), 0, null),
            Payload.OwedSettled("e1"),
            Payload.Voided("e2"),
        )
        payloads.forEach { assertEquals(it, PayloadCodec.decode(it.type, PayloadCodec.encode(it))) }
        assertEquals("""{"amount":10000}""", PayloadCodec.encode(Payload.Withdrawn(Cents(10_000))))
    }
}
