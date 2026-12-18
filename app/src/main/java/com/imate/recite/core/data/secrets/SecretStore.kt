package com.imate.recite.core.data.secrets

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecretStore {
    fun save(key: String)
    fun get(): String?
    fun clear()
    fun configured(): Boolean
}

class KeystoreSecretStore(context: Context) : SecretStore {
    private val prefs = context.getSharedPreferences("api_secret", Context.MODE_PRIVATE)
    private val alias = "imate-deepseek-aes"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(): SecretKey = (store().getKey(alias, null) as? SecretKey) ?: KeyGenerator
        .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    @Synchronized override fun save(key: String) {
        require(key.isNotBlank() && key.length <= 500 && key.none { it.isWhitespace() }) { "Key 格式不合法" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(key.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }
    @Synchronized override fun get(): String? {
        val text = prefs.getString("ciphertext", null) ?: return null
        return try {
            val iv = Base64.decode(prefs.getString("iv", null), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, requireNotNull(store().getKey(alias, null)), GCMParameterSpec(128, iv))
            String(cipher.doFinal(Base64.decode(text, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: Exception) { throw IllegalStateException("API Key 无法解密，请清除后重新填写") }
    }
    @Synchronized override fun clear() { check(prefs.edit().clear().commit()); store().deleteEntry(alias) }
    override fun configured(): Boolean = prefs.contains("ciphertext")
}
