package app.prybar.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.serialization.json.Json

/** Reads and checks known-risks lists. A list that fails any check is never used. */
object Lists {
    const val SCHEMA = 1
    const val MAX_BYTES = 2_000_000
    const val OLD_AFTER_DAYS = 60

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): RiskList {
        require(text.length <= MAX_BYTES) { "too big" }
        val list = json.decodeFromString<RiskList>(text)
        require(list.schema == SCHEMA) { "made for another version of Prybar" }
        LocalDate.parse(list.date)
        val ids = list.groups.map { it.id }.toSet()
        require(ids.size == list.groups.size && ids.isNotEmpty() && list.findings.isNotEmpty()) { "incomplete" }
        list.findings.forEach { f ->
            require(f.off in 0..2 && f.locked in 0..2) { "bad rating in ${f.id}" }
            require(f.groups.isNotEmpty() && ids.containsAll(f.groups)) { "unknown phone in ${f.id}" }
            require(f.sources.isNotEmpty() && list.sources.keys.containsAll(f.sources)) { "no source for ${f.id}" }
        }
        list.sources.values.forEach { require(it.url.startsWith("https://")) { "bad link" } }
        return list
    }

    fun parseOrNull(text: String?): RiskList? = text?.let { runCatching { parse(it) }.getOrNull() }

    /** The newer of the two, so an app update is never hidden by an older saved list. */
    fun newest(builtIn: RiskList, saved: RiskList?): RiskList =
        if (saved != null && saved.date > builtIn.date) saved else builtIn

    fun isOld(list: RiskList, today: LocalDate): Boolean =
        LocalDate.parse(list.date).daysUntil(today) > OLD_AFTER_DAYS
}

/** "26.10" is newer than "26.9". */
fun compareVersions(a: String, b: String): Int {
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
        if (d != 0) return d
    }
    return 0
}
