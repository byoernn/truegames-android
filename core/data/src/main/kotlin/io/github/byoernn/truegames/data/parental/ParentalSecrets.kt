package io.github.byoernn.truegames.data.parental

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Rules for the parents' PIN. */
object ParentalPin {
    const val LENGTH = 6

    enum class Problem { FORMAT, TOO_SIMPLE }

    /** null = fine. Too simple: 111111, 123456, 654321 and the like. */
    fun check(pin: String): Problem? {
        if (pin.length != LENGTH || pin.any { it !in '0'..'9' }) return Problem.FORMAT
        val steps = pin.zipWithNext { a, b -> b - a }.toSet()
        return if (steps.size == 1 && steps.first() in -1..1) Problem.TOO_SIMPLE else null
    }
}

/** Recovery code: 12 characters (60 bits) without 1, I, L and O, shown as XXXX-XXXX-XXXX. */
object RecoveryCode {
    private const val ALPHABET = "023456789ABCDEFGHJKMNPQRSTUVWXYZ"
    private const val LENGTH = 12

    fun create(random: SecureRandom): String =
        (1..LENGTH).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("").chunked(4).joinToString("-")

    /** Spelling does not matter: case, spaces and dashes are ignored, O is read as 0. */
    fun normalize(input: String): String =
        input.uppercase().filter { it.isLetterOrDigit() }.replace('O', '0')
}

/**
 * Salted PBKDF2 hash. Six digits can be guessed by anyone who can read the file, but such a person can also
 * delete it. The hash protects the PIN itself, which parents may use elsewhere, too.
 */
@Serializable
internal data class SecretHash(val salt: String, val hash: String, val iterations: Int) {

    fun matches(secret: String): Boolean =
        MessageDigest.isEqual(Base64.getDecoder().decode(hash), derive(secret, Base64.getDecoder().decode(salt), iterations))

    companion object {
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256

        fun of(secret: String, iterations: Int, random: SecureRandom): SecretHash {
            val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
            return SecretHash(Base64.getEncoder().encodeToString(salt), Base64.getEncoder().encodeToString(derive(secret, salt, iterations)), iterations)
        }

        private fun derive(secret: String, salt: ByteArray, iterations: Int): ByteArray {
            val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, HASH_BITS)
            try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
        }
    }
}
