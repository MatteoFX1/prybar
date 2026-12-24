package app.prybar

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prybar.core.*
import app.prybar.resources.Res
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

private sealed interface Screen {
    data object Home : Screen
    data object Read : Screen
    data class Ask(val number: Int) : Screen
    data object Rated : Screen
    data class HowTo(val fix: Fix) : Screen
    data object Checked : Screen
}

@Composable
fun App(phone: Phone) = PrybarLook {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<RiskList?>(null) }
    var updating by remember { mutableStateOf(false) }
    var updateNote by remember { mutableStateOf<String?>(null) }
    val path = remember { mutableStateListOf<Screen>(Screen.Home) }
    // The phone's details and the answers live here, in memory, and are gone when the app closes.
    var read by remember { mutableStateOf<Facts?>(null) }
    var answers by remember { mutableStateOf<Facts?>(null) }

    LaunchedEffect(Unit) {
        val builtIn = Lists.parse(Res.readBytes("files/known-risks.json").decodeToString())
        list = Lists.newest(builtIn, Lists.parseOrNull(phone.savedList()))
    }
    val risks = list ?: return@PrybarLook Page(null, {}) {}
    val old = Lists.isOld(risks, Clock.System.todayIn(TimeZone.currentSystemDefault()))
    val rater = remember(risks) { Rater(risks) }

    fun back() { if (path.size > 1) path.removeAt(path.lastIndex) }
    fun check() {
        while (path.size > 1) path.removeAt(path.lastIndex)
        read = null
        answers = null
        path.add(Screen.Read)
        scope.launch {
            val facts = phone.read(risks.grapheneosKeys)
            read = facts
            answers = facts
        }
    }
    fun update() {
        if (updating) return
        updating = true
        updateNote = null
        scope.launch {
            updateNote = try {
                val text = phone.download(LIST_URL)
                val fresh = Lists.parseOrNull(text)
                when {
                    fresh == null -> "That list couldn't be read, so nothing was changed."
                    fresh.date <= risks.date -> "You already have the newest list."
                    else -> {
                        phone.saveList(text)
                        val before = answers?.let { rater.rate(it, old) }
                        val after = answers?.let { Rater(fresh).rate(it) }
                        list = fresh
                        when {
                            before == null || path.last() != Screen.Rated -> "Updated to the list from ${niceDate(fresh.date)}."
                            before.off == after?.off && before.locked == after.locked -> "Updated. Your rating is the same."
                            else -> "Updated. Your rating has changed."
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Couldn't get the list. Check your connection and try again."
            }
            updating = false
        }
    }

    BackHandler(path.size > 1) { back() }

    val updateList: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            Dim("Based on public reports up to ${niceDate(risks.date)}." + if (old) " This list is old, so update it before you trust a good rating." else "")
            updateNote?.let { Say(it, Modifier.padding(top = 6.dp), 15.sp, 600) }
        }
        QuietButton(if (updating) "Updating…" else "Update list", enabled = !updating, onClick = ::update)
    }

    when (val screen = path.last()) {
        Screen.Home -> Page(null, buttons = {
            MainButton("Check this phone", onClick = ::check)
        }) {
            Row(Modifier.padding(bottom = 18.dp), Arrangement.spacedBy(6.dp)) {
                Title("Prybar", Modifier.alignByBaseline(), 22.sp)
                Dim("by Kite", Modifier.alignByBaseline())
            }
            Door(Rating.HOLDS, Modifier.fillMaxWidth().aspectRatio(1.15f))
            Title("How hard is this phone to force open?", Modifier.padding(top = 24.dp, bottom = 12.dp), 32.sp)
            Dim("Nothing leaves this phone. No account, no tracking.", Modifier.padding(bottom = 22.dp))
            updateList()
        }

        Screen.Read -> {
            val facts = read
            Page(::back, buttons = {
                MainButton("Continue", enabled = facts != null) { path.add(Screen.Ask(0)) }
            }) {
                Title(if (facts == null) "Reading this phone…" else "What Prybar read", Modifier.padding(bottom = 12.dp))
                if (facts != null) {
                    rowsFor(facts, rater.nameOf(facts), rater.groupOf(facts) != null).forEach { (name, value) -> Fact(name, value) }
                    Dim("This is everything. Prybar can't see your photos, messages or passcode.", Modifier.padding(top = 18.dp))
                }
            }
        }

        is Screen.Ask -> {
            val asked = remember(read) { questionsFor(read!!) }
            val question = asked[screen.number](answers!!)
            var chosen by remember(screen.number) { mutableStateOf<Int?>(null) }
            Page(::back, buttons = {
                MainButton(if (screen.number == asked.lastIndex) "See my rating" else "Next", enabled = chosen != null) {
                    answers = question.options[chosen!!].second
                    if (screen.number == asked.lastIndex) {
                        updateNote = null
                        while (path.size > 1) path.removeAt(path.lastIndex)
                        path.add(Screen.Rated)
                    } else path.add(Screen.Ask(screen.number + 1))
                }
            }) {
                Dim("Question ${screen.number + 1} of ${asked.size}")
                Title(question.title, Modifier.padding(top = 8.dp, bottom = 18.dp))
                question.options.forEachIndexed { i, (label, _) -> Option(label, chosen == i) { chosen = i } }
                Dim(question.hint, Modifier.padding(top = 8.dp))
            }
        }

        Screen.Rated -> {
            val facts = answers!!
            val r = rater.rate(facts, old)
            Page(::back, buttons = { MainButton("Check again", onClick = ::check) }) {
                Dim(r.name + if (facts.platform == Platform.IOS) ", iOS ${facts.os}" else if (facts.system == SystemState.GRAPHENEOS) ", GrapheneOS" else ", Android ${facts.os}")
                Title(r.headline, Modifier.padding(top = 6.dp, bottom = 18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    listOf(r.off to "Switched off", r.locked to "Locked").forEach { (rating, label) ->
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                            Door(rating, Modifier.fillMaxWidth().aspectRatio(1 / 1.12f))
                            Title(rating.word, Modifier.padding(top = 10.dp), 21.sp)
                            Dim(label)
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                if (!r.onList) Say("Prybar has no public facts about this model yet, so it won't guess. The tips below still help.", Modifier.padding(bottom = 14.dp))
                Say(
                    when (r.fixes.size) { 0 -> "Nothing you need to fix"; 1 -> "1 thing to improve"; else -> "${r.fixes.size} things to improve" },
                    Modifier.padding(bottom = 4.dp), 19.sp, 700,
                )
                r.fixes.forEach { fix -> LinkRow(helpFor(fix, facts).title) { path.add(Screen.HowTo(fix)) } }
                if (r.extras.isNotEmpty()) {
                    Say("Extra protection", Modifier.padding(top = 24.dp, bottom = 4.dp), 19.sp, 700)
                    r.extras.forEach { fix -> LinkRow(helpFor(fix, facts).title) { path.add(Screen.HowTo(fix)) } }
                }
                if (r.findings.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    LinkRow("Why this rating, with sources", 600) { path.add(Screen.Checked) }
                }
                Dim("Companies that break into phones keep their best tools secret. Prybar only knows what's public.", Modifier.padding(top = 18.dp, bottom = 14.dp))
                updateList()
            }
        }

        is Screen.HowTo -> {
            val help = helpFor(screen.fix, answers!!)
            val again = help.button == "Done, check again"
            Page(::back, buttons = { MainButton(help.button) { if (again) check() else back() } }) {
                Title(help.title, Modifier.padding(bottom = 12.dp))
                Say(help.why, Modifier.padding(bottom = 14.dp))
                Steps(help.steps)
                help.cost?.let {
                    Say("Good to know", Modifier.padding(top = 18.dp, bottom = 2.dp), 15.sp, 700)
                    Dim(it)
                }
            }
        }

        Screen.Checked -> Page(::back, buttons = {}) {
            val browser = LocalUriHandler.current
            Title("Why this rating", Modifier.padding(bottom = 6.dp))
            Dim("Links open in your browser.", Modifier.padding(bottom = 10.dp))
            rater.rate(answers!!, old).findings.forEach { finding ->
                Say(finding.title, Modifier.padding(top = 18.dp), weight = 700)
                Say(finding.text, Modifier.padding(top = 4.dp), 16.sp)
                Dim(finding.strength.words, Modifier.padding(top = 6.dp))
                finding.sources.mapNotNull { risks.sources[it] }.forEach { source ->
                    LinkRow(source.title + (source.date?.let { ", ${niceDate(it)}" } ?: "")) { runCatching { browser.openUri(source.url) } }
                }
            }
        }
    }
}
