package app.prybar.core

enum class Fix { SET_PASSCODE, REPLACE, UPDATE, LOCK_BOOTLOADER, LONGER_PASSCODE, SHIELD, CABLE, USB_DEBUGGING, SWITCH_OFF }

data class Result(
    val name: String,
    val off: Rating,
    val locked: Rating,
    val headline: String,
    /** Fixes that change the rating or matter most, best first. */
    val fixes: List<Fix>,
    /** Worth doing, but the rating stays the same. */
    val extras: List<Fix>,
    /** Every public fact that applies to this phone, worst first. */
    val findings: List<Finding>,
    val onList: Boolean,
)

class Rater(private val list: RiskList) {

    fun groupOf(f: Facts): Group? {
        val same = list.groups.filter { it.platform == f.platform }
        return same.firstOrNull { f.model in it.models }
            ?: same.firstOrNull { it.maker != null && it.maker.equals(f.maker, ignoreCase = true) }
            ?: same.firstOrNull { it.maker == "*" }
    }

    fun nameOf(f: Facts): String = groupOf(f)?.models?.get(f.model) ?: f.model

    fun isOutdated(f: Facts): Boolean {
        val g = groupOf(f) ?: return false
        return if (f.platform == Platform.IOS) compareVersions(f.os, g.latest) < 0
        else (f.patch ?: "") < g.latest
    }

    /** With [maybe], something not asked yet counts as a match. */
    private fun matches(finding: Finding, g: Group, f: Facts, maybe: Boolean = false): Boolean {
        val c = finding.conditions
        return g.id in finding.groups &&
            (c.osBelow == null || compareVersions(f.os, c.osBelow) < 0) &&
            (c.osFrom == null || compareVersions(f.os, c.osFrom) >= 0) &&
            (c.outdated == null || c.outdated == (isOutdated(f) || g.ended)) &&
            (c.passcode == null || f.passcode in c.passcode || maybe && f.passcode == null) &&
            (c.shield == null || c.shield == (f.shield == true)) &&
            (c.secureChip == null || c.secureChip == (f.secureChip == true)) &&
            (c.system == null || f.system in c.system) &&
            (c.usbDebugging == null || c.usbDebugging == (f.usbDebugging == true)) &&
            (c.cable == null || f.cable in c.cable || maybe && f.cable == null) &&
            (c.chipMaker == null || c.chipMaker.any { it.equals(f.chipMaker, ignoreCase = true) })
    }

    private fun findings(f: Facts): List<Finding> {
        val g = groupOf(f) ?: return emptyList()
        return list.findings.filter { matches(it, g, f) }.sortedByDescending { it.off + it.locked }
    }

    /** Every report that applies, or could once the questions are answered. */
    fun possible(f: Facts): List<Finding> = groupOf(f)?.let { g -> list.findings.filter { matches(it, g, f, maybe = true) } } ?: emptyList()

    private fun levels(found: List<Finding>): Pair<Int, Int> {
        val off = found.maxOfOrNull { it.off } ?: 0
        // A locked phone is never harder to open than the same phone switched off.
        return off to maxOf(off, found.maxOfOrNull { it.locked } ?: 0)
    }

    private fun score(f: Facts) = levels(findings(f)).let { it.first + it.second }

    fun rate(f: Facts, listIsOld: Boolean = false): Result {
        val g = groupOf(f)
        val found = findings(f)
        val (off, locked) = levels(found)

        fun rating(level: Int) = when {
            g == null -> Rating.UNSURE
            level == 0 && listIsOld -> Rating.UNSURE
            else -> Rating.entries[level]
        }

        val now = score(f)
        val options = buildMap<Fix, Int> {
            fun offer(fix: Fix, after: Facts) = put(fix, now - score(after))
            val outdated = isOutdated(f)
            val ended = g?.ended == true

            if (f.passcode == Passcode.NONE) offer(Fix.SET_PASSCODE, f.copy(passcode = Passcode.LETTERS))
            if (g != null && (ended || found.any { it.replace })) put(Fix.REPLACE, 1)
            if (outdated && !ended && g != null) offer(
                Fix.UPDATE, if (f.platform == Platform.IOS) f.copy(os = g.latest) else f.copy(patch = g.latest),
            )
            if (f.system == SystemState.UNLOCKED) offer(Fix.LOCK_BOOTLOADER, f.copy(system = SystemState.STOCK))
            if (f.passcode in listOf(Passcode.DIGITS_4, Passcode.DIGITS_6, Passcode.LONG_DIGITS)) {
                offer(Fix.LONGER_PASSCODE, f.copy(passcode = Passcode.LETTERS))
                if (f.passcode == Passcode.LONG_DIGITS && get(Fix.LONGER_PASSCODE) == 0) remove(Fix.LONGER_PASSCODE)
            }
            if (f.shield != true && f.shieldAvailable && f.system != SystemState.GRAPHENEOS) offer(Fix.SHIELD, f.copy(shield = true))
            if (f.cable == Cable.ALWAYS) offer(Fix.CABLE, f.copy(cable = Cable.NORMAL))
            if (f.usbDebugging == true) offer(Fix.USB_DEBUGGING, f.copy(usbDebugging = false))
            if (f.switchesOff == false && locked > off) put(Fix.SWITCH_OFF, 1)
        }
        // These stay important even when something worse is hiding their effect on the rating.
        val always = setOf(Fix.SET_PASSCODE, Fix.REPLACE, Fix.UPDATE, Fix.LOCK_BOOTLOADER, Fix.CABLE, Fix.USB_DEBUGGING, Fix.SWITCH_OFF)
        val (main, extra) = options.entries.partition { it.value > 0 || it.key in always }
        val fixes = main.sortedWith(
            compareBy<Map.Entry<Fix, Int>> { it.key != Fix.SET_PASSCODE }
                .thenBy { it.key != Fix.REPLACE }
                .thenByDescending { it.value }.thenBy { it.key.ordinal },
        ).map { it.key }

        return Result(
            name = nameOf(f), off = rating(off), locked = rating(locked),
            headline = headline(g != null, listIsOld, off, locked),
            fixes = fixes, extras = extra.map { it.key }.sorted(), findings = found, onList = g != null,
        )
    }

    private fun headline(known: Boolean, old: Boolean, off: Int, locked: Int) = when {
        !known -> "This phone isn't on the list yet."
        off == 2 -> "This phone can be forced open."
        old && (off == 0) -> "This list is old. Update it first."
        locked == 0 -> "No publicly known way in."
        off == 0 && locked == 1 -> "Strong when off. Weaker when locked."
        off == 0 -> "Strong when off. Weak when locked."
        locked == 1 -> "It has some known weak spots."
        else -> "Weak when locked. Better when off."
    }
}
