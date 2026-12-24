package app.prybar

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prybar.core.Rating
import app.prybar.resources.Res
import app.prybar.resources.lock_left
import app.prybar.resources.lock_right
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.imageResource

/** The two steel halves. They're drawn by art/lock.py. Everything between them is drawn live, so the lock can really move. */
class Halves(val left: ImageBitmap, val right: ImageBitmap)

@Composable
fun rememberHalves(): Halves {
    val left = imageResource(Res.drawable.lock_left)
    val right = imageResource(Res.drawable.lock_right)
    return remember(left, right) { Halves(left, right) }
}

/** The pictures cover slightly more than the disc: 2.08 where the disc is 2 wide. */
private const val PICTURE = 2.08f
private val Amber = Color(0xFFFFA23C)

/**
 * The lock. [gap] is how far the halves are apart, where 1 is the disc's radius.
 * [bolts] goes from 1, across the gap, to 0, pulled back. [sweep] moves one flash of light round the steel, from 0 to 1, over [turn] degrees.
 */
fun DrawScope.lock(
    halves: Halves, centre: Offset, r: Float, gap: Float,
    bolts: Float = 1f, light: Float = 1f, sweep: Float = 0f, turn: Float = 400f,
) {
    val half = gap / 2 * r
    // The wall behind, the shadow on it and the ring the lock sits in.
    drawCircle(Brush.radialGradient(listOf(Color(0xFF30353B), Color(0x0030353B)), centre + Offset(-.7f * r, -.8f * r), 1.5f * r), 1.5f * r, centre + Offset(-.7f * r, -.8f * r))
    val ring = (1.07f + gap / 2) * r
    drawCircle(Brush.radialGradient(0f to Color.Black, .86f to Color.Black, 1f to Color.Transparent, center = centre, radius = ring * 1.12f), ring * 1.12f, centre, alpha = .75f)
    drawCircle(Color(0xFF08090A), ring, centre, style = Stroke(.04f * r))
    drawCircle(
        Brush.verticalGradient(listOf(Color(0x4DFFFFFF), Color(0x05FFFFFF)), centre.y - ring, centre.y + ring * .4f),
        ring + .014f * r, centre, style = Stroke(max(1f, .006f * r)),
    )

    if (gap > .004f) {
        val wide = ((gap - .1f) / .6f).coerceIn(0f, 1f)
        val glow = lerp(Ember, Amber, wide)
        clipRect(centre.x - half - 1, centre.y - r, centre.x + half + 1, centre.y + r) {
            drawCircle(Color(0xFF0B0A0A), .985f * r, centre)
            val disc = Path().apply { addOval(Rect(centre, .91f * r)) }
            clipPath(disc) {
                drawRect(glow, Offset(centre.x - half - 1, centre.y - r), Size(2 * half + 2, 2 * r), alpha = light)
                // Hottest in the middle.
                drawCircle(Brush.radialGradient(listOf(Color(0x66FFD9A0), Color(0x00FFD9A0)), centre, .9f * r), .9f * r, centre, alpha = light * wide)
            }
            if (bolts > .01f) for (z in floatArrayOf(-.58f, -.29f, .29f, .58f)) {
                val top = centre.y + (z - .042f) * r
                val length = 2 * half * bolts
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0xFF1B1311), .3f to Color(0xFF4A3B34), .62f to Color(0xFF3A2D28),
                        .74f to Color(0xFFF2ECE6), .84f to Color(0xFF6B5A50), 1f to Color(0xFF120D0B),
                        startY = top, endY = top + .084f * r,
                    ),
                    Offset(centre.x + half - length, top), Size(length, .084f * r),
                )
            }
        }
    }

    val scale = PICTURE * r / halves.left.height
    fun steel(picture: ImageBitmap, x: Float) = withTransform({
        translate(x, centre.y - PICTURE / 2 * r)
        scale(scale, scale, Offset.Zero)
    }) { drawImage(picture, filterQuality = FilterQuality.Medium) }
    steel(halves.left, centre.x - half - halves.left.width * scale)
    steel(halves.right, centre.x + half)

    // The light spilling over the edges onto the steel.
    if (gap > .004f) {
        val spread = (.42f + gap * .75f) * r
        val strength = light * (.18f + gap * .9f).coerceAtMost(.42f)
        withTransform({ scale(1f, min(2.1f, .86f * r / spread), centre) }) {
            drawCircle(
                Brush.radialGradient(0f to Ember.copy(alpha = strength), .35f to Ember.copy(alpha = strength * .45f), 1f to Ember.copy(alpha = 0f), center = centre, radius = spread),
                spread, centre, blendMode = BlendMode.Plus,
            )
        }
    }
    if (sweep > 0f && sweep < 1f) shine(centre, r, sweep, turn)
}

private fun <T> heavy(calm: Boolean): AnimationSpec<T> = if (calm) snap() else spring(dampingRatio = .82f, stiffness = 70f)

/** Where the lock stands behind a screen, in dp. */
class Pose(val y: Float, val r: Float, val gap: Float, val fadeFrom: Float, val fadeTo: Float, val shown: Float = 1f)

/** What the screen in front tells the lock behind it. */
class Stage {
    var scroll by mutableStateOf<() -> Int>({ 0 })
    /** Goes up by one each time an answer is picked, for a glint on the steel. */
    var glints by mutableIntStateOf(0)
    /** Where the words start on the first screen, in pixels from the top. */
    var wordsAt by mutableFloatStateOf(0f)
}
val LocalStage = staticCompositionLocalOf { Stage() }

/** One lock stands behind every screen. It moves, opens and closes as you go from screen to screen. */
@Composable
fun Backdrop(pose: Pose, breathing: Boolean, reading: Boolean, busy: Boolean, stage: Stage) {
    val calm = LocalCalm.current
    val halves = rememberHalves()
    var awake by remember { mutableStateOf(calm) }
    LaunchedEffect(Unit) { delay(350); awake = true }

    val y by animateFloatAsState(pose.y, heavy(calm))
    val r by animateFloatAsState(pose.r, heavy(calm))
    val gap by animateFloatAsState(if (awake) pose.gap else 0f, if (calm) snap() else spring(.55f, 110f))
    val from by animateFloatAsState(pose.fadeFrom, heavy(calm))
    val to by animateFloatAsState(pose.fadeTo, heavy(calm))
    val shown by animateFloatAsState(pose.shown, if (calm) snap() else tween(350))
    val sweep = remember { Animatable(0f) }
    var turn by remember { mutableFloatStateOf(400f) }
    val stillBusy by rememberUpdatedState(busy)
    LaunchedEffect(reading) {
        sweep.snapTo(0f)
        if (!reading || calm) return@LaunchedEffect
        turn = 400f
        delay(100)
        do { sweep.snapTo(0f); sweep.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) } while (stillBusy)
    }
    LaunchedEffect(stage.glints) {
        if (stage.glints == 0 || calm) return@LaunchedEffect
        turn = 150f
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(650))
    }
    // A slow pulse in the light, only while the first screen is showing.
    val pulse = if (breathing && !calm) rememberInfiniteTransition().animateFloat(1f, .62f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse)) else null

    Canvas(Modifier.fillMaxSize()) {
        if (shown <= 0f) return@Canvas
        val moved = stage.scroll().toFloat()
        translate(top = -moved) {
            lock(halves, Offset(size.width / 2, y.dp.toPx()), r.dp.toPx(), gap.coerceAtLeast(0f), light = pulse?.value ?: 1f, sweep = sweep.value, turn = turn)
            val a = from.dp.toPx()
            val b = to.dp.toPx().coerceAtLeast(a + 1)
            drawRect(Brush.verticalGradient(listOf(Page.copy(alpha = 0f), Page), a, b), Offset(0f, a), Size(size.width, size.height + moved + size.height))
        }
        // Keeps the clock and the name at the top readable.
        drawRect(Brush.verticalGradient(listOf(Page.copy(alpha = .8f), Page.copy(alpha = 0f)), 0f, 130.dp.toPx()), Offset.Zero, Size(size.width, 130.dp.toPx()))
        if (shown < 1f) drawRect(Page, alpha = 1 - shown)
    }
}

/** One rating: the lock starts closed, or at the [last] rating, then moves as far as the rating says. */
@Composable
fun RatingCard(rating: Rating, label: String, last: Rating?, wait: Int) {
    val calm = LocalCalm.current
    val halves = rememberHalves()
    // Saved, so coming back from another screen doesn't play it again.
    var open by rememberSaveable { mutableStateOf(calm) }
    LaunchedEffect(Unit) { if (!open) { delay(wait.toLong()); open = true } }
    val gap by animateFloatAsState(if (open) rating.gap else last?.gap ?: 0f, if (calm) snap() else if (rating == Rating.OPENS) spring(.7f, 120f) else spring(.62f, 180f))
    val bolts by animateFloatAsState(if ((if (open) rating else last) == Rating.OPENS) 0f else 1f, if (calm) snap() else tween(260))
    val word by animateFloatAsState(if (open) 1f else 0f, if (calm) snap() else tween(280, 140))
    val sweep = remember { Animatable(0f) }
    val replay = remember { !open }
    LaunchedEffect(open) { if (open && replay && !calm && rating == Rating.HOLDS) sweep.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) }

    Box(
        Modifier.layoutWider(8.dp).heightIn(min = 172.dp).plate(28.dp, listOf(Color(0xFF17191C), Color(0xFF15171A))).clipToBounds()
            .drawBehind {
                val tall = 172.dp.toPx()
                val g = gap.coerceAtLeast(0f)
                val centre = Offset(size.width - 100.dp.toPx(), size.height / 2)
                lock(halves, centre, tall * .75f * (1 - .3f * min(1f, g / .6f)), g, bolts, sweep = sweep.value)
                if (rating == Rating.UNSURE) drawRect(Color(0xFF15171A), alpha = .6f)
                drawRect(Brush.horizontalGradient(listOf(Color(0xFF15171A), Color(0x0015171A)), size.width - 262.dp.toPx(), size.width - 130.dp.toPx()))
                rim(28.dp)
            }
            .semantics(mergeDescendants = true) {},
        Alignment.BottomStart,
    ) {
        Column(Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 16.dp)) {
            Say(label, color = Soft)
            Title(
                rating.word, Modifier.graphicsLayer { alpha = word; translationY = (1 - word) * 10.dp.toPx() }, 31.sp,
                color = when (rating) { Rating.HOLDS -> Ink; Rating.UNSURE -> Soft; else -> Ember }, heading = false,
            )
        }
    }
}

/** One flash of light going round the brushed steel. */
private fun DrawScope.shine(centre: Offset, r: Float, sweep: Float, turn: Float) {
    val shine = Color.White.copy(alpha = .42f * (1 - abs(2 * sweep - 1)))
    rotate((sweep - .5f) * turn - 90f, centre) {
        drawCircle(
            Brush.sweepGradient(0f to Color.Transparent, .36f to Color.Transparent, .5f to shine, .56f to Color.Transparent, 1f to Color.Transparent, center = centre),
            .99f * r, centre, blendMode = BlendMode.Plus,
        )
    }
}

private val Rating.gap get() = when (this) { Rating.HOLDS, Rating.UNSURE -> 0f; Rating.SOME_GIVE -> .16f; Rating.OPENS -> .6f }

/** Reaches past the page's side margins. */
private fun Modifier.layoutWider(by: Dp) = layout { it, limits ->
    val extra = by.roundToPx()
    val placed = it.measure(limits.copy(minWidth = limits.maxWidth + 2 * extra, maxWidth = limits.maxWidth + 2 * extra))
    layout(limits.maxWidth, placed.height) { placed.place(-extra, 0) }
}

val Rating.word get() = when (this) {
    Rating.HOLDS -> "Holds"
    Rating.SOME_GIVE -> "Some give"
    Rating.OPENS -> "Opens"
    Rating.UNSURE -> "Not sure"
}
