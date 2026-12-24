package app.prybar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.prybar.core.Rating
import app.prybar.resources.Res
import app.prybar.resources.archivo
import org.jetbrains.compose.resources.Font

val Red = Color(0xFFEF4423)

class Palette(val paper: Color, val ink: Color, val soft: Color, val line: Color, val steel: List<Color>)

private val Light = Palette(Color(0xFFF6F4F0), Color(0xFF151413), Color(0xFF625D57), Color(0xFFD9D5CD), listOf(Color(0xFF2B2826), Color(0xFF1A1817)))
private val Dark = Palette(Color(0xFF131211), Color(0xFFF4F2EE), Color(0xFFB5B0A9), Color(0xFF383532), listOf(Color(0xFF484440), Color(0xFF33302D)))

class Fonts(val text: FontFamily, val title: FontFamily)

val LocalPalette = staticCompositionLocalOf { Light }
val LocalFonts = staticCompositionLocalOf { Fonts(FontFamily.Default, FontFamily.Default) }

@Composable
fun PrybarLook(content: @Composable () -> Unit) {
    @Composable fun archivo(weight: Int, width: Float) = Font(
        Res.font.archivo, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    )
    val fonts = Fonts(
        text = FontFamily(archivo(400, 100f), archivo(600, 100f), archivo(700, 100f)),
        title = FontFamily(archivo(800, 112f)),
    )
    CompositionLocalProvider(
        LocalPalette provides if (isSystemInDarkTheme()) Dark else Light,
        LocalFonts provides fonts,
        content = content,
    )
}

@Composable
fun Say(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 17.sp, weight: Int = 400,
    color: Color = LocalPalette.current.ink, align: TextAlign = TextAlign.Start,
) = BasicText(
    text, modifier,
    TextStyle(color = color, fontSize = size, lineHeight = 1.4.em, fontWeight = FontWeight(weight), fontFamily = LocalFonts.current.text, textAlign = align),
)

@Composable
fun Dim(text: String, modifier: Modifier = Modifier) = Say(text, modifier, 15.sp, color = LocalPalette.current.soft)

@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: TextUnit = 29.sp) = BasicText(
    text, modifier.semantics { heading() },
    TextStyle(color = LocalPalette.current.ink, fontSize = size, lineHeight = 1.12.em, letterSpacing = (-0.02).em, fontWeight = FontWeight(800), fontFamily = LocalFonts.current.title),
)

/** Every screen: content that scrolls, with the buttons always in reach at the bottom. */
@Composable
fun Page(onBack: (() -> Unit)?, buttons: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(LocalPalette.current.paper), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 22.dp)) {
            if (onBack != null) {
                Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onBack).padding(end = 16.dp), Alignment.CenterStart) {
                    Say("‹ Back", weight = 600, color = LocalPalette.current.soft)
                }
            } else Spacer(Modifier.height(20.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp), content = content)
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), content = buttons)
        }
    }
}

@Composable
fun MainButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (enabled) p.ink else p.line)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(14.dp),
        Alignment.Center,
    ) { Say(text, weight = 700, color = if (enabled) p.paper else p.soft, align = TextAlign.Center) }
}

@Composable
fun QuietButton(text: String, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
        .clickable(enabled, role = Role.Button, onClick = onClick).padding(10.dp),
    Alignment.Center,
) { Say(text, weight = 700, color = if (enabled) LocalPalette.current.ink else LocalPalette.current.soft, align = TextAlign.Center) }

@Composable
private fun Modifier.underline(): Modifier {
    val line = LocalPalette.current.line
    return drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
}

@Composable
fun Fact(name: String, value: String) = Row(
    Modifier.fillMaxWidth().underline().padding(vertical = 13.dp).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(16.dp),
) {
    Say(name, Modifier.weight(1f))
    Say(value, Modifier.weight(1f), color = LocalPalette.current.soft, align = TextAlign.End)
}

@Composable
fun LinkRow(text: String, weight: Int = 400, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().underline().clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(vertical = 13.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Say(text, Modifier.weight(1f), weight = weight)
    Say("›", color = LocalPalette.current.soft)
}

@Composable
fun Option(text: String, chosen: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxWidth().padding(bottom = 9.dp).heightIn(min = 54.dp).clip(shape)
            .background(if (chosen) p.ink else Color.Transparent)
            .border(1.5.dp, if (chosen) p.ink else p.line, shape)
            .selectable(chosen, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        Alignment.CenterStart,
    ) { Say(text, weight = 600, color = if (chosen) p.paper else p.ink) }
}

@Composable
fun Steps(steps: List<String>) = steps.forEachIndexed { i, step ->
    Row(Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(LocalPalette.current.line), Alignment.Center) {
            Say("${i + 1}", size = 15.sp, weight = 700)
        }
        Say(step, Modifier.weight(1f).padding(top = 3.dp))
    }
}

val Rating.word get() = when (this) {
    Rating.HOLDS -> "Holds"
    Rating.SOME_GIVE -> "Some give"
    Rating.OPENS -> "Opens"
    Rating.UNSURE -> "Not sure"
}

/** The door: the wider the gap, the easier the phone is to force open. */
@Composable
fun Door(rating: Rating, modifier: Modifier = Modifier) {
    val gap by animateFloatAsState(
        when (rating) { Rating.HOLDS, Rating.UNSURE -> .015f; Rating.SOME_GIVE -> .13f; Rating.OPENS -> .42f },
        spring(dampingRatio = .7f, stiffness = 220f),
    )
    val behind = if (rating == Rating.UNSURE) LocalPalette.current.soft else Red
    val steel = Brush.horizontalGradient(LocalPalette.current.steel)
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(behind).semantics { contentDescription = "Door: ${rating.word}" }
            .drawBehind {
                val w = size.width * (1 - gap) / 2
                val handle = Size(w * .09f, size.height * .13f)
                val round = CornerRadius(handle.width / 2)
                val y = size.height * .44f
                drawRect(steel, Offset.Zero, Size(w, size.height))
                drawRect(steel, Offset(size.width - w, 0f), Size(w, size.height))
                drawRoundRect(Color(0xFF8B857E), Offset(w * .77f, y), handle, round)
                drawRoundRect(Color(0xFF8B857E), Offset(size.width - w * .77f - handle.width, y), handle, round)
            },
    )
}
