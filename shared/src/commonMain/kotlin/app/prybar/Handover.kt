package app.prybar

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.prybar.core.Facts
import app.prybar.core.Platform

/** One thing to do before you hand the phone over. */
class Todo(val text: String, val why: String)

enum class Trip(val label: String, val title: String) {
    BORDER("A border crossing", "Before the border"),
    PROTEST("A protest", "Before the protest"),
    REPAIR("A repair shop", "Before the repair"),
}

private val Facts.isIphone get() = platform == Platform.IOS
private fun Facts.madeBy(name: String) = maker.equals(name, ignoreCase = true)

fun todosFor(trip: Trip, f: Facts): List<Todo> {
    val updates = Todo("Install updates", "They close the gaps that break-in tools use.")
    val code = Todo("Use a long passcode", "Six or more random letters and numbers.")
    val backup = Todo("Back up your phone", "Then nothing is lost if you don't get it back.")
    val shield = if (f.isIphone) Todo("Turn on Lockdown Mode", "In Settings, Privacy & Security. You can turn it off again after.")
    else Todo("Turn on Advanced Protection", "In Settings, Security & privacy. Not every phone has it.")
    return when (trip) {
        Trip.BORDER -> listOf(
            updates, code, backup,
            Todo("Remove what you don't need", "Sign out of accounts and delete files you won't use on the trip."),
            shield, Todo("Switch it off before the queue", "Not when you're already at the desk."),
        )
        Trip.PROTEST -> listOf(
            updates, code, shield,
            Todo("Hide message previews", "In Settings, Notifications, so they don't show on the lock screen."),
            Todo("Write down a phone number", "On paper, for when your phone is off."),
            Todo("Switch it off early", "Before you think you might lose it, not after."),
        )
        Trip.REPAIR -> listOfNotNull(
            backup,
            if (f.isIphone) null
            else if (f.madeBy("samsung")) Todo("Turn on Maintenance mode", "It hides your data if they need the phone on. Look in Settings, Device care.")
            else Todo("Turn on Repair mode", "It hides your data if they need the phone on. Look in Settings, System. Not every phone has it."),
            Todo("Keep your passcode to yourself", "If they need it unlocked, type it in yourself and stay with it."),
            Todo("Take out your SIM", "And the memory card, if your phone has one."),
            Todo("Switch it off at the counter", "Ask if they can work with it off."),
        )
    }
}

/** Phones that switch off with the side button alone, because they have a Home button. */
private val HOME_BUTTON = setOf("iPhone10,1", "iPhone10,2", "iPhone10,4", "iPhone10,5", "iPhone12,8", "iPhone14,6")

fun offSteps(f: Facts): List<String> = when {
    f.isIphone && f.model in HOME_BUTTON -> listOf("Hold the lit side button", "Slide to power off")
    f.isIphone -> listOf(
        if (lightsFor(f) != null) "Hold the two lit buttons" else "Hold the side button and a volume button",
        "Let go when the sliders show. Holding on can call for help.", "Slide to power off",
    )
    f.madeBy("samsung") -> listOf("Hold the side button and volume down", "Tap Power off, then tap it again")
    else -> listOf("Hold power and volume up, or just power", "Tap Power off")
} + "Don't unlock it until it's back"

/** Where a button sits, as parts of the screen's height: its top and its length. */
class Light(val left: Boolean, val top: Float, val length: Float)

/**
 * The buttons to hold, taken from Apple's own device pictures in Xcode, in points from the top of the screen.
 * Null when Prybar doesn't know the phone's shape. The words are then enough.
 */
fun lightsFor(f: Facts): List<Light>? {
    if (!f.isIphone) return null
    // Screen height, then where volume down and the side button start, and how long they are.
    fun at(screen: Int, down: Int, side: Int, small: Int, big: Int) =
        listOf(Light(true, down / screen.toFloat(), small / screen.toFloat()), Light(false, side / screen.toFloat(), big / screen.toFloat()))
    return when (f.model) {
        "iPhone10,1", "iPhone10,4", "iPhone12,8", "iPhone14,6" -> listOf(Light(false, 77 / 667f, 68 / 667f))
        "iPhone10,2", "iPhone10,5" -> listOf(Light(false, 77 / 736f, 68 / 736f))
        "iPhone10,3", "iPhone10,6", "iPhone11,2", "iPhone12,3" -> at(812, 277, 211, 69, 113)
        "iPhone11,4", "iPhone11,6", "iPhone12,5" -> at(896, 277, 211, 69, 113)
        "iPhone11,8", "iPhone12,1" -> at(896, 246, 187, 69, 113)
        "iPhone13,1", "iPhone14,4" -> at(812, 275, 207, 72, 117)
        "iPhone13,2", "iPhone13,3", "iPhone14,2", "iPhone14,5", "iPhone14,7" -> at(844, 269, 208, 72, 117)
        "iPhone13,4", "iPhone14,3", "iPhone14,8" -> at(926, 311, 250, 72, 117)
        "iPhone15,2", "iPhone15,4" -> at(852, 303, 263, 68, 108)
        "iPhone15,3", "iPhone15,5" -> at(932, 302, 262, 68, 108)
        "iPhone16,1", "iPhone17,3" -> at(852, 282, 244, 64, 101)
        "iPhone16,2", "iPhone17,4" -> at(932, 327, 252, 64, 101)
        "iPhone17,1", "iPhone18,1", "iPhone18,3", "iPhone19,2" -> at(874, 282, 244, 64, 101)
        "iPhone17,2", "iPhone18,2", "iPhone19,3", "iPhone19,7" -> at(956, 336, 275, 64, 101)
        "iPhone18,4" -> at(912, 336, 275, 64, 101)
        "iPhone17,5", "iPhone18,5" -> at(844, 278, 240, 72, 117)
        else -> null
    }
}

/** Orange light on the edge of the screen, right beside the buttons to hold. */
@Composable
fun Lights(lights: List<Light>?, on: Boolean) {
    val calm = LocalCalm.current
    val shown by animateFloatAsState(if (on && lights != null) 1f else 0f, tween(if (calm) 0 else 500, if (on && !calm) 350 else 0))
    if (lights == null || shown == 0f) return
    val pulse = if (calm) null else rememberInfiniteTransition().animateFloat(.55f, 1f, infiniteRepeatable(tween(900, easing = EaseInOut), RepeatMode.Reverse))
    Canvas(Modifier.fillMaxSize()) {
        val wide = 5.dp.toPx()
        for (light in lights) {
            val top = light.top * size.height
            val length = light.length * size.height
            val x = if (light.left) 0f else size.width
            val glow = length * .85f
            val middle = Offset(x, top + length / 2)
            drawCircle(Brush.radialGradient(0f to Color(0xA6FF6A1E), .4f to Color(0x47FF5A14), 1f to Color(0x00FF5A14), center = middle, radius = glow), glow, middle, alpha = shown * (pulse?.value ?: 1f))
            drawRoundRect(Color(0xFFFFB27A), Offset(if (light.left) -wide else x - wide, top), Size(wide * 2, length), CornerRadius(wide), alpha = shown)
        }
    }
}

/** The panic button's words. Prybar can't restart a phone itself: no normal app can. */
class Panic(val now: String, val nowSteps: List<String>, val nowNote: String?, val setUp: String, val setUpSteps: List<String>, val note: String, val spots: List<Spot?> = emptyList())

/** The name the iPhone shortcut must have, so "Try it" can find it. */
const val PANIC = "Panic"
/** Other ways to start the shortcut, from Apple's own guides. */
val PANIC_PLACES = listOf(
    "Action button" to "Open Settings, then Action Button. Swipe to Shortcut, tap Choose a Shortcut and pick $PANIC.",
    "Double tap on the back" to "Open Settings, then Accessibility, Touch, Back Tap, Double Tap. Pick $PANIC.",
)
const val MAKE_SHORTCUT = "shortcuts://create-shortcut"
const val RUN_SHORTCUT = "shortcuts://run-shortcut?name=$PANIC"

fun panicFor(f: Facts): Panic = when {
    f.isIphone -> Panic(
        "Works now, no setup",
        listOf(
            if (f.model == "iPhone19,4") "Press and let go of the volume button nearest the side button" else "Press and let go of volume up",
            if (f.model == "iPhone19,4") "Press and let go of the other volume button" else "Press and let go of volume down",
            "Hold the side button until you see the Apple logo",
        ),
        "It takes 10 seconds or more, so ignore the power off slider. Let go of the volume buttons first, because holding them too can call emergency services.",
        "Or set up one button",
        listOf(
            "Tap Open Shortcuts below.",
            "Tap the button with lines at the top right. If it isn't there, go to step 3.",
            "Tap Search Actions at the bottom. Type shut down, then tap Shut Down in the list.",
            "Tap the blue Shut Down, then tap Restart in the menu.",
            "Tap New Shortcut at the top, then Rename. Type $PANIC, then tap the tick on the keyboard.",
            "Tap the i button at the bottom, then Add to Home Screen. Tap Add at the top right.",
        ),
        "It's one press, then Restart to confirm. A locked iPhone may ask you to unlock it first. If you can't, use the three buttons above.",
        listOf(null, Spot.LINES, Spot.SEARCH, Spot.BLUE, Spot.NAME, Spot.INFO),
    )
    f.madeBy("samsung") -> Panic(
        "Works now, no setup",
        listOf("Hold the side button and volume down", "Tap Restart, then tap it again"),
        "If the menu doesn't help, keep holding both buttons until the screen goes black.",
        "Make it one button",
        listOf("Open Settings, then Advanced features", "Tap Side button", "Under Press and hold, pick Power off menu"),
        NO_CONTROL,
    )
    else -> Panic(
        "Works now, no setup",
        listOf("Hold power and volume up, or just power", "Tap Restart"),
        if (f.madeBy("google")) "If the menu doesn't help, hold the power button for up to a minute." else null,
        "Make it one button",
        listOf("Open Settings, then System, then Gestures", "Tap Press and hold power button", "Pick Power menu"),
        (if (f.madeBy("google")) "On GrapheneOS, also look at Auto reboot in Settings, Security & privacy, Exploit protection. It restarts a locked phone by itself, and you can make the wait shorter.\n\n" else "Menu names can be a little different on your phone.\n\n") + NO_CONTROL,
    )
}

private const val NO_CONTROL = "Android doesn't let a normal app restart the phone. An app that opens the power menu for you needs control over your whole screen, so Prybar doesn't ask for it."
const val FIVE_PRESSES = "Don't use five quick presses of the power button for this. On many phones that calls emergency services."
