package dev.ellis.kampuzzz.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SessionData(
    val token: String,
    val idMhs: String,
    val name: String,
    val nim: String,
    val prodi: String,
)

/**
 * This object stores the session. The app encrypts the JWT with an Android Keystore AES-GCM key
 * before it writes to SharedPreferences. As a result, a rooted device or an adb copy of the prefs
 * file cannot get a usable token. If "Remember me" is off, the token stays in memory only.
 */
object Session {
    private const val PREFS = "kampuzzz.session"
    private const val K_TOKEN = "token"
    private const val K_ID = "id_mhs"
    private const val K_NAME = "name"
    private const val K_NIM = "nim"
    private const val K_PRODI = "prodi"
    private const val K_EMAIL = "email"
    private const val K_UJIAN_PW = "ujian_pw"

    @Volatile
    private var memoryToken: String? = null

    /** The presence call also needs this value. The object keeps it in memory, so it is available when "Remember me" is off. */
    @Volatile
    private var memoryIdMhs: String? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(
        context: Context,
        data: SessionData,
        email: String,
        remember: Boolean,
    ) {
        memoryToken = data.token
        memoryIdMhs = data.idMhs
        if (!remember) {
            prefs(context).edit {
                putString(K_EMAIL, email)
                remove(K_TOKEN)
                remove(K_ID)
                remove(K_NAME)
                remove(K_NIM)
                remove(K_PRODI)
            }
            return
        }
        val encrypted = runCatching { Crypto.encrypt(data.token) }.getOrNull()
        prefs(context).edit {
            putString(K_EMAIL, email)
            if (encrypted != null) putString(K_TOKEN, encrypted) else remove(K_TOKEN)
            putString(K_ID, data.idMhs)
            putString(K_NAME, data.name)
            putString(K_NIM, data.nim)
            putString(K_PRODI, data.prodi)
        }
    }

    fun token(context: Context): String? =
        memoryToken ?: prefs(context)
            .getString(K_TOKEN, null)
            ?.let { runCatching { Crypto.decrypt(it) }.getOrNull() }
            ?.also { memoryToken = it }

    fun data(context: Context): SessionData? {
        val token = token(context) ?: return null
        val p = prefs(context)
        return SessionData(
            token = token,
            idMhs = p.getString(K_ID, "").orEmpty(),
            name = p.getString(K_NAME, "").orEmpty(),
            nim = p.getString(K_NIM, "").orEmpty(),
            prodi = p.getString(K_PRODI, "").orEmpty(),
        )
    }

    fun idMhs(context: Context): String? = memoryIdMhs ?: prefs(context).getString(K_ID, null)?.also { memoryIdMhs = it }

    fun lastEmail(context: Context): String = prefs(context).getString(K_EMAIL, "").orEmpty()

    /** Password Cybercampus for the exam-schedule login. Encrypted with the same Keystore key as the token. */
    fun ujianPassword(context: Context): String? =
        prefs(context)
            .getString(K_UJIAN_PW, null)
            ?.let { runCatching { Crypto.decrypt(it) }.getOrNull() }

    fun saveUjianPassword(
        context: Context,
        password: String,
    ) {
        val encrypted = runCatching { Crypto.encrypt(password) }.getOrNull() ?: return
        prefs(context).edit { putString(K_UJIAN_PW, encrypted) }
    }

    fun clearUjianPassword(context: Context) {
        prefs(context).edit { remove(K_UJIAN_PW) }
    }

    /** This function removes the credential but keeps the email. The login screen can then prefill the email field. */
    fun clear(context: Context) {
        memoryToken = null
        memoryIdMhs = null
        prefs(context).edit {
            remove(K_TOKEN)
            remove(K_ID)
            remove(K_NAME)
            remove(K_NIM)
            remove(K_PRODI)
            remove(K_UJIAN_PW)
        }
    }

    private object Crypto {
        private const val ALIAS = "kampuzzz.token.v1"
        private const val IV_LEN = 12

        private fun key(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec
                    .Builder(
                        ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            return generator.generateKey()
        }

        fun encrypt(plain: String): String {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val out = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(out, Base64.NO_WRAP)
        }

        fun decrypt(stored: String): String {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            val iv = raw.copyOfRange(0, IV_LEN)
            val body = raw.copyOfRange(IV_LEN, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            return String(cipher.doFinal(body), Charsets.UTF_8)
        }
    }
}
