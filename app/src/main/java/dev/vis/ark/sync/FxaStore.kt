package dev.vis.ark.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Firefox Accounts state (tokens, scoped keys, device id) on disk.
 *
 * The blob is FirefoxAccount.toJson() encrypted with AES-256-GCM under an Android Keystore key, the
 * same pattern as the password vault. Tokens never touch SharedPreferences and are never logged.
 */
object FxaStore {
    private const val ALIAS = "ark_fxa_v1"
    private const val FILE = "fxa.bin"

    private var file: File? = null

    fun init(ctx: Context) {
        if (file == null) file = File(ctx.applicationContext.filesDir, FILE)
    }

    fun read(): String? {
        val f = file ?: return null
        if (!f.exists()) return null
        return runCatching { String(decrypt(f.readBytes()), Charsets.UTF_8) }.getOrNull()
    }

    fun write(json: String) {
        val f = file ?: return
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeBytes(encrypt(json.toByteArray(Charsets.UTF_8)))
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    fun clear() {
        file?.delete()
    }

    fun exists(): Boolean = file?.exists() == true

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    private fun decrypt(blob: ByteArray): ByteArray {
        val n = blob[0].toInt()
        val iv = blob.copyOfRange(1, 1 + n)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return c.doFinal(blob, 1 + n, blob.size - 1 - n)
    }
}
