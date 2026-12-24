package app.prybar

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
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
import kotlinx.coroutines.delay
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
fun App(phone: Phone) = PrybarLook(remember { phone.calm }) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<RiskList?>(null) }
    var updating by remember { mutableStateOf(false) }
    var updateNote by remember { mutableStateOf<String?>(null) }
    val path = remember { mutableStateListOf<Screen>(Screen.Home) }
    var goingBack by remember { mutableStateOf(false) }
    val stage = remember { Stage() }
    // Remembers how far each screen was scrolled, until the next check.
    val places = rememberSaveableStateHolder()
    var checks by remember { mutableIntStateOf(0) }
    // The last rating, so a check after a fix shows the gap closing.
    var last by remember { mutableStateOf<Pair<Rating, Rating>?>(null) }
    // The phone's details and the answers live here, in memory, and are gone when the app closes.
    var read by remember { mutableStateOf<Facts?>(null) }
    var answers by remember { mutableStateOf<Facts?>(null) }

    LaunchedEffect(Unit) {
        val builtIn = Lists.parse(Res.readBytes("files/known-risks.json").decodeToString())
        list = Lists.newest(builtIn, Lists.parseOrNull(phone.savedList()))
    }
    val risks = list ?: return@PrybarLook Box(Modifier.fillMaxSize().background(Page))
    val old = Lists.isOld(risks, Clock.System.todayIn(TimeZone.currentSystemDefault()))
    val rater = remember(risks) { Rater(risks) }

    fun back() { if (path.size > 1) { goingBack = true; path.removeAt(path.lastIndex) } }
    fun open(screen: Screen) { goingBack = false; path.add(screen) }
    fun check() {
        while (path.size > 1) path.removeAt(path.lastIndex)
        answers?.let { a -> rater.rate(a, old).let { last = it.off to it.locked } }
        read = null
        answers = null
        checks++
        open(Screen.Read)
        scope.launch {
            // Lets the lock close and the light pass once, so the screen doesn't just flash by.
            val pause = launch { if (!phone.calm) delay(900) }
            val facts = phone.read(risks.grapheneosKeys)
            pause.join()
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
        val reports: @Composable (Modifier) -> Unit = { Dim("Based on public reports up to ${niceDate(risks.date).replace(' ', '\u00A0')}." + if (old) " This list is old, so update it before you trust a good rating." else "", it) }
        val button: @Composable () -> Unit = { QuietButton(if (updating) "Updating…" else "Update list", enabled = !updating, onClick = ::update) }
        if (LocalDensity.current.fontScale < 1.3f) Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            reports(Modifier.weight(1f))
            button()
        } else {
            reports(Modifier)
            button()
        }
        Box(Modifier.fillMaxWidth().animateContentSize().semantics { liveRegion = LiveRegionMode.Polite }) {
            updateNote?.let { Say(it, Modifier.padding(top = 4.dp, bottom = 6.dp), 15.sp, 550) }
        }
    }

    // Each screen keeps the facts it opened with, so it stays the same while it fades out.
    @Composable
    fun Screens(screen: Screen, showing: Boolean, askWindow: Float, fixWindow: Float) = when (screen) {
        Screen.Home -> Page(null, top = {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Say("Prybar", Modifier.alignByBaseline(), 20.sp, 650)
                Dim("by Kite", Modifier.alignByBaseline(), 16.sp)
            }
        }, window = 230.dp, low = true, showing = showing, buttons = {
            MainButton("Check this phone", onClick = ::check)
        }) {
            Title(
                "How hard is this phone to force open?",
                Modifier.onGloballyPositioned { if (showing) stage.wordsAt = it.positionInRoot().y + stage.scroll() }.padding(bottom = 12.dp), 38.sp,
            )
            Dim("Nothing leaves this phone. No account, no\u00A0tracking.", Modifier.padding(bottom = 14.dp), 17.sp)
            updateList()
        }

        Screen.Read -> {
            val facts = read
            Page(::back, window = askWindow.dp, showing = showing, buttons = {
                MainButton("Continue", enabled = facts != null) { open(Screen.Ask(0)) }
            }) {
                Title(if (facts == null) "Reading this phone…" else "What Prybar read", Modifier.padding(bottom = 18.dp))
                if (facts != null) {
                    Plate(Modifier.arrive(0, 150)) {
                        rowsFor(facts, rater.nameOf(facts), rater.groupOf(facts) != null).forEachIndexed { i, (name, value) ->
                            if (i > 0) Line()
                            Fact(name, value, Modifier.arrive(i, 250))
                        }
                    }
                    Dim("This is everything. Prybar can't see your photos, messages or passcode.", Modifier.arrive(6, 300).padding(top = 16.dp))
                }
            }
        }

        is Screen.Ask -> {
            val asked = remember { questionsFor(read!!) }
            val question = remember { asked[screen.number](answers!!) }
            var chosen by remember { mutableStateOf<Int?>(null) }
            Page(::back, window = askWindow.dp, showing = showing, buttons = {
                MainButton(if (screen.number == asked.lastIndex) "See my rating" else "Next", enabled = chosen != null) {
                    if (!showing) return@MainButton
                    answers = question.options[chosen!!].second
                    if (screen.number == asked.lastIndex) {
                        updateNote = null
                        while (path.size > 1) path.removeAt(path.lastIndex)
                        open(Screen.Rated)
                    } else open(Screen.Ask(screen.number + 1))
                }
            }) {
                Dim("Question ${screen.number + 1} of ${asked.size}", size = 17.sp)
                Title(question.title, Modifier.padding(top = 6.dp, bottom = 22.dp))
                question.options.forEachIndexed { i, (label, _) -> Option(label, exampleOf(label), chosen == i, Modifier.arrive(i, 120)) { if (chosen != i) stage.glints++; chosen = i } }
                Dim(question.hint, Modifier.arrive(question.options.size, 120).padding(top = 6.dp))
            }
        }

        Screen.Rated -> {
            val facts = remember { answers!! }
            val r = rater.rate(facts, old)
            val before = remember { last }
            Page(::back, top = {
                Dim(
                    r.name + if (facts.platform == Platform.IOS) ", iOS ${facts.os}" else if (facts.system == SystemState.GRAPHENEOS) ", GrapheneOS" else ", Android ${facts.os}",
                    Modifier.weight(1f).wrapContentWidth(Alignment.CenterHorizontally), 16.sp,
                )
            }, showing = showing, buttons = { MainButton("Check again", onClick = ::check) }) {
                // One sentence to a line.
                Title(r.headline.replace(". ", ".\n"), Modifier.padding(top = 6.dp, bottom = 20.dp), 36.sp)
                RatingCard(r.off, "Switched off", before?.first, 420)
                Spacer(Modifier.height(10.dp))
                RatingCard(r.locked, "Locked", before?.second, 900)
                if (!r.onList) Say("Prybar has no public facts about this model yet, so it won't guess. The tips below still help.", Modifier.padding(top = 20.dp))
                Heading(when (r.fixes.size) { 0 -> "Nothing you need to fix"; 1 -> "1 thing to improve"; else -> "${r.fixes.size} things to improve" })
                if (r.fixes.isNotEmpty()) Links(r.fixes.map { fix -> helpFor(fix, facts).title to { open(Screen.HowTo(fix)) } })
                if (r.extras.isNotEmpty()) {
                    Heading("Extra protection")
                    Links(r.extras.map { fix -> helpFor(fix, facts).title to { open(Screen.HowTo(fix)) } })
                }
                if (r.findings.isNotEmpty()) {
                    Spacer(Modifier.height(26.dp))
                    Links(listOf("Why this rating, with sources" to { open(Screen.Checked) }))
                }
                Dim("Companies that break into phones keep their best tools secret. Prybar only knows what's public.", Modifier.padding(top = 20.dp, bottom = 12.dp))
                updateList()
            }
        }

        is Screen.HowTo -> {
            val help = remember { helpFor(screen.fix, answers!!) }
            val again = help.button == "Done, check again"
            Page(::back, window = fixWindow.dp, showing = showing, buttons = { MainButton(help.button) { if (again) check() else back() } }) {
                Title(help.title, Modifier.padding(bottom = 10.dp), 36.sp)
                Say(help.why, Modifier.padding(bottom = 20.dp), color = Soft)
                Steps(help.steps, 150)
                help.cost?.let {
                    Say("Good to know", Modifier.padding(top = 20.dp, bottom = 2.dp), 15.sp, 650)
                    Dim(it)
                }
            }
        }

        Screen.Checked -> {
            val facts = remember { answers!! }
            Page(::back, showing = showing, buttons = {}) {
                val browser = LocalUriHandler.current
                Title("Why this rating", Modifier.padding(top = 6.dp, bottom = 6.dp))
                Dim("Links open in your browser.")
                rater.rate(facts, old).findings.forEachIndexed { i, finding ->
                    Plate(Modifier.arrive(i, 120).padding(top = 14.dp)) {
                        Column(Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 14.dp)) {
                            Say(finding.title, weight = 650)
                            Say(finding.text, Modifier.padding(top = 4.dp), 16.sp)
                            Dim(finding.strength.words, Modifier.padding(top = 8.dp))
                        }
                        finding.sources.mapNotNull { risks.sources[it] }.forEach { source ->
                            Line()
                            LinkRow(source.title + (source.date?.let { ", ${niceDate(it).replace(' ', '\u00A0')}" } ?: "")) { runCatching { browser.openUri(source.url) } }
                        }
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalStage provides stage) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Page)) {
            val wide = minOf(maxWidth.value, 560f)
            val tall = maxHeight.value
            // With large text the words need the room more than the lock does.
            val roomy = LocalDensity.current.fontScale < 1.3f
            val askWindow = if (roomy) ((tall - 640) * .5f).coerceIn(0f, 118f) else 0f
            val fixWindow = if (roomy) ((tall - 600) * .8f).coerceIn(0f, 190f) else 60f
            val words = with(LocalDensity.current) { stage.wordsAt.toDp().value }.let { if (it > 0) it else tall * .6f }
            val screen = path.last()
            val weak = screen is Screen.HowTo && rater.rate(answers!!, old).let { r -> listOf(r.off, r.locked).any { it == Rating.SOME_GIVE || it == Rating.OPENS } }
            val pose = when (screen) {
                Screen.Home -> (words * .56f).let { y -> Pose(y, minOf(.61f * wide, .77f * y), .055f, words - 130, words - 6) }
                Screen.Read -> Pose(20f, .8f * wide, 0f, askWindow - 40, askWindow + 170)
                is Screen.Ask -> Pose(askWindow - 238, 1.05f * wide, .055f, askWindow - 24, askWindow + 138)
                is Screen.HowTo -> Pose(fixWindow * .5f + 55, .7f * wide + fixWindow * .3f, if (weak) .16f else 0f, fixWindow, fixWindow + 130)
                Screen.Rated, Screen.Checked -> Pose(-1.3f * wide, .8f * wide, 0f, 0f, 1f, shown = 0f)
            }
            Backdrop(pose, screen == Screen.Home, screen == Screen.Read, read == null, stage)

            val calm = LocalCalm.current
            AnimatedContent(
                screen,
                transitionSpec = {
                    val from = if (goingBack) -1 else 1
                    val enter = fadeIn(tween(300, 110))
                    val exit = fadeOut(tween(130))
                    if (calm) enter togetherWith exit
                    else (enter + slideInVertically(tween(480, 60, CubicBezierEasing(.2f, .8f, .2f, 1f))) { from * it / 14 }) togetherWith (exit + slideOutVertically(tween(200)) { -from * it / 40 })
                },
            ) { shown ->
                val key = remember { "$checks $shown" }
                places.SaveableStateProvider(key) { Screens(shown, shown == path.last(), askWindow, fixWindow) }
            }
        }
    }
}

@Composable
private fun Links(links: List<Pair<String, () -> Unit>>) = Plate {
    links.forEachIndexed { i, (text, go) ->
        if (i > 0) Line()
        LinkRow(text, onClick = go)
    }
}

/** What a kind of passcode looks like, shown next to the answer. */
private fun exampleOf(answer: String) = when (answer) {
    "4 digits" -> "••••"
    "6 digits" -> "••••••"
    "Longer number", "Only numbers" -> "•••••••••••"
    "Letters and numbers" -> "k7m2xq"
    else -> null
}
