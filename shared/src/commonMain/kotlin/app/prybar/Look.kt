package app.prybar

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.prybar.resources.Res
import app.prybar.resources.instrument_sans
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.Font

// Steel is always dark. Orange is kept for one thing: light coming through a weak lock.
val Page = Color(0xFF101214)
val Ink = Color(0xFFF1F2F3)
val Soft = Color(0xFFA5ABB1)
val Ember = Color(0xFFFF8038)
private val Cell = listOf(Color(0xFF24282C), Color(0xFF1A1D20))
val Tile = listOf(Color(0xFF212529), Color(0xFF181B1E))
private val Bright = listOf(Color(0xFFF7F8F9), Color(0xFFC6CBD0))

class Fonts(val text: FontFamily, val title: FontFamily)
val LocalFonts = staticCompositionLocalOf { Fonts(FontFamily.Default, FontFamily.Default) }

/** True when the phone is set to reduce motion. Everything then appears in its final place. */
val LocalCalm = staticCompositionLocalOf { false }

@Composable
fun PrybarLook(calm: Boolean, content: @Composable () -> Unit) {
    @Composable fun sans(weight: Int, width: Float) = Font(
        Res.font.instrument_sans, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    )
    val fonts = Fonts(
        text = FontFamily(sans(400, 100f), sans(550, 100f), sans(650, 100f)),
        title = FontFamily(sans(600, 88f), sans(650, 88f)),
    )
    CompositionLocalProvider(LocalCalm provides calm, LocalFonts provides fonts, content = content)
}

@Composable
fun Say(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 17.sp, weight: Int = 400,
    color: Color = Ink, align: TextAlign = TextAlign.Start,
) = BasicText(
    text, modifier,
    TextStyle(color = color, fontSize = size, lineHeight = 1.4.em, fontWeight = FontWeight(weight), fontFamily = LocalFonts.current.text, textAlign = align),
)

@Composable
fun Dim(text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp) = Say(text, modifier, size, color = Soft)

@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: TextUnit = 35.sp, color: Color = Ink, heading: Boolean = true, weight: Int = 600) = BasicText(
    text.keepLastTwo(), if (heading) modifier.semantics { heading() } else modifier,
    TextStyle(color = color, fontSize = size, lineHeight = 1.06.em, letterSpacing = (-0.025).em, fontWeight = FontWeight(weight), fontFamily = LocalFonts.current.title),
)

/** Stops one short word being left alone on the last line. */
private fun String.keepLastTwo(): String {
    val at = lastIndexOf(' ')
    return if (at < 0 || length - lastIndexOf(' ', at - 1) > 16) this else replaceRange(at, at + 1, "\u00A0")
}

/** A piece of machined metal: a soft gradient with light caught along its top edge. The lock's orange light falls on it too. */
@Composable
fun Modifier.plate(round: Dp, colours: List<Color> = Cell): Modifier {
    val lock = LocalStage.current.lock
    return clip(RoundedCornerShape(round)).drawBehind {
        drawRect(Brush.verticalGradient(colours))
        rim(round, Color(0x24FFFFFF))
        val spill = lock.spill()
        if (spill > 0f) {
            drawRect(Brush.verticalGradient(listOf(Color(0x14FF6A1E), Color(0x00FF6A1E)), 0f, size.height * .55f), alpha = spill)
            rim(round, Color(0xB0FF8A42), spill)
        }
    }
}

/** Light along the top edge, running out as the corners turn down. */
fun DrawScope.rim(round: Dp, color: Color, alpha: Float = 1f) {
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), 0f, round.toPx() * .9f), Offset(line / 2, line / 2), Size(size.width - line, size.height),
        CornerRadius(round.toPx() - line / 2), alpha, Stroke(line),
    )
}

/** Shrinks a little under your finger. */
@Composable
fun Modifier.press(source: MutableInteractionSource): Modifier {
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down && !LocalCalm.current) .97f else 1f, spring(.6f, 700f))
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Slides up into place, each item just after the one above it. */
@Composable
fun Modifier.arrive(order: Int, wait: Int = 0): Modifier {
    if (LocalCalm.current) return this
    val here = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(wait + order * 50L); here.animateTo(1f, tween(500, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))) }
    return graphicsLayer { alpha = here.value; translationY = (1 - here.value) * 24.dp.toPx() }
}

/** The button at the bottom. It stays put from screen to screen, and only its words change. */
class Foot(val text: String, val enabled: Boolean, val onClick: () -> Unit)

/**
 * Every screen: content that scrolls behind the button.
 * [window] is the space left at the top so you can see the lock. [below] sits under the button.
 */
@Composable
fun Page(
    onBack: (() -> Unit)?, foot: Foot, top: @Composable RowScope.() -> Unit = {}, window: Dp = 0.dp, showing: Boolean = true,
    below: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    val stage = LocalStage.current
    val scroll = rememberScrollState()
    LaunchedEffect(showing) { if (showing) { stage.scroll = { scroll.value }; if (below == null) stage.footLift = 0 } }
    SideEffect { if (showing) stage.foot = foot }
    val button = with(LocalDensity.current) { stage.footHeight.toDp() }
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = if (onBack == null) 24.dp else 12.dp, end = if (onBack == null) 24.dp else 60.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                    Alignment.Center,
                ) { Arrow(Ink, 11.dp, 19.dp, back = true) }
                top()
            }
            BoxWithConstraints(Modifier.weight(1f).fadeTop { scroll.value > 0 }) {
                Column(
                    Modifier.verticalScroll(scroll).heightIn(min = maxHeight).padding(start = 24.dp, end = 24.dp, bottom = 20.dp + if (below == null) button else 0.dp),
                    if (below != null) Arrangement.Bottom else Arrangement.Top,
                ) {
                    Spacer(Modifier.height(window))
                    content()
                }
            }
            if (below != null) {
                Spacer(Modifier.height(button))
                Column(Modifier.fillMaxWidth().onSizeChanged { if (showing) stage.footLift = it.height }.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), content = below)
            }
        }
    }
}

/** Content fades out under the top bar instead of being cut off. */
private fun Modifier.fadeTop(moved: () -> Boolean) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val edge = 22.dp.toPx()
    if (moved()) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, edge), size = Size(size.width, edge), blendMode = BlendMode.DstIn)
}

@Composable
fun Arrow(color: Color, width: Dp, height: Dp, back: Boolean = false) = Canvas(Modifier.size(width, height)) {
    val inset = 1.2.dp.toPx()
    val tip = if (back) inset else size.width - inset
    val open = size.width - tip
    drawPath(
        Path().apply { moveTo(open, inset); lineTo(tip, size.height / 2); lineTo(open, size.height - inset) }, color,
        style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

@Composable
fun BoxScope.FootButton(stage: Stage) {
    val foot = stage.foot ?: return
    val calm = LocalCalm.current
    val lift by animateFloatAsState(stage.footLift.toFloat(), if (calm) snap() else spring(.75f, 260f))
    val shade by animateFloatAsState(if (stage.footLift > 0) 0f else 1f, tween(300))
    Box(
        Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = -lift }.fillMaxWidth()
            .drawBehind { drawRect(Brush.verticalGradient(0f to Page.copy(alpha = 0f), .36f to Page), alpha = shade) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        Alignment.Center,
    ) {
        Box(Modifier.widthIn(max = 560.dp).onSizeChanged { stage.footHeight = it.height }.padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 8.dp)) { MainButton(foot) }
    }
}

@Composable
private fun MainButton(foot: Foot) {
    val calm = LocalCalm.current
    val source = remember { MutableInteractionSource() }
    val lit by animateFloatAsState(if (foot.enabled) 1f else 0f, tween(if (calm) 0 else 300))
    // A glint crosses the button once when it becomes ready.
    val shine = remember { Animatable(1f) }
    var wasReady by remember { mutableStateOf(foot.enabled) }
    LaunchedEffect(foot.enabled) {
        val justReady = foot.enabled && !wasReady
        wasReady = foot.enabled
        if (justReady && !calm) { shine.snapTo(0f); shine.animateTo(1f, tween(750, easing = LinearOutSlowInEasing)) } else shine.snapTo(1f)
    }
    Box(
        Modifier.press(source).fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(30.dp))
            .drawBehind {
                drawRect(Color(0xFF2A2E33))
                drawRect(Brush.verticalGradient(Bright), alpha = lit)
                rim(30.dp, Color.White, lit)
                if (shine.value < 1f) {
                    val x = size.width * (shine.value * 2.2f - .6f)
                    drawRect(Brush.linearGradient(listOf(Color(0x00FFFFFF), Color(0xE6FFFFFF), Color(0x00FFFFFF)), Offset(x - 60.dp.toPx(), 0f), Offset(x + 60.dp.toPx(), 22.dp.toPx())))
                }
            }
            .clickable(source, LocalIndication.current, foot.enabled, role = Role.Button) { foot.onClick() }.padding(horizontal = 20.dp, vertical = 14.dp),
        Alignment.Center,
    ) {
        AnimatedContent(
            foot.text, contentAlignment = Alignment.Center,
            transitionSpec = {
                if (calm) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                else (fadeIn(tween(260, 90)) + slideInVertically(tween(260, 90)) { it / 2 }) togetherWith (fadeOut(tween(110)) + slideOutVertically(tween(110)) { -it / 2 }) using SizeTransform(clip = false)
            },
        ) { Say(it, size = 18.sp, weight = 650, color = lerp(Soft, Page, lit), align = TextAlign.Center) }
    }
}

@Composable
fun QuietButton(text: String, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled, role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
    Alignment.CenterStart,
) { Say(text, size = 15.sp, weight = 650, color = if (enabled) Ink else Soft) }

/** Rows on one plate, with a thin line between them. */
@Composable
fun Plate(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().plate(20.dp), content = content)

@Composable
fun Line(inset: Dp = 20.dp) = Box(Modifier.fillMaxWidth().padding(horizontal = inset).height(1.dp).drawBehind { drawRect(Color(0x14FFFFFF)) })

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Say(text, modifier.padding(top = 24.dp, bottom = 10.dp).semantics { heading() }, 19.sp, 650)

@Composable
fun Fact(name: String, value: String, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(vertical = 14.dp).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(16.dp),
) {
    Say(name, Modifier.weight(1f))
    Say(value, Modifier.weight(1f), color = Soft, align = TextAlign.End)
}

@Composable
fun LinkRow(text: String, modifier: Modifier = Modifier, weight: Int = 550, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 14.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Say(text, Modifier.weight(1f), weight = weight)
    Arrow(Ink.copy(alpha = .5f), 9.dp, 15.dp)
}

/** A row that stands on its own and shrinks under your finger. */
@Composable
fun LinkCell(text: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.padding(bottom = 10.dp).press(source).fillMaxWidth().plate(20.dp).clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick)
            .heightIn(min = 62.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Say(text, Modifier.weight(1f), weight = 550)
        Arrow(Ink.copy(alpha = .55f), 9.dp, 15.dp)
    }
}

/** A small button for the first screen, three in a row. */
@Composable
fun SmallCell(text: String, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.press(source).plate(18.dp, Tile).clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 8.dp),
        Alignment.Center,
    ) { Say(text, size = 15.sp, weight = 650, align = TextAlign.Center) }
}

/** Something to tick off. */
@Composable
fun Tick(text: String, why: String, done: Boolean, onClick: () -> Unit) {
    val lit by animateFloatAsState(if (done) 1f else 0f, tween(if (LocalCalm.current) 0 else 180))
    Row(
        Modifier.fillMaxWidth().toggleable(done, role = Role.Checkbox) { onClick() }.padding(horizontal = 18.dp, vertical = 13.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Canvas(Modifier.padding(top = 1.dp).size(24.dp)) {
            val line = 1.6.dp.toPx()
            drawCircle(Color(0xFF6B7177), size.width / 2 - line / 2, style = Stroke(line), alpha = 1 - lit)
            drawCircle(Ink, size.width / 2, alpha = lit)
            drawPath(
                Path().apply { moveTo(size.width * .29f, size.height * .52f); lineTo(size.width * .44f, size.height * .67f); lineTo(size.width * .72f, size.height * .35f) },
                Page, lit, Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        Column(Modifier.weight(1f)) {
            Say(text, weight = 650, color = lerp(Ink, Soft, lit))
            Dim(why, Modifier.padding(top = 1.dp))
        }
    }
}

/** One answer. Picking it fills the row with steel and draws a tick. */
@Composable
fun Option(text: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val calm = LocalCalm.current
    val source = remember { MutableInteractionSource() }
    val lit by animateFloatAsState(if (chosen) 1f else 0f, tween(if (calm) 0 else 140))
    val grown by animateFloatAsState(if (chosen) 1f else 0f, if (calm) snap() else spring(.6f, 420f))
    val tick by animateFloatAsState(if (chosen) 1f else 0f, if (calm) snap() else tween(300, 60))
    Row(
        modifier.padding(bottom = 10.dp).press(source).fillMaxWidth().plate(20.dp)
            .drawBehind {
                val x = size.width * .03f * (1 - grown)
                val y = size.height * .1f * (1 - grown)
                drawRoundRect(Brush.verticalGradient(Bright), Offset(x, y), Size(size.width - 2 * x, size.height - 2 * y), CornerRadius(20.dp.toPx()), alpha = lit)
            }
            .selectable(chosen, source, LocalIndication.current, role = Role.RadioButton, onClick = onClick).heightIn(min = 62.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Say(text, Modifier.weight(1f), weight = 550, color = lerp(Ink, Page, lit))
        Canvas(Modifier.size(22.dp, 16.dp)) {
            if (tick <= 0f) return@Canvas
            val all = Path().apply { moveTo(2.dp.toPx(), 8.dp.toPx()); lineTo(8.dp.toPx(), 14.dp.toPx()); lineTo(20.dp.toPx(), 2.dp.toPx()) }
            val measure = PathMeasure().apply { setPath(all, false) }
            val drawn = Path().also { measure.getSegment(0f, measure.length * tick, it, true) }
            drawPath(drawn, Page, style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** How far through the questions you are. */
@Composable
fun Progress(number: Int, count: Int, modifier: Modifier = Modifier) {
    val calm = LocalCalm.current
    val fill = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { fill.animateTo(1f, tween(500, 100, LinearOutSlowInEasing)) }
    Canvas(modifier.size((count * 34 - 6).dp, 4.dp).semantics { contentDescription = "Question ${number + 1} of $count" }) {
        val long = 28.dp.toPx()
        val round = CornerRadius(2.dp.toPx())
        repeat(count) { i ->
            val at = Offset(i * 34.dp.toPx(), 0f)
            drawRoundRect(Color(0x2BFFFFFF), at, Size(long, size.height), round)
            val part = if (i < number) 1f else if (i == number) fill.value else 0f
            if (part > 0f) drawRoundRect(Ink, at, Size(long * part, size.height), round)
        }
    }
}

@Composable
fun Steps(steps: List<String>, wait: Int = 0, spots: List<Spot?> = emptyList()) = Plate {
    steps.forEachIndexed { i, step ->
        if (i > 0) Line()
        Row(
            Modifier.arrive(i, wait).heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 14.dp).semantics(mergeDescendants = true) {},
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.defaultMinSize(28.dp, 28.dp).clip(CircleShape).drawBehind { drawRect(Color(0x14FFFFFF)) }, Alignment.Center) { Say("${i + 1}", size = 14.sp, weight = 650) }
            Column(Modifier.weight(1f)) {
                Say(step)
                spots.getOrNull(i)?.let { SpotPicture(it, Modifier.padding(top = 12.dp)) }
            }
        }
    }
}
