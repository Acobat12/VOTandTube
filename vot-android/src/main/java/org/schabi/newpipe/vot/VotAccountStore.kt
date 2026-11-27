package org.schabi.newpipe.vot

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

data class VotPendingLogin(val session: VotOAuthSession, val externalBrowser: Boolean)

class VotAccountStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "vot-yandex-account"))
    private val pendingFile = AtomicFile(File(context.noBackupFilesDir, "vot-yandex-pkce"))

    fun token(): String? = synchronized(LOCK) {
        runCatching {
            val account = read(file)
            account.getString("token").takeIf { account.getLong("expires") > System.currentTimeMillis() + 60000 }
        }.getOrNull()
    }

    fun save(token: String, expiresInSeconds: Long) = synchronized(LOCK) {
        require(token.isNotBlank() && token.length <= 8192)
        val expires = VotTokenLifetime.expiresAt(System.currentTimeMillis(), expiresInSeconds)
        write(file, JSONObject().put("token", token).put("expires", expires))
    }

    fun pendingSession(clientId: String, redirectUri: String): VotOAuthSession? = pendingLogin(clientId, redirectUri)?.session

    fun pendingLogin(clientId: String, redirectUri: String): VotPendingLogin? = synchronized(LOCK) {
        runCatching {
            val data = read(pendingFile)
            require(data.getLong("expires") > System.currentTimeMillis())
            if (data.getString("clientId") != clientId || data.getString("redirectUri") != redirectUri) {
                // A stale callback must not erase a newer login using another redirect.
                null
            } else {
                VotPendingLogin(
                    VotOAuthSession(clientId, redirectUri, data.getString("verifier"), data.getString("state")),
                    data.optBoolean("externalBrowser", true)
                )
            }
        }.getOrElse {
            pendingFile.delete()
            null
        }
    }

    fun savePendingSession(session: VotOAuthSession, externalBrowser: Boolean = true) = synchronized(LOCK) {
        write(
            pendingFile,
            JSONObject().put("clientId", session.clientId).put("redirectUri", session.redirectUri)
                .put("verifier", session.verifier).put("state", session.state)
                .put("externalBrowser", externalBrowser)
                .put("expires", System.currentTimeMillis() + 20 * 60 * 1000)
        )
    }

    fun clearPendingSession() = synchronized(LOCK) { pendingFile.delete() }

    private fun read(source: AtomicFile): JSONObject {
        val bytes = ByteBuffer.wrap(source.readFully())
        val iv = ByteArray(12).also { bytes.get(it) }
        val ciphertext = ByteArray(bytes.remaining()).also { bytes.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return JSONObject(cipher.doFinal(ciphertext).toString(Charsets.UTF_8))
    }

    private fun write(destination: AtomicFile, data: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.iv + cipher.doFinal(data.toString().toByteArray(Charsets.UTF_8))
        val output = destination.startWrite()
        try {
            output.write(encrypted)
            destination.finishWrite(output)
        } catch (error: Exception) {
            destination.failWrite(output)
            throw error
        }
    }

    fun clear() = synchronized(LOCK) {
        file.delete()
        pendingFile.delete()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
            )
        }.generateKey()
    }

    companion object {
        private val LOCK = Any()
        private const val ALIAS = "vot.yandex.oauth"
    }
}
