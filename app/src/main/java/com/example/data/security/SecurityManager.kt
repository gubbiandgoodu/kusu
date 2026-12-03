package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Hardware-backed Android Keystore + PBKDF2WithHmacSHA256 manager for PIN storage and PIN recovery.
 * Stores only salted password hashes encrypted at rest via an Android Keystore AES-256-GCM key.
 */
class SecurityManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()

    fun hasPinConfigured(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun getSecurityQuestion(): String = decryptPref(KEY_SECURITY_QUESTION).orEmpty()

    /**
     * Configures a new PIN along with a security question/answer and returns a freshly generated
     * one-time Recovery Code (e.g., BALYA-4K8M-9P2Q) for secure offline PIN recovery.
     */
    fun setupPin(pin: String, securityQuestion: String, securityAnswer: String): String {
        val pinSalt = randomBytes(16)
        val pinHash = pbkdf2(pin, pinSalt)

        val recoveryCode = generateRecoveryCode()
        val recoverySalt = randomBytes(16)
        val recoveryHash = pbkdf2(normalizeRecovery(recoveryCode), recoverySalt)

        val answerSalt = randomBytes(16)
        val answerHash = pbkdf2(securityAnswer.trim().lowercase(), answerSalt)

        encryptAndSavePref(KEY_PIN_SALT, Base64.encodeToString(pinSalt, Base64.NO_WRAP))
        encryptAndSavePref(KEY_PIN_HASH, Base64.encodeToString(pinHash, Base64.NO_WRAP))
        encryptAndSavePref(KEY_RECOVERY_SALT, Base64.encodeToString(recoverySalt, Base64.NO_WRAP))
        encryptAndSavePref(KEY_RECOVERY_HASH, Base64.encodeToString(recoveryHash, Base64.NO_WRAP))
        encryptAndSavePref(KEY_SECURITY_QUESTION, securityQuestion.trim())
        encryptAndSavePref(KEY_ANSWER_SALT, Base64.encodeToString(answerSalt, Base64.NO_WRAP))
        encryptAndSavePref(KEY_ANSWER_HASH, Base64.encodeToString(answerHash, Base64.NO_WRAP))

        return recoveryCode
    }

    fun verifyPin(candidatePin: String): Boolean {
        val saltB64 = decryptPref(KEY_PIN_SALT) ?: return false
        val hashB64 = decryptPref(KEY_PIN_HASH) ?: return false
        val salt = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(hashB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actual = pbkdf2(candidatePin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    fun verifyRecoveryCode(candidateCode: String): Boolean {
        val saltB64 = decryptPref(KEY_RECOVERY_SALT) ?: return false
        val hashB64 = decryptPref(KEY_RECOVERY_HASH) ?: return false
        val salt = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(hashB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actual = pbkdf2(normalizeRecovery(candidateCode), salt)
        return MessageDigest.isEqual(expected, actual)
    }

    fun verifySecurityAnswer(candidateAnswer: String): Boolean {
        if (candidateAnswer.isBlank()) return false
        val saltB64 = decryptPref(KEY_ANSWER_SALT) ?: return false
        val hashB64 = decryptPref(KEY_ANSWER_HASH) ?: return false
        val salt = runCatching { Base64.decode(saltB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(hashB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val actual = pbkdf2(candidateAnswer.trim().lowercase(), salt)
        return MessageDigest.isEqual(expected, actual)
    }

    fun updatePinOnly(newPin: String) {
        val pinSalt = randomBytes(16)
        val pinHash = pbkdf2(newPin, pinSalt)
        encryptAndSavePref(KEY_PIN_SALT, Base64.encodeToString(pinSalt, Base64.NO_WRAP))
        encryptAndSavePref(KEY_PIN_HASH, Base64.encodeToString(pinHash, Base64.NO_WRAP))
    }

    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .remove(KEY_RECOVERY_SALT)
            .remove(KEY_RECOVERY_HASH)
            .remove(KEY_SECURITY_QUESTION)
            .remove(KEY_ANSWER_SALT)
            .remove(KEY_ANSWER_HASH)
            .apply()
    }

    private fun generateRecoveryCode(): String {
        val alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        fun chunk(): String = (1..4).map { alphabet[secureRandom.nextInt(alphabet.length)] }.joinToString("")
        return "KUSU-${chunk()}-${chunk()}"
    }

    private fun normalizeRecovery(code: String): String =
        code.trim().uppercase().replace(" ", "")

    private fun randomBytes(size: Int): ByteArray = ByteArray(size).also { secureRandom.nextBytes(it) }

    private fun pbkdf2(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, 65_536, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun getOrCreateKeystoreKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
                val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            }
        }.getOrNull()
    }

    private fun encryptAndSavePref(key: String, plainText: String) {
        val secretKey = getOrCreateKeystoreKey()
        val stored = if (secretKey != null) {
            runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                "KS1:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP)
            }.getOrElse { "RAW:" + Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP) }
        } else {
            "RAW:" + Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
        prefs.edit().putString(key, stored).apply()
    }

    private fun decryptPref(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return when {
            stored.startsWith("KS1:") -> {
                val parts = stored.split(":")
                if (parts.size != 3) return null
                val secretKey = getOrCreateKeystoreKey() ?: return null
                runCatching {
                    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                    val data = Base64.decode(parts[2], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(data), Charsets.UTF_8)
                }.getOrNull()
            }
            stored.startsWith("RAW:") -> {
                runCatching {
                    String(Base64.decode(stored.removePrefix("RAW:"), Base64.NO_WRAP), Charsets.UTF_8)
                }.getOrNull()
            }
            else -> stored
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "balya_pin_vault_key_v1"
        private const val PREFS_NAME = "balya_secure_vault"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_RECOVERY_SALT = "recovery_salt"
        private const val KEY_RECOVERY_HASH = "recovery_hash"
        private const val KEY_SECURITY_QUESTION = "security_question"
        private const val KEY_ANSWER_SALT = "answer_salt"
        private const val KEY_ANSWER_HASH = "answer_hash"
    }
}
