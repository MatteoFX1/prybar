package app.prybar

import app.prybar.core.*

class Help(val title: String, val why: String, val steps: List<String>, val cost: String?, val button: String = "Done, check again")

private val Facts.isIphone get() = platform == Platform.IOS
private val Facts.isGraphene get() = system == SystemState.GRAPHENEOS
private const val NAMES_DIFFER = "Menu names can be a little different on your phone."

fun helpFor(fix: Fix, f: Facts): Help = when (fix) {
    Fix.SET_PASSCODE, Fix.LONGER_PASSCODE -> Help(
        if (fix == Fix.SET_PASSCODE) "Set a passcode" else "Use a longer passcode",
        "If a tool gets past the wait between wrong guesses, only the length of your passcode is left. Six random letters and numbers take years to try. Six digits take less than a day.",
        if (f.isIphone) listOf(
            "Open Settings",
            "Tap Face ID & Passcode, or Touch ID & Passcode",
            if (fix == Fix.SET_PASSCODE) "Tap Turn Passcode On" else "Tap Change Passcode and enter your current one",
            "Tap Passcode Options, then Custom Alphanumeric Code",
            "Pick at least 6 random letters and numbers",
        ) else listOf(
            "Open Settings", "Tap Security & privacy, then Device unlock", "Tap Screen lock", "Choose Password",
            "Pick at least 8 random letters and numbers",
        ),
        "It takes a moment longer to type. Face or fingerprint unlock still works for everyday use.",
    )
    Fix.UPDATE -> Help(
        "Install the latest update",
        "Break-in tools depend on bugs, and updates remove them.",
        if (f.isIphone) listOf("Open Settings", "Tap General, then Software Update", "Install the newest version", "Turn on Automatic Updates")
        else listOf("Open Settings", "Tap System, then Software update", "Install the newest version and restart"),
        if (f.isIphone) null else "$NAMES_DIFFER If there's no update, your phone's maker hasn't sent one yet.",
    )
    Fix.SHIELD -> if (f.isIphone) Help(
        "Turn on Lockdown Mode",
        "It blocks cable connections while your iPhone is locked. In 2026 it stopped the FBI from getting data from a reporter's iPhone. It isn't proven against every tool.",
        listOf("Open Settings", "Tap Privacy & Security", "Tap Lockdown Mode, then Turn On Lockdown Mode"),
        "Some websites, message attachments and calls from strangers won't work as normal.",
    ) else Help(
        "Turn on Advanced Protection",
        "It turns on Android's strongest settings together. On some phones it also limits the cable to charging while the phone is locked.",
        listOf("Open Settings", "Tap Security & privacy", "Tap Advanced Protection and turn it on"),
        "You won't be able to install apps from outside an app store.",
    )
    Fix.CABLE -> if (f.isIphone) Help(
        "Block accessories while locked",
        "Most break-in tools plug into the charging port. This stops new accessories from talking to your locked iPhone.",
        listOf("Open Settings", "Tap Privacy & Security", "Tap Wired Accessories, near the bottom", "Choose Always Ask, or Automatically Allow When Unlocked"),
        "You may need to unlock your iPhone before a new accessory works. On older iOS versions the setting is called Accessories.",
    ) else Help(
        "Limit the USB-C port",
        "This turns off the port's data lines while your phone is locked.",
        listOf("Open Settings", "Tap Security & privacy, then Exploit protection", "Tap USB-C port", "Choose Charging-only when locked"),
        "You'll need to unlock the phone before connecting a new accessory.",
    )
    Fix.USB_DEBUGGING -> Help(
        "Turn off USB debugging",
        "It's a setting for app developers. It opens your phone up to computers you've trusted.",
        listOf("Open Settings", "Tap System, then Developer options", "Turn off USB debugging"),
        NAMES_DIFFER,
    )
    Fix.LOCK_BOOTLOADER -> Help(
        "Lock the bootloader",
        "It's the lock on your phone's startup. While it's open, someone holding the phone can change its system.",
        listOf("Back up everything first", "Follow your phone maker's guide to lock the bootloader, or the guide for the system you installed"),
        "Locking it erases the whole phone. If the system isn't genuine, the phone may not start again.",
    )
    Fix.REPLACE -> Help(
        "Replace this phone when you can",
        "Its weak spot can't be fixed by a setting or an update.",
        listOf(
            "Until then, use a long passcode with letters and numbers",
            "Switch the phone off when it matters",
            "When you buy the next one, check how many years of updates it will get",
        ),
        null, "Back to my rating",
    )
    Fix.SWITCH_OFF -> Help(
        "Switch it off when it matters",
        "Once you've unlocked your phone, the keys to your data stay in its memory, even with the screen locked. Switching it off clears them.",
        if (f.isIphone) listOf("Hold the side button and a volume button", "Slide to power off", "Don't unlock it again until you have it back")
        else listOf("Hold the power button, or power and volume up", "Tap Power off", "Don't unlock it again until you have it back"),
        "You can't get calls or messages while it's off.", "Back to my rating",
    )
}

class Question(val title: String, val hint: String, val options: List<Pair<String, Facts>>)

/** Only asks what the phone couldn't tell us. Three questions at most. */
fun questionsFor(read: Facts): List<(Facts) -> Question> = buildList {
    // Android gives a strength band, and "medium" or "strong" can each be more than one kind of code.
    if (read.passcode in listOf(null, Passcode.DIGITS_6, Passcode.LONG_DIGITS)) add { f ->
        val choices = when (read.passcode) {
            Passcode.DIGITS_6 -> listOf(
                "4 digits" to Passcode.DIGITS_4, "5 to 7 digits" to Passcode.DIGITS_6, "A short password" to Passcode.DIGITS_6,
            )
            Passcode.LONG_DIGITS -> listOf("Only numbers" to Passcode.LONG_DIGITS, "Letters and numbers" to Passcode.LETTERS)
            else -> listOf(
                "4 digits${if (f.isIphone) "" else ", or a pattern"}" to Passcode.DIGITS_4, "6 digits" to Passcode.DIGITS_6,
                "Longer number" to Passcode.LONG_DIGITS, "Letters and numbers" to Passcode.LETTERS,
            )
        }
        Question(
            "What kind of passcode do you use?", "Never type your real passcode here. We only need the type.",
            choices.map { (label, code) -> label to f.copy(passcode = code) },
        )
    }
    if (read.isIphone) add { f ->
        Question(
            "Can accessories connect while your iPhone is locked?",
            "Look in Settings, Privacy & Security, Wired Accessories. If you've never changed it, pick the second one.",
            listOf(
                "It always asks me" to Cable.BLOCKED, "Only after I unlock it" to Cable.NORMAL,
                "Always allowed" to Cable.ALWAYS, "Not sure" to Cable.UNKNOWN,
            ).map { (label, cable) -> label to f.copy(cable = cable) },
        )
    } else if (read.isGraphene) add { f ->
        Question(
            "What is your USB-C port set to?",
            "Look in Settings, Security & privacy, Exploit protection, USB-C port. If you've never changed it, pick the second one.",
            listOf(
                "Off, or charging-only" to Cable.BLOCKED, "Charging-only when locked" to Cable.NORMAL,
                "On" to Cable.ALWAYS, "Not sure" to Cable.UNKNOWN,
            ).map { (label, cable) -> label to f.copy(cable = cable) },
        )
    }
    add { f ->
        Question(
            "Do you switch your phone off when it matters?",
            "For example at a border, at a protest, or before leaving it at a repair shop.",
            listOf("Yes" to f.copy(switchesOff = true), "No, or not always" to f.copy(switchesOff = false)),
        )
    }
}

/** Every single thing Prybar looked at. */
fun rowsFor(f: Facts, name: String, onList: Boolean): List<Pair<String, String>> = buildList {
    fun yes(b: Boolean?, on: String, off: String) = when (b) { true -> on; false -> off; null -> "Couldn't tell" }
    add("Phone" to if (onList) name else "$name (not on the list)")
    if (f.isIphone) {
        add("System" to "iOS ${f.os}")
        add("Passcode" to if (f.passcode == Passcode.NONE) "Not set" else "Set")
        add("Lockdown Mode" to yes(f.shield, "On", "Off"))
    } else {
        add("Android version" to f.os)
        add("System" to when (f.system) {
            SystemState.STOCK -> "Genuine"
            SystemState.GRAPHENEOS -> "GrapheneOS, genuine"
            SystemState.OTHER -> "Not recognised"
            SystemState.UNLOCKED -> "Startup lock is open"
            SystemState.UNKNOWN -> "Couldn't check"
        })
        add("Security update" to (f.patch?.let(::niceDate) ?: "Couldn't tell"))
        add("Separate security chip" to yes(f.secureChip, "Yes", "Not reported"))
        add("Screen lock" to when (f.passcode) {
            Passcode.NONE -> "Not set"
            Passcode.DIGITS_4 -> "Weak"
            Passcode.DIGITS_6 -> "Medium"
            null -> "Couldn't tell"
            else -> "Strong"
        })
        add("Advanced Protection" to if (!f.shieldAvailable) "Needs Android 16" else yes(f.shield, "On", "Off"))
        add("USB debugging" to yes(f.usbDebugging, "On", "Off"))
    }
}

val Strength.words get() = when (this) {
    Strength.CONFIRMED -> "Confirmed"
    Strength.LEAKED -> "Leaked, not confirmed"
    Strength.CLAIMED -> "Only claimed"
    Strength.REASONED -> "Our own reading"
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "2026-12-24" to "24 Dec 2026". */
fun niceDate(iso: String): String {
    val p = iso.split("-").mapNotNull { it.toIntOrNull() }
    return if (p.size == 3 && p[1] in 1..12) "${p[2]} ${MONTHS[p[1] - 1]} ${p[0]}" else iso
}

/** The one line you see after an update. */
fun lineFor(c: Changes): String = when {
    c.ratingChanged -> "Updated. Your rating has changed."
    c.yours.isEmpty() && c.gone.isEmpty() -> if (c.latest != null) "Updated. There's newer software for your phone." else "Updated. Nothing new affects your ${c.name}."
    c.yours.size == 1 -> "Updated. 1 report about your ${c.name} is new."
    c.yours.isEmpty() -> "Updated. The list says less about your ${c.name} than before."
    else -> "Updated. ${c.yours.size} reports about your ${c.name} are new."
}

fun rowsFor(c: Changes): List<Pair<String, String>> = buildList {
    add("Your ${c.name}" to when (c.yours.size) { 0 -> "Nothing new"; 1 -> "1 new report"; else -> "${c.yours.size} new reports" })
    val before = c.before
    val after = c.after
    if (before != null && after != null) {
        fun move(a: Rating, b: Rating) = if (a == b) "Same, ${b.word}" else "${a.word}, now ${b.word}"
        add("Switched off" to move(before.off, after.off))
        add("Locked" to move(before.locked, after.locked))
    }
    c.latest?.let { add("Newest software" to if (it.count { ch -> ch == '-' } == 2) "Update from ${niceDate(it)}" else "iOS $it") }
    add("Other phones" to when (c.others.size) { 0 -> "Nothing new"; 1 -> "1 new report"; else -> "${c.others.size} new reports" })
}
