package com.penny.core

import kotlinx.serialization.Serializable
import kotlin.math.absoluteValue

/**
 * An amount of money in cents. All money in Penny is a whole number of cents; floating point
 * is never used for money.
 */
@Serializable
@JvmInline
value class Cents(val value: Long) : Comparable<Cents> {

    operator fun plus(other: Cents): Cents = Cents(Math.addExact(value, other.value))
    operator fun minus(other: Cents): Cents = Cents(Math.subtractExact(value, other.value))
    operator fun unaryMinus(): Cents = Cents(Math.negateExact(value))
    override fun compareTo(other: Cents): Int = value.compareTo(other.value)

    val isNegative: Boolean get() = value < 0
    val isPositive: Boolean get() = value > 0

    /**
     * Formats as dollars: `$300` when whole, `$300.50` otherwise, `−$20` when negative
     * (U+2212 minus sign), with thousands separators: `$1,234.05`.
     */
    fun format(): String {
        // Work on the dollar and cent parts separately so Long.MIN_VALUE can't overflow.
        val dollars = (value / 100).absoluteValue
        val cents = (value % 100).absoluteValue
        val sign = if (value < 0) MINUS else ""
        val dollarText = groupThousands(dollars)
        return if (cents == 0L) "$sign$$dollarText" else "$sign$$dollarText.${cents.toString().padStart(2, '0')}"
    }

    override fun toString(): String = format()

    companion object {
        const val MINUS = "−"
        val ZERO = Cents(0)

        fun ofDollars(dollars: Long): Cents = Cents(Math.multiplyExact(dollars, 100L))

        private val AMOUNT = Regex("""^(\d*)(?:\.(\d{0,2}))?$""")

        /**
         * Parses a user-typed, non-negative amount such as `12`, `12.5`, `$1,200.05` or `.75`
         * into cents, without going through floating point. Returns null if the text isn't a
         * valid amount, has more than 2 decimal places, or is too large.
         */
        fun parse(text: String): Cents? {
            val cleaned = text.trim().removePrefix("$").replace(",", "").trim()
            val match = AMOUNT.matchEntire(cleaned) ?: return null
            val whole = match.groupValues[1]
            val fraction = match.groupValues[2]
            if (whole.isEmpty() && fraction.isEmpty()) return null
            val dollars = if (whole.isEmpty()) 0L else whole.toLongOrNull() ?: return null
            val cents = fraction.padEnd(2, '0').toLong()
            return try {
                Cents(Math.addExact(Math.multiplyExact(dollars, 100L), cents))
            } catch (_: ArithmeticException) {
                null
            }
        }

        private fun groupThousands(n: Long): String {
            val digits = n.toString()
            val out = StringBuilder()
            digits.forEachIndexed { i, c ->
                if (i > 0 && (digits.length - i) % 3 == 0) out.append(',')
                out.append(c)
            }
            return out.toString()
        }
    }
}

fun Iterable<Cents>.sum(): Cents = fold(Cents.ZERO) { acc, c -> acc + c }
