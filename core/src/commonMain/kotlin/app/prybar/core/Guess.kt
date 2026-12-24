package app.prybar.core

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** How long a random code lasts. Prybar only ever asks for the length, never the code. */
class Guess(val length: Int, val letters: Boolean) {
    /** Lowercase letters and digits, or digits alone. */
    val codes = (if (letters) 36.0 else 10.0).pow(length)

    /** Apple says one try takes about 80 milliseconds. This is the time to try every code, once the waits between wrong guesses are gone. */
    val seconds = codes * .08
    val quick = seconds < YEAR

    /** From 0, hardest to guess, to 1. Sets how far open the lock is drawn. */
    val weakness = (1 - (log10(seconds) - 2.9) / 5.4).coerceIn(0.0, 1.0).toFloat()

    val time: String get() {
        val years = seconds / YEAR
        return when {
            years >= 1e9 -> "Billions of years"
            years >= 1e6 -> count(years / 1e6, "million year")
            years >= 1000 -> grouped((years / 100).roundToLong() * 100) + " years"
            years >= 10 -> count(years, "year")
            years >= 1 -> ((years * 2).roundToLong() / 2.0).let { (if (it % 1 == .5) "${it.toLong()}½" else "${it.toLong()}") + if (it == 1.0) " year" else " years" }
            seconds >= 172_800 -> count(seconds / 86_400, "day")
            seconds >= 7200 -> count(seconds / 3600, "hour")
            else -> count(seconds / 60, "minute")
        }
    }

    val amount: String get() = when {
        codes < 1e6 -> grouped(codes.roundToLong())
        codes < 1e9 -> "${grouped((codes / 1e6).roundToLong())} million"
        codes < 1e12 -> "${grouped((codes / 1e9).roundToLong())} billion"
        codes < 1e16 -> "${grouped((codes / 1e12).roundToLong())} trillion"
        else -> "Over 10,000 trillion"
    }

    private fun count(n: Double, unit: String) = n.roundToLong().let { "$it $unit${if (it == 1L) "" else "s"}" }
    private fun grouped(n: Long) = n.toString().reversed().chunked(3).joinToString(",").reversed()

    private companion object { const val YEAR = 31_557_600.0 }
}
