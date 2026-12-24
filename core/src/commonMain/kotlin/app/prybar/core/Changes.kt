package app.prybar.core

/** What a new list says that the old one didn't. Worked out in memory and never saved. */
class Changes(
    val from: String,
    val to: String,
    val name: String,
    /** New or rewritten reports that can apply to this phone. */
    val yours: List<Finding>,
    /** Reports about this phone that are no longer on the list. */
    val gone: List<Finding>,
    val others: List<Finding>,
    /** The newest software for this phone, when that moved. */
    val latest: String?,
    /** Only when the phone was checked, because a rating needs your answers. */
    val before: Result?,
    val after: Result?,
) {
    val ratingChanged get() = before != null && after != null && (before.off != after.off || before.locked != after.locked)
}

fun compare(old: RiskList, new: RiskList, f: Facts, checked: Boolean): Changes {
    val was = Rater(old)
    val now = Rater(new)
    fun Finding.sameAs(o: Finding) = title == o.title && text == o.text && off == o.off && locked == o.locked && strength == o.strength
    val fresh = new.findings.filter { n -> old.findings.none { it.id == n.id && it.sameAs(n) } }
    val mine = now.possible(f).map { it.id }.toSet()
    val latest = now.groupOf(f)?.latest
    return Changes(
        old.date, new.date, now.nameOf(f),
        yours = fresh.filter { it.id in mine },
        gone = was.possible(f).filter { o -> new.findings.none { it.id == o.id } },
        others = fresh.filter { it.id !in mine },
        latest = latest?.takeIf { it != was.groupOf(f)?.latest },
        before = if (checked) was.rate(f) else null,
        after = if (checked) now.rate(f) else null,
    )
}
