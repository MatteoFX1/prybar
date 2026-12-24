package app.prybar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prybar.core.Guess
import kotlin.math.roundToInt

/** Pick a length and see how long every code would take. There is nowhere to type a code. */
@Composable
fun PasscodeClock(iphone: Boolean, showing: Boolean) {
    val lock = LocalStage.current.lock
    var length by remember { mutableIntStateOf(6) }
    var letters by remember { mutableStateOf(false) }
    val guess = remember(length, letters) { Guess(length, letters) }
    LaunchedEffect(showing, guess) { if (showing) { lock.show(); lock.warm(1f); lock.openTo(guess.weakness, .85f, 110f) } }
    val kind = if (letters) "character" else "digit"
    val big = if (iphone) guess.time else guess.amount
    val under = if (iphone) "to try every $length-$kind code" else "possible $length-$kind codes"

    Row(Modifier.fillMaxWidth().heightIn(min = 14.dp).clearAndSetSemantics {}, Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
        repeat(length) { Canvas(Modifier.size(12.dp)) { drawCircle(Ink) } }
    }
    val color by animateColorAsState(if (guess.quick) Ember else Ink)
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
        // Keeps its height, so the slider stays under your finger.
        Box(Modifier.heightIn(min = 54.dp), Alignment.Center) { Title(big, size = if (big.length > 13) 40.sp else 50.sp, color = color) }
        Dim(under, Modifier.padding(top = 6.dp), 17.sp)
    }
    Slider(length, 4..12, "Passcode length", Modifier.padding(top = 12.dp)) { if (it != length) { length = it; lock.tick() } }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.SpaceBetween) { Dim("4"); Dim("12") }
    Row(
        Modifier.padding(top = 14.dp).fillMaxWidth().height(IntrinsicSize.Max).clip(RoundedCornerShape(28.dp)).drawBehind { drawRect(Color(0xFF1D2124)) }.padding(5.dp).selectableGroup(),
        Arrangement.spacedBy(5.dp),
    ) {
        for ((label, on) in listOf("Only numbers" to false, "Letters and numbers" to true)) {
            val lit by animateFloatAsState(if (letters == on) 1f else 0f, tween(if (LocalCalm.current) 0 else 180))
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(23.dp)).drawBehind { drawRect(Ink, alpha = lit) }
                    .selectable(letters == on, remember { MutableInteractionSource() }, LocalIndication.current, role = Role.RadioButton) { if (letters != on) { letters = on; lock.tick() } }
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                Alignment.Center,
            ) { Say(label, size = 15.sp, weight = 650, color = lerp(Soft, Page, lit), align = TextAlign.Center) }
        }
    }
    Say("Birthdays and patterns fall much faster.", Modifier.padding(top = 20.dp), 16.sp, 650)
    Dim(
        if (iphone) "This is the longest it can take, for a random code of digits and small letters. It counts from when a tool has got past the waits between wrong guesses. Apple says each try takes about 0.08 seconds, and the rest is our sum."
        else "Android phones don't share one speed for guessing, so Prybar shows how many codes there are instead of a time. More is better, but only for a random code.",
        Modifier.padding(top = 4.dp, bottom = 12.dp),
    )
}

@Composable
private fun Slider(value: Int, range: IntRange, label: String, modifier: Modifier, set: (Int) -> Unit) {
    val now by rememberUpdatedState(set)
    var wide by remember { mutableFloatStateOf(1f) }
    var finger by remember { mutableFloatStateOf(0f) }
    fun pick(x: Float, thumb: Float) {
        val part = ((x - thumb) / (wide - 2 * thumb)).coerceIn(0f, 1f)
        now((range.first + part * (range.last - range.first)).roundToInt())
    }
    val at by animateFloatAsState((value - range.first) / (range.last - range.first).toFloat(), if (LocalCalm.current) snap() else spring(.8f, 900f))
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thumb = with(density) { 16.dp.toPx() }
    Canvas(
        modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = label
                stateDescription = "$value"
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), range.last - range.first - 1)
                setProgress { now(it.roundToInt().coerceIn(range)); true }
            }
            .pointerInput(range) { detectTapGestures { pick(it.x, thumb) } }
            .draggable(rememberDraggableState { finger += it; pick(finger, thumb) }, Orientation.Horizontal, onDragStarted = { finger = it.x; pick(finger, thumb) }),
    ) {
        wide = size.width
        val line = 8.dp.toPx()
        val y = size.height / 2
        val x = thumb + at * (size.width - 2 * thumb)
        drawRoundRect(Color(0xFF3A4046), Offset(0f, y - line / 2), Size(size.width, line), CornerRadius(line / 2))
        drawRoundRect(Ember, Offset(0f, y - line / 2), Size(x, line), CornerRadius(line / 2))
        drawCircle(Color(0x66000000), thumb * 1.12f, Offset(x, y + 2.dp.toPx()))
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFF7F8F9), Color(0xFFC6CBD0)), y - thumb, y + thumb), thumb, Offset(x, y))
    }
}
