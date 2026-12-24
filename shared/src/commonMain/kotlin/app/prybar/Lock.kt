package app.prybar

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import app.prybar.core.Rating
import app.prybar.resources.Res
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.decodeToImageBitmap

/** How far open the lock is in each picture, out of 40. It is not a time, so the lock can stop or turn back anywhere. */
private val OPEN = intArrayOf(0, 2, 4, 6, 8, 10, 12, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 32, 34, 36, 38, 40)
private const val LAMPS = 12

/** The filmed lock. art/lock.py makes the pictures. */
class Film {
    private val open = mutableStateMapOf<Int, ImageBitmap>()
    private val lamp = mutableStateMapOf<Int, ImageBitmap>()
    /** Sharper pictures of the places where the lock rests. Only the ones on screen are kept. */
    private val sharp = mutableStateMapOf<Int, ImageBitmap>()
    /** Enough is loaded for the lock to open on the first screen. */
    var ready by mutableStateOf(false)
        private set

    private suspend fun picture(name: String) = withContext(Dispatchers.Default) { Res.readBytes("files/lock/$name.webp").decodeToImageBitmap() }
    private fun two(n: Int) = n.toString().padStart(2, '0')

    suspend fun load() {
        for (n in OPEN) {
            if (n !in open) open[n] = picture("open_${two(n)}")
            if (n == 20) ready = true
        }
    }

    suspend fun loadLamp(wanted: Boolean) {
        if (!wanted) lamp.clear()
        else for (n in 0 until LAMPS) if (n !in lamp) lamp[n] = picture("light_${two(n * 2)}")
    }

    suspend fun sharpen(wanted: Set<Int>) {
        (sharp.keys - wanted).toList().forEach { sharp.remove(it) }
        for (n in wanted) if (n !in sharp) sharp[n] = picture("open_${two(n)}_big")
    }

    private fun DrawScope.put(picture: ImageBitmap?, side: Float, alpha: Float) {
        if (picture == null || alpha < .01f) return
        val s = side / picture.width
        withTransform({ scale(s, s, Offset.Zero) }) { drawImage(picture, alpha = alpha.coerceAtMost(1f), filterQuality = FilterQuality.Medium) }
    }

    /** Draws the picture just below [openness], then fades the next one in over it. */
    fun DrawScope.draw(openness: Float, side: Float, lit: Float, spin: Float) {
        val at = openness.coerceIn(0f, 1f) * 40
        val i = OPEN.indexOfLast { it <= at }.coerceIn(0, OPEN.size - 2)
        val low = OPEN[i]
        val high = OPEN[i + 1]
        val part = (at - low) / (high - low)
        val under = sharp[low] ?: open[low] ?: open[open.keys.minByOrNull { abs(it - low) } ?: return]
        if (part < 1f) put(under, side, 1f)
        put(sharp[high] ?: open[high], side, part)
        if (lit > .002f && openness < .02f) {
            val lampAt = spin.toInt() % LAMPS
            put(lamp[lampAt], side, lit)
            put(lamp[(lampAt + 1) % LAMPS], side, lit * (spin % 1))
        }
    }
}

val Rating.openness get() = when (this) { Rating.HOLDS, Rating.UNSURE -> 0f; Rating.SOME_GIVE -> .6f; Rating.OPENS -> 1f }

/** Where the lock stands on a screen, in dp: the middle, its size, and where it fades out under the words. */
data class Pose(val y: Float, val side: Float, val fadeFrom: Float, val fadeTo: Float, val push: Boolean = false)

/** One lock for the whole app. It glides from screen to screen, and opens and shuts as the app needs. */
class Lock(private val scope: CoroutineScope, private val calm: Boolean, private val touch: HapticFeedback) {
    val open = Animatable(0f)
    val y = Animatable(0f)
    val side = Animatable(0f)
    val shown = Animatable(0f)
    val warmth = Animatable(.7f)
    val kick = Animatable(0f)
    val lit = Animatable(0f)
    val breath = Animatable(0f)
    val fadeFrom = Animatable(0f)
    val fadeTo = Animatable(1f)
    var spin by mutableFloatStateOf(0f)
    private var turns = .62f
    private var placed = false
    private var lampJob: Job? = null

    private fun Animatable<Float, AnimationVector1D>.go(to: Float, damping: Float = 1f, stiffness: Float = 200f) =
        scope.launch { if (calm) snapTo(to) else animateTo(to, spring(damping, stiffness, .0005f)) }

    fun place(pose: Pose) {
        val jump = !placed || shown.value == 0f && shown.targetValue == 0f
        placed = true
        val stiffness = if (pose.push) 90f else 130f
        for ((value, to) in listOf(y to pose.y, side to pose.side, fadeFrom to pose.fadeFrom, fadeTo to pose.fadeTo)) {
            if (jump || calm) scope.launch { value.snapTo(to) } else value.go(to, .9f, stiffness)
        }
    }

    fun show(rating: Rating? = null) = shown.go(if (rating == Rating.UNSURE) .38f else 1f, 1f, 120f)
    fun hide() = shown.go(0f, 1f, 300f)
    fun warm(to: Float) = warmth.go(to)
    fun breathe(on: Boolean) = breath.go(if (on && !calm) 1f else 0f, 1f, 20f)
    fun openTo(to: Float, damping: Float, stiffness: Float) = open.go(to, damping, stiffness)

    /** The weight of the lock landing. */
    fun thud(power: Float = 1f) {
        touch.performHapticFeedback(if (power < .5f) HapticFeedbackType.SegmentTick else HapticFeedbackType.LongPress)
        if (!calm) scope.launch { kick.snapTo(0f); kick.animateTo(0f, spring(.45f, 700f, .001f), 9f * power) }
    }

    private fun thudAfter(wait: Long, power: Float) { scope.launch { if (!calm) delay(wait); thud(power) } }

    fun shut() {
        val was = open.value > .05f
        openTo(0f, 1f, 420f)
        if (was) thudAfter(230, 1f)
    }

    /** Acts out a rating. Comes back when its word should appear. This is a picture of the result, never an attempt to break in. */
    suspend fun act(rating: Rating) {
        show(rating)
        when (rating) {
            Rating.UNSURE -> { openTo(0f, 1f, 300f); delay(300) }
            Rating.HOLDS -> if (open.value > .1f) { shut(); delay(420) } else {
                openTo(.2f, 1f, 170f)
                delay(330)
                openTo(0f, .9f, 900f)
                thudAfter(110, .8f)
                delay(190)
            }
            Rating.SOME_GIVE -> { openTo(.6f, .66f, 62f); thudAfter(520, .45f); delay(620) }
            Rating.OPENS -> { openTo(1f, .95f, 30f); thudAfter(430, 1.2f); delay(900) }
        }
    }

    fun lampOn() {
        lampJob?.cancel()
        if (calm) return
        turns = .62f
        lampJob = scope.launch { delay(300); lit.go(1f, 1f, 60f) }
    }
    fun lampOff(slowly: Boolean) { lampJob?.cancel(); lit.go(0f, 1f, if (slowly) 14f else 200f) }

    fun tick() = touch.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** The lamp flicks round the lock when you pick an answer. */
    fun glint() {
        touch.performHapticFeedback(HapticFeedbackType.SegmentTick)
        if (calm) return
        lampJob?.cancel()
        turns = .9f
        lampJob = scope.launch { lit.go(1f, 1f, 300f); delay(420); lit.go(0f, 1f, 30f) }
    }

    suspend fun spinLamp() {
        while (true) {
            snapshotFlow { lit.value > .002f }.first { it }
            var last = withFrameNanos { it }
            while (lit.value > .002f) {
                val now = withFrameNanos { it }
                spin = (spin + (now - last) / 1e9f * turns * LAMPS) % LAMPS
                last = now
            }
        }
    }

    /** How much orange light falls on the rest of the screen, from 0 to 1. */
    fun spill() = if (shown.value < .3f) 0f else (warmth.value * ((open.value - .38f) / .2f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
}

/** What the screens in front share with the lock behind them. */
class Stage(val lock: Lock) {
    var scroll by mutableStateOf<() -> Int>({ 0 })
    /** Where the words start on the first screen, in pixels from the top. */
    var wordsAt by mutableFloatStateOf(0f)
    var foot by mutableStateOf<Foot?>(null)
    /** Set while the rating is playing. Any tap calls it. */
    var skip by mutableStateOf<(() -> Unit)?>(null)
    var footHeight by mutableIntStateOf(0)
    /** How far the button is lifted, to leave room for the line below it on the first screen. */
    var footLift by mutableIntStateOf(0)
}
val LocalStage = staticCompositionLocalOf<Stage> { error("No stage") }

@Composable
fun Backdrop(film: Film, stage: Stage, shaded: Boolean) {
    val lock = stage.lock
    LaunchedEffect(Unit) { lock.spinLamp() }
    // Only runs while the lock is breathing.
    val breathing by remember { derivedStateOf { lock.breath.value > 0f } }
    val wave = if (breathing) rememberInfiniteTransition().animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(4190, easing = LinearEasing))) else null
    val shade by animateFloatAsState(if (shaded) 1f else 0f, tween(300))

    Canvas(Modifier.fillMaxSize()) {
        val moved = stage.scroll().toFloat()
        val alpha = lock.shown.value
        val kick = lock.kick.value
        val middle = Offset(size.width / 2, lock.y.value.dp.toPx() - moved + kick * 7.dp.toPx())
        val spill = lock.spill()
        if (spill > 0f) {
            val r = 300.dp.toPx()
            scale(1f, 1.1f, middle) {
                drawCircle(Brush.radialGradient(0f to Color(0x4DFF6A1E), .55f to Color(0x1FFF5A14), 1f to Color(0x00FF5A14), center = middle, radius = r), r, middle, alpha = spill)
            }
        }
        if (alpha > 0f) {
            val side = lock.side.value.dp.toPx() * (1 - kick * .05f)
            val open = lock.open.value + sin(wave?.value ?: 0f) * .028f * lock.breath.value
            val corner = Offset(middle.x - side / 2, middle.y - side / 2)
            // Fades the lock as a whole, so overlapping pictures don't show through each other.
            val area = Rect(corner, Size(side, side))
            if (alpha < 1f) drawContext.canvas.saveLayer(area, Paint().apply { this.alpha = alpha })
            translate(corner.x, corner.y) { with(film) { draw(open, side, lock.lit.value, lock.spin) } }
            if (alpha < 1f) drawContext.canvas.restore()
        }
        val from = lock.fadeFrom.value.dp.toPx() - moved
        val to = maxOf(lock.fadeTo.value.dp.toPx() - moved, from + 1)
        drawRect(Brush.verticalGradient(listOf(Page.copy(alpha = 0f), Page), from, to), Offset(0f, from), Size(size.width, (size.height - from).coerceAtLeast(0f)))
        // Keeps the clock and the back arrow readable.
        val top = 124.dp.toPx()
        if (shade > 0f) drawRect(Brush.verticalGradient(listOf(Page.copy(alpha = .75f), Page.copy(alpha = 0f)), 0f, top), Offset.Zero, Size(size.width, top), alpha = shade)
        val under = (moved / 40.dp.toPx()).coerceIn(0f, 1f)
        if (under > 0f) drawRect(Brush.verticalGradient(0f to Page, .74f to Page, 1f to Page.copy(alpha = 0f), startY = 0f, endY = top), Offset.Zero, Size(size.width, top), alpha = under)
    }
}

val Rating.word get() = when (this) {
    Rating.HOLDS -> "Holds"
    Rating.SOME_GIVE -> "Some give"
    Rating.OPENS -> "Opens"
    Rating.UNSURE -> "Not sure"
}
