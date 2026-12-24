package app.prybar.core

import java.security.MessageDigest
import java.security.cert.X509Certificate

/** Reads the certificate Android's secure hardware makes about the phone it's in. */
object AttestationReader {
    private const val EXTENSION = "1.3.6.1.4.1.11129.2.1.17"

    /** SHA-256 of the public keys at https://android.googleapis.com/attestation/root (read 24 Dec 2026). */
    private val GOOGLE_ROOTS = setOf(
        "feb2ea7551ee316ed4bb443c8293b884dbfdea40b603ee3e4f4a897e4580fbae",
        "3ee44512a1af2beb39c889490c60ea3f82e43f5d5a5532f5ab9419f676cd07ec",
        "448683040b314116a2de8d318812da1d14ee2102a661859d8a8750ab1e4234c1",
    )

    /** Anything unexpected gives UNKNOWN, which is never rated better than a normal phone. */
    fun systemState(chain: List<X509Certificate>, challenge: ByteArray?, grapheneosKeys: List<String>): SystemState = runCatching {
        chain.zipWithNext { cert, issuer -> cert.verify(issuer.publicKey) }
        if (sha256(chain.last().publicKey.encoded) !in GOOGLE_ROOTS) return SystemState.UNKNOWN

        val wrapped = chain.first().getExtensionValue(EXTENSION) ?: return SystemState.UNKNOWN
        val fields = Der.parse(Der.parse(wrapped).single().bytes).single().children()
        // 1: how well the key is protected (0 is software only). 4: our challenge. 7: facts vouched for by hardware.
        if (fields[1].bytes.single().toInt() == 0) return SystemState.UNKNOWN
        if (challenge != null && !fields[4].bytes.contentEquals(challenge)) return SystemState.UNKNOWN
        val rootOfTrust = fields[7].children().first { it.tag == 704 }.children().single().children()
        val bootKey = rootOfTrust[0].bytes.toHex()
        val locked = rootOfTrust[1].bytes.single().toInt() != 0
        val state = rootOfTrust[2].bytes.single().toInt()
        when {
            !locked || state >= 2 -> SystemState.UNLOCKED
            state == 0 -> SystemState.STOCK
            bootKey in grapheneosKeys -> SystemState.GRAPHENEOS
            else -> SystemState.OTHER
        }
    }.getOrDefault(SystemState.UNKNOWN)

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
}

/** Just enough DER to read the attestation certificate. Throws on anything malformed. */
internal class Der(val tag: Int, val bytes: ByteArray) {
    fun children() = parse(bytes)

    companion object {
        fun parse(data: ByteArray): List<Der> {
            val out = mutableListOf<Der>()
            var i = 0
            fun next() = data[i++].toInt() and 0xff
            while (i < data.size) {
                var tag = next() and 0x1f
                if (tag == 0x1f) {
                    tag = 0
                    do { val b = next(); tag = (tag shl 7) or (b and 0x7f); require(tag < 1 shl 20) } while (b and 0x80 != 0)
                }
                var length = next()
                if (length and 0x80 != 0) {
                    val count = length and 0x7f
                    require(count in 1..3)
                    length = 0
                    repeat(count) { length = (length shl 8) or next() }
                }
                require(length <= data.size - i)
                out += Der(tag, data.copyOfRange(i, i + length))
                i += length
            }
            return out
        }
    }
}
