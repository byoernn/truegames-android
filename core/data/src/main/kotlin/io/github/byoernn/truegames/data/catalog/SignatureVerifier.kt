package io.github.byoernn.truegames.data.catalog

import com.google.crypto.tink.subtle.Ed25519Verify
import java.util.Base64

/** Verifies Ed25519 signatures with the embedded public keys (active first, then reserve). */
class SignatureVerifier(publicKeysBase64: List<String>) {
    private val verifiers = publicKeysBase64.mapNotNull { key ->
        runCatching { Base64.getDecoder().decode(key.trim()) }.getOrNull()
            ?.takeIf { it.size == Ed25519Verify.PUBLIC_KEY_LEN }
            ?.let(::Ed25519Verify)
    }

    val keyCount: Int get() = verifiers.size

    /** @return index of the key that verified, or -1. */
    fun verify(data: ByteArray, signatureText: String?): Int {
        if (signatureText.isNullOrBlank()) return -1
        val sig = runCatching { Base64.getDecoder().decode(signatureText.trim()) }.getOrNull() ?: return -1
        if (sig.size != Ed25519Verify.SIGNATURE_LEN) return -1
        return verifiers.indexOfFirst { runCatching { it.verify(sig, data) }.isSuccess }
    }
}
