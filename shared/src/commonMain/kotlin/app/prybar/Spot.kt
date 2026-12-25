package app.prybar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What to tap in Apple's Shortcuts app, as laid out in iOS 27. */
enum class Spot { LINES, SEARCH, BLUE, NAME, INFO }

private val Paper = Color(0xFFF1F1F6)
private val Dark = Color(0xFF17181A)
private val Faint = Color(0xFFB4B6BC)
private val Blue = Color(0xFF0A7AFF)

/** A small drawing of that part of Shortcuts, with an orange ring on the thing to tap. The step's words already say it all. */
@Composable
fun SpotPicture(spot: Spot, modifier: Modifier = Modifier) {
    // A picture, so its words don't grow with the phone's text size.
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
        Row(
            modifier.fillMaxWidth().widthIn(max = 320.dp).height(56.dp).drawBehind { drawRoundRect(Paper, cornerRadius = CornerRadius(14.dp.toPx())) }
                .padding(horizontal = 8.dp).clearAndSetSemantics {},
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            when (spot) {
                Spot.LINES, Spot.NAME -> {
                    Icon { chevron(back = true) }
                    Row(Modifier.ring(spot == Spot.NAME).padding(horizontal = 10.dp, vertical = 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Say("New Shortcut", size = 14.sp, weight = 650, color = Dark)
                        Canvas(Modifier.size(9.dp)) { chevron(back = false) }
                    }
                    // By the time of the renaming step, iOS 27 shows something else here.
                    if (spot == Spot.LINES) Icon(true) { lines() } else Spacer(Modifier.size(38.dp))
                }
                Spot.SEARCH -> Row(
                    Modifier.fillMaxWidth().ring(true).padding(horizontal = 12.dp, vertical = 9.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Canvas(Modifier.size(14.dp)) { glass() }
                    Say("Search Actions", size = 14.sp, color = Color(0xFF5F6167))
                }
                Spot.BLUE -> Row(Modifier.padding(start = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Say("Shut Down", Modifier.ring(true).padding(horizontal = 11.dp, vertical = 7.dp), 14.sp, 550, Blue)
                    Say("this device", size = 14.sp, color = Dark)
                }
                Spot.INFO -> {
                    Icon { undo() }
                    Icon { undo(flip = true) }
                    Icon(true) { info() }
                    Icon { share() }
                    Icon { play() }
                }
            }
        }
    }
}

private fun Modifier.ring(on: Boolean) = drawBehind {
    if (!on) return@drawBehind
    val round = CornerRadius(size.height / 2)
    drawRoundRect(Color.White, cornerRadius = round)
    drawRoundRect(Color(0xFFFF6A1E), cornerRadius = round, style = Stroke(2.5.dp.toPx()))
}

@Composable
private fun Icon(on: Boolean = false, side: Dp = 17.dp, draw: DrawScope.() -> Unit) =
    Box(Modifier.size(38.dp).ring(on), Alignment.Center) { Canvas(Modifier.size(side)) { draw() } }

private fun DrawScope.pen() = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)
private fun DrawScope.stroke(color: Color, points: List<Offset>) = drawPath(
    Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }, color, style = pen(),
)

private fun DrawScope.chevron(back: Boolean) =
    if (back) stroke(Dark, listOf(at(.65f, .1f), at(.25f, .5f), at(.65f, .9f))) else stroke(Color(0xFF85878D), listOf(at(0f, .3f), at(.5f, .75f), at(1f, .3f)))

private fun DrawScope.lines() = repeat(3) {
    drawRoundRect(Dark, at(0f, .04f + it * .35f), Size(size.width, size.height * .22f), CornerRadius(2.dp.toPx()), style = Stroke(1.5.dp.toPx()))
}

private fun DrawScope.glass() {
    drawCircle(Dark, size.width * .36f, at(.4f, .4f), style = pen())
    stroke(Dark, listOf(at(.68f, .68f), at(1f, 1f)))
}

private fun DrawScope.undo(flip: Boolean = false) {
    fun p(x: Float, y: Float) = at(if (flip) 1 - x else x, y)
    val color = if (flip) Faint else Dark
    stroke(color, listOf(p(.3f, .08f), p(.02f, .34f), p(.3f, .6f)))
    drawPath(Path().apply {
        p(.02f, .34f).let { moveTo(it.x, it.y) }
        p(.65f, .34f).let { lineTo(it.x, it.y) }
        val a = p(1.1f, .34f); val b = p(1.1f, .92f); val c = p(.65f, .92f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        p(.45f, .92f).let { lineTo(it.x, it.y) }
    }, color, style = pen())
}

private fun DrawScope.info() {
    drawCircle(Dark, size.width / 2, style = pen())
    drawCircle(Dark, 1.3.dp.toPx(), at(.5f, .28f))
    stroke(Dark, listOf(at(.5f, .47f), at(.5f, .74f)))
}

private fun DrawScope.share() {
    stroke(Dark, listOf(at(.32f, .36f), at(.12f, .36f), at(.12f, 1f), at(.88f, 1f), at(.88f, .36f), at(.68f, .36f)))
    stroke(Dark, listOf(at(.5f, .66f), at(.5f, 0f)))
    stroke(Dark, listOf(at(.3f, .18f), at(.5f, 0f), at(.7f, .18f)))
}

private fun DrawScope.play() = drawPath(Path().apply { moveTo(size.width * .12f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * .12f, size.height); close() }, Dark)
