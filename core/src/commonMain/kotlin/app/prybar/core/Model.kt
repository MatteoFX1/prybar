package app.prybar.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable enum class Platform { @SerialName("ios") IOS, @SerialName("android") ANDROID }

/** Only the type of code. Prybar never asks for, sees or stores the code itself. */
@Serializable enum class Passcode {
    @SerialName("none") NONE,
    @SerialName("digits4") DIGITS_4,
    @SerialName("digits6") DIGITS_6,
    @SerialName("longDigits") LONG_DIGITS,
    @SerialName("letters") LETTERS,
}

@Serializable enum class Cable {
    @SerialName("blocked") BLOCKED,
    @SerialName("normal") NORMAL,
    @SerialName("always") ALWAYS,
    @SerialName("unknown") UNKNOWN,
}

@Serializable enum class SystemState {
    /** The maker's own system, checked by the phone's hardware. */
    @SerialName("stock") STOCK,
    @SerialName("grapheneos") GRAPHENEOS,
    /** Locked, but with a system signed by somebody we don't recognise. */
    @SerialName("other") OTHER,
    /** Bootloader unlocked: anybody holding the phone can change its system. */
    @SerialName("unlocked") UNLOCKED,
    @SerialName("unknown") UNKNOWN,
}

/** Everything Prybar knows about the phone. It lives in memory only. */
data class Facts(
    val platform: Platform,
    /** "iPhone18,1" on iPhone, "Pixel 10 Pro" on Android. */
    val model: String,
    val maker: String,
    /** "27.3.1" on iPhone, "17" on Android. */
    val os: String,
    /** Android only: "2026-12-05". */
    val patch: String? = null,
    val secureChip: Boolean? = null,
    /** Lockdown Mode on iPhone, Advanced Protection on Android. Null when it couldn't be read. */
    val shield: Boolean? = null,
    val shieldAvailable: Boolean = platform == Platform.IOS,
    val system: SystemState = SystemState.UNKNOWN,
    val usbDebugging: Boolean? = null,
    val chipMaker: String? = null,
    val passcode: Passcode? = null,
    val cable: Cable? = null,
    val switchesOff: Boolean? = null,
)

enum class Rating { HOLDS, SOME_GIVE, OPENS, UNSURE }

@Serializable enum class Strength {
    /** Shown publicly, or stated by the maker. */
    @SerialName("confirmed") CONFIRMED,
    /** From leaked documents that were reported on publicly. */
    @SerialName("leaked") LEAKED,
    /** Somebody says so, and nobody outside has checked it. */
    @SerialName("claimed") CLAIMED,
    /** Prybar's own reading of the facts. */
    @SerialName("reasoned") REASONED,
}

@Serializable data class Source(val title: String, val url: String, val date: String? = null)

@Serializable data class Group(
    val id: String,
    val platform: Platform,
    /** Model code to the name people know. */
    val models: Map<String, String> = emptyMap(),
    /** Used when no model matches: any phone by this maker ("*" is any maker at all). */
    val maker: String? = null,
    /** Newest software: an iOS version, or the oldest Android patch date that still counts as current. */
    val latest: String,
    /** The maker has stopped sending updates. */
    val ended: Boolean = false,
)

/** All the conditions given must be true. A condition left out is ignored. */
@Serializable data class When(
    val osBelow: String? = null,
    val osFrom: String? = null,
    val outdated: Boolean? = null,
    val passcode: List<Passcode>? = null,
    /** false also matches "couldn't tell", so a doubt never makes a phone look better. */
    val shield: Boolean? = null,
    val secureChip: Boolean? = null,
    val system: List<SystemState>? = null,
    val usbDebugging: Boolean? = null,
    val cable: List<Cable>? = null,
    val chipMaker: List<String>? = null,
)

/** One public fact. [off] and [locked]: 0 holds, 1 some give, 2 opens. */
@Serializable data class Finding(
    val id: String,
    val groups: List<String>,
    val off: Int = 0,
    val locked: Int = 0,
    @SerialName("when") val conditions: When = When(),
    val title: String,
    val text: String,
    val strength: Strength,
    val sources: List<String>,
    /** No setting or update can fix this. */
    val replace: Boolean = false,
)

@Serializable data class RiskList(
    val schema: Int,
    val date: String,
    val grapheneosKeys: List<String> = emptyList(),
    val groups: List<Group>,
    val findings: List<Finding>,
    val sources: Map<String, Source>,
)
