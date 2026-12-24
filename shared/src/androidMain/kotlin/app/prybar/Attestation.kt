package app.prybar

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.prybar.core.AttestationReader
import app.prybar.core.SystemState
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec

/**
 * Asks the phone's secure hardware which system it started, using Android's key attestation.
 * It happens on the phone: a throwaway key is made, its certificate is read, and the key is deleted.
 * https://developer.android.com/privacy-and-security/security-key-attestation
 */
internal object Attestation {
    private const val ALIAS = "prybar-check"

    fun systemState(grapheneosKeys: List<String>): SystemState = runCatching {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val challenge = ByteArray(32).also { SecureRandom().nextBytes(it) }
        try {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
                initialize(
                    KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                        .setDigests(KeyProperties.DIGEST_SHA256)
                        .setAttestationChallenge(challenge)
                        .build(),
                )
                generateKeyPair()
            }
            val chain = store.getCertificateChain(ALIAS).map { it as X509Certificate }
            AttestationReader.systemState(chain, challenge, grapheneosKeys)
        } finally {
            runCatching { store.deleteEntry(ALIAS) }
        }
    }.getOrDefault(SystemState.UNKNOWN)
}
