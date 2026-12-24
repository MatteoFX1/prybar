package app.prybar

import app.prybar.core.Facts

/** The only things Prybar needs from the phone itself. */
interface Phone {
    /** The platform, model, maker and software. Known at once, without asking anything. */
    val basics: Facts

    /** Android only: asks the phone to put Prybar's switch-off button on the Home Screen. Null where that isn't possible. */
    val addWidget: (() -> Unit)? get() = null

    /** Reads the model, software and settings. [grapheneosKeys] are the public fingerprints used to recognise GrapheneOS. */
    suspend fun read(grapheneosKeys: List<String>): Facts

    /** Downloads the public list. Sends nothing about the phone. Throws if it fails. */
    suspend fun download(url: String): String

    /** The phone is set to reduce motion, so nothing should move. */
    val calm: Boolean

    /** The last downloaded list. It's the only thing Prybar ever saves. */
    fun savedList(): String?
    fun saveList(text: String)
}

/** Where "Update list" gets the public list from. The app contacts nothing else, and only when the button is pressed. */
const val LIST_URL =
    "https://raw.githubusercontent.com/MatteoFX1/prybar/main/shared/src/commonMain/composeResources/files/known-risks.json"
