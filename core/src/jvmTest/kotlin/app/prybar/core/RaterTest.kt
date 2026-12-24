package app.prybar.core

import java.io.File
import kotlinx.datetime.LocalDate
import kotlin.test.*

/** Runs the real list that ships with the app, so a bad list can't be released. */
class RaterTest {
    private val text = File(System.getProperty("list")).readText()
    private val list = Lists.parse(text)
    private val rater = Rater(list)

    private fun iphone(model: String, os: String = "27.3.1", code: Passcode = Passcode.DIGITS_6, lockdown: Boolean? = false) =
        Facts(Platform.IOS, model, "Apple", os, shield = lockdown, passcode = code, cable = Cable.NORMAL, switchesOff = true)

    private fun android(
        model: String, maker: String = "Google", patch: String = "2026-12-05", system: SystemState = SystemState.STOCK,
        code: Passcode = Passcode.LONG_DIGITS, chip: Boolean? = true, shield: Boolean? = false, soc: String? = "Google",
    ) = Facts(Platform.ANDROID, model, maker, "17", patch, chip, shield, true, system, false, soc, code, Cable.NORMAL, true)

    private fun check(f: Facts, off: Rating, locked: Rating) {
        val r = rater.rate(f)
        assertEquals(off to locked, r.off to r.locked, "${r.name}: ${r.findings.map { it.id }}")
    }

    @Test fun iphone17ProUpToDate() {
        val r = rater.rate(iphone("iPhone18,1"))
        assertEquals("iPhone 17 Pro", r.name)
        assertEquals("No publicly known way in.", r.headline)
        assertEquals(emptyList(), r.fixes)
        assertEquals(listOf(Fix.LONGER_PASSCODE, Fix.SHIELD), r.extras)
    }

    @Test fun iphone17ProBehindOnUpdates() {
        val r = rater.rate(iphone("iPhone18,1", os = "27.3"))
        assertEquals(Rating.HOLDS to Rating.SOME_GIVE, r.off to r.locked)
        assertEquals(Fix.UPDATE, r.fixes.first())
    }

    @Test fun iphones() {
        check(iphone("iPhone14,7"), Rating.HOLDS, Rating.SOME_GIVE)
        check(iphone("iPhone14,7", os = "26.4.2"), Rating.HOLDS, Rating.OPENS)
        check(iphone("iPhone14,7", os = "26.10"), Rating.HOLDS, Rating.SOME_GIVE)
        check(iphone("iPhone12,1"), Rating.SOME_GIVE, Rating.SOME_GIVE)
        check(iphone("iPhone11,8", os = "17.3.1"), Rating.OPENS, Rating.OPENS)
        check(iphone("iPhone11,8", os = "18.7.13"), Rating.SOME_GIVE, Rating.SOME_GIVE)
        check(iphone("iPhone10,6", os = "16.7.16"), Rating.OPENS, Rating.OPENS)
        check(iphone("iPhone10,6", os = "16.7.16", code = Passcode.LETTERS), Rating.SOME_GIVE, Rating.OPENS)
        check(iphone("iPhone18,1", code = Passcode.DIGITS_4), Rating.SOME_GIVE, Rating.SOME_GIVE)
        check(iphone("iPhone18,1", code = Passcode.NONE), Rating.OPENS, Rating.OPENS)
    }

    @Test fun lockdownModeNeverPromisesMoreThanWeKnow() =
        check(iphone("iPhone14,7", lockdown = true), Rating.HOLDS, Rating.SOME_GIVE)

    @Test fun pixels() {
        check(android("Pixel 10 Pro", system = SystemState.GRAPHENEOS), Rating.HOLDS, Rating.HOLDS)
        check(android("Pixel 10 Pro", system = SystemState.GRAPHENEOS, patch = "2026-10-05"), Rating.HOLDS, Rating.SOME_GIVE)
        check(android("Pixel 6", system = SystemState.GRAPHENEOS), Rating.HOLDS, Rating.SOME_GIVE)
        check(android("Pixel 10 Pro"), Rating.HOLDS, Rating.SOME_GIVE)
        check(android("Pixel 9"), Rating.SOME_GIVE, Rating.OPENS)
        check(android("Pixel 9", shield = true), Rating.SOME_GIVE, Rating.SOME_GIVE)
        check(android("Pixel 9", system = SystemState.UNLOCKED), Rating.SOME_GIVE, Rating.OPENS)
        check(android("Pixel 6"), Rating.SOME_GIVE, Rating.OPENS)
    }

    @Test fun otherAndroids() {
        check(android("SM-S931B", "samsung", soc = "QTI"), Rating.SOME_GIVE, Rating.SOME_GIVE)
        check(android("SM-A325F", "samsung", patch = "2024-11-01", chip = false, code = Passcode.DIGITS_6, soc = "Mediatek"), Rating.OPENS, Rating.OPENS)
        check(android("Redmi 14C", "Xiaomi", chip = false, soc = "Mediatek"), Rating.OPENS, Rating.OPENS)
        check(android("Redmi 14C", "Xiaomi", chip = false, soc = "Mediatek", code = Passcode.LETTERS), Rating.SOME_GIVE, Rating.OPENS)
    }

    @Test fun unlistedIphoneIsNotGuessed() {
        val r = rater.rate(iphone("iPhone99,1"))
        assertEquals(Rating.UNSURE to Rating.UNSURE, r.off to r.locked)
        assertFalse(r.onList)
    }

    @Test fun unknownNeverLooksBetterThanKnownBad() {
        val known = android("Pixel 9", system = SystemState.STOCK, chip = false, shield = false)
        val unknown = known.copy(system = SystemState.UNKNOWN, secureChip = null, shield = null)
        assertEquals(rater.rate(known).locked, rater.rate(unknown).locked)
        val gos = android("Pixel 9", system = SystemState.UNKNOWN)
        assertNotEquals(Rating.HOLDS, rater.rate(gos).locked)
    }

    @Test fun anOldListStopsSayingHolds() {
        assertFalse(Lists.isOld(list, LocalDate(2027, 2, 22)))
        assertTrue(Lists.isOld(list, LocalDate(2027, 2, 23)))
        val r = rater.rate(iphone("iPhone18,1"), listIsOld = true)
        assertEquals(Rating.UNSURE to Rating.UNSURE, r.off to r.locked)
        assertEquals("This list is old. Update it first.", r.headline)
    }

    /** Doing what Prybar says must never make the rating worse, for any phone and any answers. */
    @Test fun everyPhoneAndAnswer() {
        val phones = list.groups.flatMap { g ->
            val models = g.models.keys.take(2).ifEmpty { setOf("X1") }
            models.flatMap { m ->
                if (g.platform == Platform.IOS) listOf("16.0", "17.3", "26.4", "26.7", g.latest).map { iphone(m, it) }
                else SystemState.entries.flatMap { s -> listOf("2023-01-05", g.latest).map { android(m, g.maker ?: "Google", it, s) } }
            }
        }
        for (p in phones) for (code in Passcode.entries) for (shield in listOf(true, false, null)) for (cable in Cable.entries) {
            val f = p.copy(passcode = code, shield = shield, cable = cable, switchesOff = false)
            val r = rater.rate(f)
            assertTrue(r.onList && r.locked >= r.off, "$f")
            assertTrue(r.fixes.intersect(r.extras.toSet()).isEmpty() && r.headline.isNotBlank())
            if (r.locked == Rating.HOLDS) assertEquals("No publicly known way in.", r.headline)
            else assertTrue(r.findings.any { it.locked > 0 }, "a bad rating needs a reason: $f")
            for (better in listOf(f.copy(passcode = Passcode.LETTERS), f.copy(shield = true), f.copy(cable = Cable.BLOCKED))) {
                val b = rater.rate(better)
                assertTrue(b.off <= r.off && b.locked <= r.locked, "$f -> $better")
            }
        }
    }

    @Test fun badListsAreRefused() {
        assertNull(Lists.parseOrNull("<html>404</html>"))
        assertNull(Lists.parseOrNull(""))
        assertNull(Lists.parseOrNull(text.replace("\"schema\": 1", "\"schema\": 2")))
        assertNull(Lists.parseOrNull(text.replaceFirst("https://", "http://")))
        assertNull(Lists.parseOrNull(text.replaceFirst("\"locked\": 2", "\"locked\": 7")))
    }

    @Test fun newestListWins() {
        assertSame(list, Lists.newest(list, list.copy(date = "2026-01-01")))
        assertEquals("2027-01-05", Lists.newest(list, list.copy(date = "2027-01-05")).date)
    }

    @Test fun plainWords() {
        val banned = Regex("\\b(safe|AFU|BFU|SPL|kernel)\\b|\u2014")
        list.findings.forEach { assertFalse(banned.containsMatchIn(it.title + " " + it.text), it.id) }
    }
}
