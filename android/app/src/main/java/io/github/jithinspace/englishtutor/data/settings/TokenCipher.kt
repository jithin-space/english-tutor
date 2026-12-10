package io.github.jithinspace.englishtutor.data.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/** Encrypts the API token before it is written to disk. */
interface TokenCipher {
    fun encrypt(plaintext: String): String

    /** Returns null if the ciphertext cannot be decrypted, for example after the key was lost. */
    fun decrypt(ciphertext: String): String?
}

/**
 * AES-256-GCM with a key that never leaves the Android Keystore.
 * Output is base64 of: IV length (1 byte), IV, ciphertext with tag.
 * See docs/adr/0002-android-client-stack.md for why this replaces EncryptedSharedPreferences.
 */
class KeystoreTokenCipher
    @Inject
    constructor() : TokenCipher {
        override fun encrypt(plaintext: String): String {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val iv = cipher.iv
            val sealed = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val out = byteArrayOf(iv.size.toByte()) + iv + sealed
            return Base64.getEncoder().encodeToString(out)
        }

        override fun decrypt(ciphertext: String): String? =
            try {
                val data = Base64.getDecoder().decode(ciphertext)
                val ivLength = data[0].toInt()
                val iv = data.copyOfRange(1, 1 + ivLength)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
                String(cipher.doFinal(data, 1 + ivLength, data.size - 1 - ivLength), Charsets.UTF_8)
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IndexOutOfBoundsException) {
                null
            }

        private fun key(): SecretKey {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec
                    .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .build(),
            )
            return generator.generateKey()
        }

        private companion object {
            const val ANDROID_KEYSTORE = "AndroidKeyStore"
            const val KEY_ALIAS = "english_tutor_api_token"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val KEY_BITS = 256
            const val TAG_BITS = 128
        }
    }
