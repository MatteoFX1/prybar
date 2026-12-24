package app.prybar.core

import kotlin.test.*

class FeatureTest {
    @Test fun `times match Apple's own figure and our sums`() {
        assertEquals("13 minutes", Guess(4, false).time)
        assertEquals("22 hours", Guess(6, false).time)
        assertEquals("93 days", Guess(8, false).time)
        assertEquals("25 years", Guess(10, false).time)
        assertEquals("5½ years", Guess(6, true).time)
        assertEquals("10,000", Guess(4, false).amount)
        assertEquals("1 million", Guess(6, false).amount)
        assertTrue(Guess(4, false).weakness > .9f)
        assertEquals(0f, Guess(12, true).weakness)
    }

    private val source = mapOf("s" to Source("S", "https://example.org"))
    private fun finding(id: String, group: String, locked: Int, c: When = When()) = Finding(id, listOf(group), 0, locked, c, id, id, Strength.CONFIRMED, listOf("s"))
    private fun list(date: String, latest: String, vararg f: Finding) = RiskList(
        1, date, emptyList(),
        listOf(Group("a", Platform.IOS, mapOf("iPhone1" to "iPhone One"), null, latest), Group("b", Platform.IOS, mapOf("iPhone2" to "iPhone Two"), null, latest)),
        f.toList(), source,
    )
    private val me = Facts(Platform.IOS, "iPhone1", "Apple", "27.0")

    @Test fun `only reports about this phone count as yours`() {
        val c = compare(list("2026-01-01", "27.0", finding("x", "a", 0)), list("2026-01-02", "27.1", finding("x", "a", 0), finding("y", "a", 1), finding("z", "b", 2)), me, true)
        assertEquals(listOf("y"), c.yours.map { it.id })
        assertEquals(listOf("z"), c.others.map { it.id })
        assertTrue(c.ratingChanged)
        assertEquals("27.1", c.latest)
        assertEquals("iPhone One", c.name)
    }

    @Test fun `an unanswered question still shows the report but gives no rating`() {
        val coded = finding("y", "a", 1, When(passcode = listOf(Passcode.DIGITS_4)))
        val c = compare(list("2026-01-01", "27.0"), list("2026-01-02", "27.0", coded), me, false)
        assertEquals(listOf("y"), c.yours.map { it.id })
        assertNull(c.after)
        assertFalse(c.ratingChanged)
        assertTrue(compare(list("2026-01-01", "27.0"), list("2026-01-02", "27.0", coded), me.copy(passcode = Passcode.LETTERS), true).yours.isEmpty())
    }

    @Test fun `removed and rewritten reports are noticed`() {
        val c = compare(list("2026-01-01", "27.0", finding("x", "a", 1), finding("w", "a", 1)), list("2026-01-02", "27.0", finding("w", "a", 2)), me, true)
        assertEquals(listOf("x"), c.gone.map { it.id })
        assertEquals(listOf("w"), c.yours.map { it.id })
        assertNull(c.latest)
    }
}
