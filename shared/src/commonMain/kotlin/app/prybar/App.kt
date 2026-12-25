package app.prybar

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prybar.core.*
import app.prybar.resources.Res
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    data object Travel : Screen
    data class Pack(val trip: Trip) : Screen
    data object Off : Screen
    data object Clock : Screen
    data object Panic : Screen
    data object Changed : Screen
}

@Composable
fun App(phone: Phone, switchOff: Int = 0) = PrybarLook(remember { phone.calm }) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<RiskList?>(null) }
    var updating by remember { mutableStateOf(false) }
    var updateNote by remember { mutableStateOf<String?>(null) }
    val path = remember { mutableStateListOf<Screen>(Screen.Home) }
    var goingBack by remember { mutableStateOf(false) }
    val calm = LocalCalm.current
    val touch = LocalHapticFeedback.current
    val film = remember { Film() }
    val lock = remember { Lock(scope, calm, touch) }
    val stage = remember { Stage(lock) }
    // Remembers how far each screen was scrolled, until the next check.
    val places = rememberSaveableStateHolder()
    var checks by remember { mutableIntStateOf(0) }
    // The rating plays as a short scene, once for each check.
    var seen by remember { mutableStateOf(false) }
    // The phone's details and the answers live here, in memory, and are gone when the app closes.
    var read by remember { mutableStateOf<Facts?>(null) }
    var answers by remember { mutableStateOf<Facts?>(null) }
    // What the last update changed, and what you've ticked off. Also gone when the app closes.
    var changes by remember { mutableStateOf<Changes?>(null) }
    val ticks = remember { mutableStateSetOf<String>() }

    LaunchedEffect(Unit) {
        val builtIn = Lists.parse(Res.readBytes("files/known-risks.json").decodeToString())
        list = Lists.newest(builtIn, Lists.parseOrNull(phone.savedList()))
    }
    LaunchedEffect(Unit) { film.load() }
    val risks = list ?: return@PrybarLook Box(Modifier.fillMaxSize().background(Page))
    val old = Lists.isOld(risks, Clock.System.todayIn(TimeZone.currentSystemDefault()))
    val rater = remember(risks) { Rater(risks) }

    fun back() { if (path.size > 1) { goingBack = true; path.removeAt(path.lastIndex) } }
    fun open(screen: Screen) { goingBack = false; path.add(screen) }
    // The Home Screen button on Android goes straight to the switch-off steps.
    LaunchedEffect(switchOff) {
        if (switchOff > 0 && path.last() != Screen.Off) {
            while (path.size > 1) path.removeAt(path.lastIndex)
            open(Screen.Off)
        }
    }
    fun check() {
        while (path.size > 1) path.removeAt(path.lastIndex)
        read = null
        answers = null
        checks++
        seen = false
        open(Screen.Read)
        scope.launch {
            // Lets the lock shut and the lamp go round it, so the screen doesn't just flash by.
            val pause = launch { if (!calm) delay(1400) }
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
        changes = null
        scope.launch {
            updateNote = try {
                val text = phone.download(LIST_URL)
                val fresh = Lists.parseOrNull(text)
                when {
                    fresh == null -> "That list couldn't be read, so nothing was changed."
                    fresh.date <= risks.date -> "You already have the newest list."
                    else -> {
                        phone.saveList(text)
                        // The last question sets this, so a half-finished check doesn't count.
                        val done = answers?.takeIf { it.switchesOff != null }
                        val found = compare(risks, fresh, done ?: phone.read(fresh.grapheneosKeys), done != null)
                        list = fresh
                        changes = found
                        lineFor(found)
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
            updateNote?.let {
                Column {
                    Say(it, Modifier.padding(top = 4.dp, bottom = 6.dp), 15.sp, 550)
                    if (changes != null) QuietButton("See what changed") { open(Screen.Changed) }
                }
            }
        }
    }

    // Each screen keeps the facts it opened with, so it stays the same while it fades out.
    @Composable
    fun Screens(screen: Screen, showing: Boolean, window: Dp, narrow: Boolean) = when (screen) {
        Screen.Home -> Page(null, Foot("Check this phone", true, ::check), top = {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Say("Prybar", Modifier.alignByBaseline(), 20.sp, 650)
                Dim("by Kite", Modifier.alignByBaseline(), 16.sp)
            }
        }, window = window, showing = showing, below = { updateList() }) {
            Title(
                "How hard is this phone to force open?",
                Modifier.onGloballyPositioned { if (showing) stage.wordsAt = it.positionInRoot().y + stage.scroll() }.padding(bottom = 12.dp), if (narrow) 37.sp else 40.sp,
            )
            Dim("Nothing leaves this phone. No account, no\u00A0tracking.", size = 17.sp)
            val more = listOf("Travel" to Screen.Travel, "Passcode clock" to Screen.Clock, "Panic button" to Screen.Panic)
            if (LocalDensity.current.fontScale < 1.3f) Row(Modifier.padding(top = 18.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
                more.forEach { (label, to) -> SmallCell(label, Modifier.weight(1f).fillMaxHeight()) { open(to) } }
            } else Column(Modifier.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) {
                more.forEach { (label, to) -> SmallCell(label, Modifier.fillMaxWidth()) { open(to) } }
            }
        }

        Screen.Read -> {
            val facts = read
            Page(::back, Foot("Continue", facts != null) { if (path.last() == Screen.Read) open(Screen.Ask(0)) }, window = window, showing = showing) {
                Title(if (facts == null) "Reading this phone…" else "What Prybar read", Modifier.padding(bottom = 8.dp))
                if (facts != null) {
                    val rows = rowsFor(facts, rater.nameOf(facts), rater.groupOf(facts) != null)
                    rows.forEachIndexed { i, (name, value) ->
                        Column(Modifier.arrive(i, 80)) {
                            Fact(name, value)
                            Line(0.dp)
                        }
                    }
                    Dim("This is everything. Prybar can't see your photos, messages or passcode.", Modifier.arrive(rows.size, 80).padding(top = 16.dp))
                }
            }
        }

        is Screen.Ask -> {
            val asked = remember { questionsFor(read!!) }
            val question = remember { asked[screen.number](answers!!) }
            var chosen by remember { mutableStateOf<Int?>(null) }
            val end = screen.number == asked.lastIndex
            Page(::back, Foot(if (end) "See my rating" else "Next", chosen != null) {
                if (path.last() == screen) {
                    answers = question.options[chosen!!].second
                    if (end) {
                        updateNote = null
                        seen = false
                        while (path.size > 1) path.removeAt(path.lastIndex)
                        open(Screen.Rated)
                    } else open(Screen.Ask(screen.number + 1))
                }
            }, window = window, showing = showing) {
                Progress(screen.number, asked.size)
                Title(question.title, Modifier.padding(top = 16.dp, bottom = 20.dp))
                Column(Modifier.selectableGroup()) {
                    question.options.forEachIndexed { i, (label, _) ->
                        Option(label, chosen == i, Modifier.arrive(i, 120)) { if (chosen != i) lock.glint(); chosen = i }
                    }
                }
                Dim(question.hint, Modifier.arrive(question.options.size, 120).padding(top = 2.dp))
            }
        }

        Screen.Rated -> {
            val facts = remember { answers!! }
            val r = rater.rate(facts, old)
            val ratings = listOf("Switched off" to r.off, "Locked" to r.locked)
            var skipped by remember { mutableStateOf(false) }
            var caption by remember { mutableStateOf<String?>(null) }
            var picked by remember { mutableIntStateOf(if (seen) 1 else -1) }
            var landed by remember { mutableIntStateOf(if (seen) 2 else 0) }
            val acting = remember { mutableStateOf<Job?>(null) }
            // The lock acts out the first rating, then the second, and then the rest of the page comes in. A tap skips to the end.
            LaunchedEffect(showing, skipped, r.off, r.locked) {
                if (!showing) { stage.skip = null; return@LaunchedEffect }
                if (!seen && !skipped && !calm) {
                    stage.skip = { skipped = true }
                    lock.openTo(0f, 1f, 400f)
                    lock.show()
                    delay(420)
                    ratings.forEachIndexed { i, (label, rating) ->
                        caption = label
                        picked = i
                        // Eases back a little, so the same rating twice still moves twice.
                        if (i == 1 && r.off == r.locked && rating.openness > 0f) lock.openTo(rating.openness - .1f, 1f, 160f)
                        delay(380)
                        lock.act(rating)
                        landed = i + 1
                        delay(if (i == 0) 640 else 520)
                    }
                } else {
                    lock.openTo(r.locked.openness, .9f, if (skipped) 200f else 90f)
                    lock.show(r.locked)
                }
                stage.skip = null
                caption = null
                picked = 1
                landed = 2
                seen = true
            }
            val late by animateFloatAsState(if (seen) 1f else 0f, if (calm) tween(150) else tween(550, easing = CubicBezierEasing(.2f, .9f, .2f, 1f)))
            val lateIn = Modifier.graphicsLayer { alpha = late; translationY = (1 - late) * 22.dp.toPx() }
            Page(::back, Foot("Check again", true, ::check), top = {
                Dim(
                    r.name + if (facts.platform == Platform.IOS) ", iOS ${facts.os}" else if (facts.system == SystemState.GRAPHENEOS) ", GrapheneOS" else ", Android ${facts.os}",
                    Modifier.weight(1f).wrapContentWidth(Alignment.CenterHorizontally), 16.sp,
                )
            }, window = window, showing = showing) {
                Box(Modifier.fillMaxWidth(), Alignment.BottomStart) {
                    // Keeps room for two lines, so the tiles don't move. One sentence to a line.
                    Title("\n", Modifier.clearAndSetSemantics {}, heading = false)
                    Title(r.headline.replace(". ", ".\n"), lateIn)
                    AnimatedContent(
                        caption, Modifier.matchParentSize().clearAndSetSemantics {}, contentAlignment = Alignment.TopCenter,
                        transitionSpec = { (fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 5 }) togetherWith fadeOut(tween(180)) },
                    ) { words -> Box(Modifier.fillMaxSize(), Alignment.TopCenter) { if (words != null) Title(words, heading = false) } }
                }
                Tiles(ratings, picked, landed) { i ->
                    picked = i
                    acting.value?.cancel()
                    acting.value = scope.launch { lock.act(ratings[i].second) }
                }
                Column(lateIn) {
                    if (!r.onList) Say("Prybar has no public facts about this model yet, so it won't guess. The tips below still help.", Modifier.padding(top = 18.dp))
                    Heading(when (r.fixes.size) { 0 -> "Nothing you need to fix"; 1 -> "1 thing to improve"; else -> "${r.fixes.size} things to improve" })
                    r.fixes.forEach { fix -> LinkCell(helpFor(fix, facts).title) { open(Screen.HowTo(fix)) } }
                    if (r.extras.isNotEmpty()) {
                        Heading("Extra protection")
                        r.extras.forEach { fix -> LinkCell(helpFor(fix, facts).title) { open(Screen.HowTo(fix)) } }
                    }
                    if (r.findings.isNotEmpty()) LinkRow("Why this rating, with sources", Modifier.clip(RoundedCornerShape(20.dp)), 600) { open(Screen.Checked) }
                    Dim("Companies that break into phones keep their best tools secret. Prybar only knows what's public.", Modifier.padding(top = 14.dp, bottom = 12.dp))
                    updateList()
                }
            }
        }

        is Screen.HowTo -> {
            val help = remember { helpFor(screen.fix, answers ?: phone.basics) }
            val again = help.button == "Done, check again" && answers != null
            val clock = remember { screen.fix == Fix.LONGER_PASSCODE && Screen.Clock !in path }
            Page(::back, Foot(if (answers == null) "Done" else help.button, true) { if (path.last() == screen) { if (again) check() else back() } }, window = window, showing = showing) {
                Title(help.title, Modifier.padding(bottom = 10.dp), 37.sp)
                Say(help.why, Modifier.padding(bottom = 18.dp), color = Soft)
                Steps(help.steps, 120)
                if (clock) Box(Modifier.arrive(3, 120).padding(top = 12.dp)) { LinkCell("See how long codes last") { open(Screen.Clock) } }
                help.cost?.let {
                    Say("Good to know", Modifier.arrive(4, 120).padding(top = 16.dp, bottom = 2.dp), 15.sp, 650)
                    Dim(it, Modifier.arrive(4, 120))
                }
            }
        }

        Screen.Checked -> {
            val facts = remember { answers!! }
            Page(::back, Foot("Back to my rating", true) { if (path.last() == Screen.Checked) back() }, window = window, showing = showing) {
                val browser = LocalUriHandler.current
                Title("Why this rating", Modifier.padding(top = 6.dp, bottom = 8.dp))
                Dim("Links open in your browser.", Modifier.padding(bottom = 4.dp))
                rater.rate(facts, old).findings.forEachIndexed { i, finding ->
                    Report(finding, risks, browser, Modifier.arrive(i, 120).padding(top = 14.dp))
                }
            }
        }

        Screen.Travel -> Page(::back, Foot("Switch it off now", true) { if (path.last() == screen) open(Screen.Off) }, window = window, showing = showing) {
            Title("Handing your phone over?", Modifier.padding(bottom = 8.dp))
            Dim("Pick what's coming up for a short checklist. In a hurry? Go straight to the button.", Modifier.padding(bottom = 18.dp), 17.sp)
            Trip.entries.forEachIndexed { i, trip -> Box(Modifier.arrive(i, 120)) { LinkCell(trip.label) { open(Screen.Pack(trip)) } } }
        }

        is Screen.Pack -> Page(::back, Foot("Switch it off now", true) { if (path.last() == screen) open(Screen.Off) }, window = window, showing = showing) {
            Title(screen.trip.title, Modifier.padding(top = 6.dp, bottom = 16.dp))
            Plate {
                todosFor(screen.trip, phone.basics).forEachIndexed { i, todo ->
                    if (i > 0) Line(18.dp)
                    val key = "${screen.trip} ${todo.text}"
                    Tick(todo.text, todo.why, key in ticks) { if (!ticks.remove(key)) ticks.add(key); lock.tick() }
                }
            }
            Dim("Prybar doesn't save this. Your ticks are gone when you close the app.", Modifier.padding(top = 14.dp))
        }

        Screen.Off -> Page(::back, Foot("Got it", true) { if (path.last() == screen) back() }, window = window, showing = showing) {
            Title("Switch it off now", Modifier.padding(bottom = 6.dp))
            Dim("Off is stronger than locked.", Modifier.padding(bottom = 16.dp), 17.sp)
            Steps(offSteps(phone.basics), 60)
        }

        Screen.Clock -> {
            val fromFix = remember { path.any { it is Screen.HowTo } }
            Page(::back, Foot(if (fromFix) "Back" else "Use a longer passcode", true) {
                if (path.last() == screen) { if (fromFix) back() else open(Screen.HowTo(Fix.LONGER_PASSCODE)) }
            }, top = { Dim("Passcode clock", Modifier.weight(1f).wrapContentWidth(Alignment.CenterHorizontally), 16.sp) }, window = window, showing = showing) {
                PasscodeClock(phone.basics.platform == Platform.IOS, showing)
            }
        }

        Screen.Panic -> {
            val panic = remember { panicFor(phone.basics) }
            val links = LocalUriHandler.current
            val iphone = phone.basics.platform == Platform.IOS
            val add = phone.addWidget
            val foot = when {
                iphone -> Foot("Open Shortcuts", true) { runCatching { links.openUri(MAKE_SHORTCUT) } }
                add != null -> Foot("Add to Home Screen", true, add)
                else -> Foot("Got it", true) { if (path.last() == screen) back() }
            }
            Page(::back, foot, window = window, showing = showing) {
                Title("Panic button", Modifier.padding(bottom = 8.dp), 37.sp)
                Dim("A restart puts your phone back in its stronger state, until you unlock it.", size = 17.sp)
                Heading(panic.now)
                Steps(panic.nowSteps, 120)
                panic.nowNote?.let { Dim(it, Modifier.padding(top = 10.dp)) }
                Heading(panic.setUp)
                Steps(panic.setUpSteps, 200, panic.spots)
                if (iphone) Box(Modifier.padding(top = 14.dp)) { LinkCell("Try it") { runCatching { links.openUri(RUN_SHORTCUT) } } }
                if (add != null) {
                    Heading("On your Home Screen")
                    Dim("The button below adds a Prybar button that opens the switch-off steps at once.")
                }
                Dim(panic.note, Modifier.padding(top = if (iphone) 4.dp else 14.dp))
                if (iphone) {
                    Heading("Even quicker to reach")
                    Plate {
                        PANIC_PLACES.forEachIndexed { i, (place, where) ->
                            if (i > 0) Line()
                            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) { Say(place, weight = 650); Dim(where, Modifier.padding(top = 1.dp)) }
                        }
                    }
                }
                Dim(FIVE_PRESSES, Modifier.padding(top = 14.dp, bottom = 12.dp))
            }
        }

        Screen.Changed -> {
            val c = remember { changes!! }
            Page(::back, Foot("Done", true) { if (path.last() == screen) back() }, window = window, showing = showing) {
                val browser = LocalUriHandler.current
                Title("What changed", Modifier.padding(top = 6.dp, bottom = 8.dp))
                Dim("From the list of ${niceDate(c.from)} to ${niceDate(c.to)}.", Modifier.padding(bottom = 8.dp))
                rowsFor(c).forEachIndexed { i, (name, value) -> Column(Modifier.arrive(i, 80)) { Fact(name, value); Line(0.dp) } }
                if (c.before == null) Dim("Check this phone to see if your rating is different.", Modifier.padding(top = 14.dp))
                if (c.yours.isNotEmpty()) Heading("About your phone")
                c.yours.forEachIndexed { i, finding -> Report(finding, risks, browser, Modifier.arrive(i, 200).padding(bottom = 14.dp)) }
                if (c.gone.isNotEmpty()) {
                    Heading("No longer on the list")
                    c.gone.forEach { Dim(it.title, Modifier.padding(bottom = 6.dp), 17.sp) }
                }
            }
        }
    }

    CompositionLocalProvider(LocalStage provides stage) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Page)) {
            val tall = maxHeight.value
            val density = LocalDensity.current
            // The design is drawn on a 393 x 852 screen. Small screens and large text shrink the lock before the words.
            val fit = (minOf(tall / 852, maxWidth.value / 375) * if (density.fontScale < 1.3f) 1f else .62f).coerceIn(.45f, 1.2f)
            val bar = with(density) { WindowInsets.safeDrawing.getTop(this).toDp().value } + 48
            val words = with(density) { stage.wordsAt.toDp().value }.let { if (it > 0) it else tall * .63f }
            val screen = path.last()
            // Questions and steps need the room more than the lock does on a short screen.
            val less = if (tall < 740) .74f else 1f
            // A long phone name takes two lines in large text.
            val lower = if (density.fontScale < 1.3f) 0 else 40
            fun poseOf(y: Int, side: Int, from: Int, to: Int, push: Boolean = false) = (if (path.last() == Screen.Rated) fit else fit * less).let { Pose(y * it, side * it, from * it, to * it, push) }
            val pose = when (screen) {
                Screen.Home -> if (density.fontScale >= 1.3f) Pose((bar + words) / 2, ((words - bar) * 1.15f).coerceIn(90f, 400f), words * .64f, words * .97f) else Pose(words * .55f, minOf(words * .88f, maxWidth.value * 1.27f, 640f), words * .64f, words * .94f)
                Screen.Read -> poseOf(222, 372, 256, 417)
                is Screen.Ask -> poseOf(-22, 470, 36, 198)
                Screen.Rated -> poseOf(254 + lower, 378, 290 + lower, 426 + lower)
                is Screen.HowTo -> poseOf(150, 760, 119, 307, push = true)
                Screen.Travel -> poseOf(150, 560, 190, 330)
                Screen.Off -> poseOf(222, 372, 256, 417)
                Screen.Clock -> poseOf(236, 366, 266, 402)
                Screen.Panic -> poseOf(150, 760, 119, 307, push = true)
                Screen.Checked, is Screen.Pack, Screen.Changed -> null
            }
            fun windowOf(screen: Screen): Dp {
                val start = when (screen) {
                    Screen.Home -> return if (density.fontScale < 1.3f) (tall * .25f).dp else 60.dp
                    Screen.Read -> 392
                    is Screen.Ask -> 212
                    Screen.Rated -> 400 + lower
                    is Screen.HowTo -> 302
                    Screen.Travel -> 330
                    Screen.Off -> 380
                    Screen.Clock -> 384
                    Screen.Panic -> 302
                    Screen.Checked, is Screen.Pack, Screen.Changed -> 0
                }
                return (start * (if (screen == Screen.Rated) fit else fit * less) - bar).coerceAtLeast(0f).dp
            }
            val rating = remember(answers, risks, old) { answers?.let { rater.rate(it, old) } }

            LaunchedEffect(pose) { pose?.let(lock::place) }
            LaunchedEffect(screen, film.ready) {
                if (!film.ready) return@LaunchedEffect
                lock.breathe(screen == Screen.Home)
                when (screen) {
                    Screen.Home -> { lock.show(); lock.warm(.7f); lock.lampOff(false); lock.openTo(.47f, .8f, 40f) }
                    Screen.Read -> { lock.show(); lock.shut(); if (read == null) lock.lampOn() }
                    is Screen.Ask -> { lock.show(); lock.lampOff(false); lock.openTo(0f, 1f, 400f) }
                    Screen.Rated -> { lock.warm(1f); lock.lampOff(false) }
                    is Screen.HowTo -> { lock.warm(.8f); rating.let { lock.show(it?.locked); lock.openTo(it?.locked?.openness ?: .6f, .9f, 60f) } }
                    Screen.Travel -> { lock.show(); lock.warm(.8f); lock.lampOff(false); lock.openTo(.6f, .9f, 60f) }
                    Screen.Off -> { lock.show(); lock.lampOff(false); lock.shut() }
                    Screen.Clock -> lock.lampOff(false)
                    Screen.Panic -> { lock.show(); lock.warm(.8f); lock.lampOff(false); lock.openTo(.6f, .9f, 60f) }
                    Screen.Checked, is Screen.Pack, Screen.Changed -> lock.hide()
                }
            }
            LaunchedEffect(read != null) { if (read != null) lock.lampOff(true) }
            val lamp = screen == Screen.Home || screen == Screen.Read || screen is Screen.Ask
            LaunchedEffect(lamp, film.ready) { if (film.ready) film.loadLamp(lamp && !calm) }
            val rests = when (screen) {
                Screen.Home -> setOf(17, 18, 19, 20)
                Screen.Rated, is Screen.HowTo -> listOfNotNull(rating?.off, rating?.locked).map { (it.openness * 40).roundToInt() }.toSet().ifEmpty { setOf(24) }
                Screen.Travel, Screen.Panic -> setOf(24)
                else -> setOf(0)
            }
            LaunchedEffect(rests, film.ready) { if (film.ready) film.sharpen(rests) }

            Backdrop(film, stage, shaded = screen is Screen.Ask || screen is Screen.HowTo || screen == Screen.Panic)

            AnimatedContent(
                screen,
                transitionSpec = {
                    val from = if (goingBack) -1 else 1
                    if (calm) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    else {
                        val ease = CubicBezierEasing(.2f, .9f, .2f, 1f)
                        val rise = with(density) { 24.dp.roundToPx() }
                        val leave = with(density) { 14.dp.roundToPx() }
                        (fadeIn(tween(500, 80, ease)) + slideInVertically(tween(500, 80, ease)) { from * rise }) togetherWith
                            (fadeOut(tween(170, easing = EaseIn)) + slideOutVertically(tween(170, easing = EaseIn)) { -from * leave })
                    }
                },
            ) { shown ->
                val key = remember { "$checks $shown" }
                places.SaveableStateProvider(key) { Screens(shown, shown == path.last(), windowOf(shown), maxWidth < 390.dp) }
            }
            stage.skip?.let { skip ->
                Box(Modifier.fillMaxSize().padding(top = bar.dp).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); skip() } })
            }
            FootButton(stage)
            Lights(remember { lightsFor(phone.basics) }, screen == Screen.Off)
        }
    }
}

/** One public report, with its sources. */
@Composable
private fun Report(finding: Finding, risks: RiskList, browser: UriHandler, modifier: Modifier) = Plate(modifier) {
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

/** The two ratings. Tapping one makes the lock show it. */
@Composable
private fun Tiles(ratings: List<Pair<String, Rating>>, picked: Int, landed: Int, pick: (Int) -> Unit) {
    val tile: @Composable (Int, Modifier) -> Unit = { i, modifier ->
        val (label, rating) = ratings[i]
        val calm = LocalCalm.current
        val source = remember { MutableInteractionSource() }
        val outline by animateFloatAsState(if (picked == i) 1f else 0f, if (calm) tween(150) else spring(.7f, 400f))
        val word by animateFloatAsState(if (landed > i) 1f else 0f, if (calm) tween(150) else spring(.6f, 300f))
        Column(
            modifier.press(source).plate(24.dp, Tile)
                .drawWithContent {
                    drawContent()
                    val line = 1.5.dp.toPx()
                    drawRoundRect(Ink, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(24.dp.toPx() - line / 2), Stroke(line), (outline * .8f).coerceIn(0f, 1f))
                }
                .selectable(picked == i, source, LocalIndication.current, role = Role.Button) { pick(i) }
                .semantics { contentDescription = "$label: ${rating.word}" }
                .heightIn(min = 94.dp).padding(horizontal = 18.dp, vertical = 13.dp),
            Arrangement.Center,
        ) {
            Dim(label, Modifier.clearAndSetSemantics {})
            Title(
                rating.word,
                Modifier.clearAndSetSemantics {}.padding(top = 4.dp).graphicsLayer { alpha = word.coerceIn(0f, 1f); translationY = (1 - word) * 10.dp.toPx() },
                28.sp, when (rating) { Rating.HOLDS -> Ink; Rating.UNSURE -> Soft; else -> Ember }, heading = false, weight = 650,
            )
        }
    }
    // Large text needs the full width for each word.
    if (LocalDensity.current.fontScale < 1.3f) Row(Modifier.padding(top = 18.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
        repeat(2) { tile(it, Modifier.weight(1f).fillMaxHeight()) }
    } else Column(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
        repeat(2) { tile(it, Modifier.fillMaxWidth()) }
    }
}
