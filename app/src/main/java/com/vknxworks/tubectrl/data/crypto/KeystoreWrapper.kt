package com.vknxworks.tubectrl.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Wraps the data key with AES-256-GCM keys in the Android Keystore (not exportable, no fingerprint or PIN needed):
 *
 *     "TUBECTRL-KEY2" | name of the key (12 letters) | IV (12, chosen by the Keystore) | ciphertext + tag
 *
 * Every [wrap] makes a key of its own, so two wraps don't depend on the same one. New keys are never made in the
 * separate security chip (StrongBox): keys there can stop working after a system update of the phone. Files from
 * before ("TUBECTRL-KEY1", made with the key [alias], maybe in that chip) can still be read. Reading never makes,
 * replaces or deletes a key.
 */
class KeystoreWrapper(private val alias: String) : KeyWrapper {
    override fun wrap(plain: ByteArray): ByteArray {
        val name = ByteArray(NAME_LEN / 2).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, make(alias + "_" + name))
        val iv = cipher.iv
        if (iv == null || iv.size != IV_LEN) throw IllegalStateException("unexpected IV")
        return MAGIC + name.toByteArray(Charsets.US_ASCII) + iv + cipher.doFinal(plain)
    }

    override fun unwrap(wrapped: ByteArray): ByteArray {
        val at = if (isOld(wrapped)) OLD_MAGIC.size else MAGIC.size + NAME_LEN
        if (!isOld(wrapped) && !starts(wrapped, MAGIC) || wrapped.size <= at + IV_LEN) throw IllegalStateException("not a key file")
        val name = if (isOld(wrapped)) alias else alias + "_" + String(wrapped, MAGIC.size, NAME_LEN, Charsets.US_ASCII)
        return try {
            open(name, wrapped, at)
        } catch (e: Exception) {
            // The secure storage is sometimes busy for a moment.
            Thread.sleep(200)
            open(name, wrapped, at)
        }
    }

    override fun isOld(wrapped: ByteArray): Boolean = starts(wrapped, OLD_MAGIC)

    private fun open(name: String, wrapped: ByteArray, at: Int): ByteArray {
        val key = KeyStore.getInstance(PROVIDER).apply { load(null) }.getKey(name, null) as? SecretKey ?: throw IllegalStateException("the Keystore key is gone")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, wrapped, at, IV_LEN))
        return cipher.doFinal(wrapped, at + IV_LEN, wrapped.size - at - IV_LEN)
    }

    private fun make(name: String): SecretKey {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun starts(bytes: ByteArray, magic: ByteArray) = bytes.size >= magic.size && magic.indices.all { bytes[it] == magic[it] }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        val OLD_MAGIC = "TUBECTRL-KEY1".toByteArray(Charsets.US_ASCII)
        val MAGIC = "TUBECTRL-KEY2".toByteArray(Charsets.US_ASCII)
        const val NAME_LEN = 12
        const val IV_LEN = 12
    }
}
