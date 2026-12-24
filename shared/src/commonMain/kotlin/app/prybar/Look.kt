package app.prybar

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
val Page = Color(0xFF111316)
val Ink = Color(0xFFF1F2F3)
val Soft = Color(0xFFA3A8AE)
val Ember = Color(0xFFFF7A33)
private val Cell = listOf(Color(0xFF22262A), Color(0xFF1A1D20))
private val Bright = listOf(Color(0xFFF4F5F6), Color(0xFFC3C8CD))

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
        title = FontFamily(sans(600, 88f)),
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
fun Title(text: String, modifier: Modifier = Modifier, size: TextUnit = 34.sp, color: Color = Ink, heading: Boolean = true) = BasicText(
    text.keepLastTwo(), if (heading) modifier.semantics { heading() } else modifier,
    TextStyle(color = color, fontSize = size, lineHeight = 1.08.em, letterSpacing = (-0.025).em, fontWeight = FontWeight(600), fontFamily = LocalFonts.current.title),
)

/** Stops one short word being left alone on the last line. */
private fun String.keepLastTwo(): String {
    val at = lastIndexOf(' ')
    return if (at < 0 || length - lastIndexOf(' ', at - 1) > 16) this else replaceRange(at, at + 1, "\u00A0")
}

/** A piece of machined metal: a soft gradient with light caught along its top edge. */
fun Modifier.plate(round: Dp, colours: List<Color>) = clip(RoundedCornerShape(round)).drawBehind {
    drawRect(Brush.verticalGradient(colours))
    rim(round)
}

fun DrawScope.rim(round: Dp) = drawRoundRect(
    Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x0AFFFFFF)), 0f, minOf(size.height, 90.dp.toPx())),
    cornerRadius = CornerRadius(round.toPx()), style = Stroke(1.dp.toPx()),
)

/** Shrinks a little under your finger. */
@Composable
private fun Modifier.press(source: MutableInteractionSource): Modifier {
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down && !LocalCalm.current) .97f else 1f, spring(.6f, 700f))
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Slides up into place, each item just after the one above it. */
@Composable
fun Modifier.arrive(order: Int, wait: Int = 0): Modifier {
    if (LocalCalm.current) return this
    val here = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(wait + order * 55L); here.animateTo(1f, tween(420, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))) }
    return graphicsLayer { alpha = here.value; translationY = (1 - here.value) * 22.dp.toPx() }
}

/**
 * Every screen: content that scrolls, with the button always in reach at the bottom.
 * [window] is the space left at the top so you can see the lock behind.
 */
@Composable
fun Page(
    onBack: (() -> Unit)?, top: @Composable RowScope.() -> Unit = {}, window: Dp = 0.dp, low: Boolean = false, showing: Boolean = true,
    buttons: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    val stage = LocalStage.current
    val scroll = rememberScrollState()
    LaunchedEffect(showing) { if (showing) stage.scroll = { scroll.value } }
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = if (onBack == null) 24.dp else 8.dp, end = if (onBack == null) 24.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                    Alignment.Center,
                ) { Arrow(Ink, 11.dp, 19.dp, back = true) }
                top()
            }
            BoxWithConstraints(Modifier.weight(1f).fadeEdges { scroll.value > 0 }) {
                Column(
                    Modifier.verticalScroll(scroll).heightIn(min = maxHeight).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                    if (low) Arrangement.Bottom else Arrangement.Top,
                ) {
                    Spacer(Modifier.height(window))
                    content()
                }
            }
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 14.dp), content = buttons)
        }
    }
}

/** Content fades out at the edges instead of being cut off. */
private fun Modifier.fadeEdges(moved: () -> Boolean) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val edge = 22.dp.toPx()
    if (moved()) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, edge), size = Size(size.width, edge), blendMode = BlendMode.DstIn)
    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - edge, size.height), Offset(0f, size.height - edge), Size(size.width, edge), blendMode = BlendMode.DstIn)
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
fun MainButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val lit by animateFloatAsState(if (enabled) 1f else 0f, tween(if (LocalCalm.current) 0 else 250))
    Box(
        Modifier.press(source).fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(30.dp))
            .drawBehind {
                drawRect(Brush.verticalGradient(Cell))
                drawRect(Brush.verticalGradient(Bright), alpha = lit)
                rim(30.dp)
            }
            .clickable(source, LocalIndication.current, enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        Alignment.Center,
    ) { Say(text, size = 18.sp, weight = 650, color = lerp(Soft, Page, lit), align = TextAlign.Center) }
}

@Composable
fun QuietButton(text: String, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled, role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
    Alignment.CenterStart,
) { Say(text, size = 15.sp, weight = 650, color = if (enabled) Ink else Soft) }

/** Rows on one plate, with a thin line between them. */
@Composable
fun Plate(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().plate(20.dp, Cell), content = content)

@Composable
fun Line() = Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(1.dp).drawBehind { drawRect(Color(0x14FFFFFF)) })

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Say(text, modifier.padding(top = 26.dp, bottom = 10.dp).semantics { heading() }, 20.sp, 650)

@Composable
fun Fact(name: String, value: String, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(16.dp),
) {
    Say(name, Modifier.weight(1f), color = Soft)
    Say(value, Modifier.weight(1f), weight = 550, align = TextAlign.End)
}

@Composable
fun LinkRow(text: String, weight: Int = 550, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 14.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Say(text, Modifier.weight(1f), weight = weight)
    Arrow(Ink.copy(alpha = .5f), 9.dp, 15.dp)
}

/** One answer. [example] is only a picture of what that kind of passcode looks like. */
@Composable
fun Option(text: String, example: String?, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val spec: AnimationSpec<Float> = if (LocalCalm.current) snap() else tween(220)
    val lit by animateFloatAsState(if (chosen) 1f else 0f, spec)
    Row(
        modifier.padding(bottom = 10.dp).press(source).fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(20.dp))
            .drawBehind {
                drawRect(Brush.verticalGradient(Cell))
                drawRect(Brush.verticalGradient(Bright), alpha = lit)
                rim(20.dp)
            }
            .selectable(chosen, source, LocalIndication.current, role = Role.RadioButton, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val ink = lerp(Ink, Page, lit)
        Say(text, Modifier.weight(1f), weight = 550, color = ink)
        example?.let { Example(it, ink.copy(alpha = .6f)) }
    }
}

/** Dots for numbers, letters for letters. Drawn small, and skipped by screen readers. */
@Composable
private fun Example(text: String, color: Color) =
    if (text.all { it == '•' }) Canvas(Modifier.size((text.length * 8 - 4).dp, 4.dp)) {
        repeat(text.length) { drawRect(color, Offset(it * 8.dp.toPx(), 0f), Size(4.dp.toPx(), 4.dp.toPx())) }
    } else BasicText(text, Modifier.clearAndSetSemantics {}, TextStyle(color = color, fontSize = 17.sp, letterSpacing = .06.em, fontFamily = LocalFonts.current.text))

@Composable
fun Steps(steps: List<String>, wait: Int = 0) = Plate {
    steps.forEachIndexed { i, step ->
        if (i > 0) Line()
        Row(
            Modifier.arrive(i, wait).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 14.dp).semantics(mergeDescendants = true) {},
            Arrangement.spacedBy(16.dp),
        ) {
            Say("${i + 1}", Modifier.widthIn(min = 12.dp), weight = 650, color = Color(0xFF8D939A))
            Say(step, Modifier.weight(1f))
        }
    }
}
