package app.prybar.core

import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import kotlin.test.*

/** Certificates from real phones, published by Google at github.com/android/keyattestation (Apache 2.0). */
class AttestationTest {
    private fun chain(name: String) = javaClass.getResourceAsStream("/attestation/$name.pem")!!.use { input ->
        CertificateFactory.getInstance("X.509").generateCertificates(input).map { it as X509Certificate }
    }
    private fun state(name: String, challenge: ByteArray? = null) = AttestationReader.systemState(chain(name), challenge, emptyList())

    @Test fun realPhones() {
        for (name in listOf("akita-sdk34-TEE_EC_NONE", "caiman-sdk36-TEE_EC_RKP", "tegu-sdk36-SB_EC_2026_ROOT", "blueline-sdk28-TEE_EC_NONE", "sony-xperia10-iii-sdk33-TEE_EC"))
            println("$name: ${state(name)}")
        assertEquals(SystemState.STOCK, state("caiman-sdk36-TEE_EC_RKP"))
        assertEquals(SystemState.STOCK, state("tegu-sdk36-SB_EC_2026_ROOT"))
    }

    @Test fun fakesAreNotTrusted() {
        val good = "caiman-sdk36-TEE_EC_RKP"
        assertEquals(SystemState.UNKNOWN, state(good, ByteArray(32)), "an old certificate played back")
        assertEquals(SystemState.UNKNOWN, AttestationReader.systemState(chain(good).dropLast(1), null, emptyList()), "no Google root")
        assertEquals(SystemState.UNKNOWN, AttestationReader.systemState(chain(good).drop(1), null, emptyList()), "no facts")
        assertEquals(SystemState.UNKNOWN, AttestationReader.systemState(chain("akita-sdk34-TEE_EC_NONE").take(1) + chain(good).drop(1), null, emptyList()), "mixed")
        assertEquals(SystemState.UNKNOWN, AttestationReader.systemState(emptyList(), null, emptyList()))
    }
}
