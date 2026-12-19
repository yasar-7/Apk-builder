package com.example.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class GitHubSessionMetadata(
    val isConnected: Boolean,
    val username: String,
    val scopes: String,
    val savedAtMs: Long,
    val expiresAtNote: String,
    val rateRemaining: Int,
    val rateLimit: Int,
    val rateResetEpoch: Long
)

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for storing the user's GitHub token.
 * Excluded from Android Auto Backup and Cloud Transfer via backup_rules.xml.
 */
class SecureTokenStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun saveToken(
        token: String,
        username: String = "",
        scopes: String = "",
        expiresAtNote: String = ""
    ) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))

        prefs.edit()
            .putString(KEY_TOKEN_CT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString(KEY_TOKEN_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_USERNAME, username)
            .putString(KEY_SCOPES, scopes)
            .putString(KEY_EXPIRES_NOTE, expiresAtNote)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply()
    }

    fun getToken(): String? {
        val ctB64 = prefs.getString(KEY_TOKEN_CT, null) ?: return null
        val ivB64 = prefs.getString(KEY_TOKEN_IV, null) ?: return null
        return try {
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun updateSessionInfo(
        username: String,
        scopes: String,
        rateRemaining: Int = -1,
        rateLimit: Int = -1,
        rateResetEpoch: Long = 0L
    ) {
        prefs.edit().apply {
            putString(KEY_USERNAME, username)
            putString(KEY_SCOPES, scopes)
            if (rateRemaining >= 0) putInt(KEY_RATE_REMAINING, rateRemaining)
            if (rateLimit >= 0) putInt(KEY_RATE_LIMIT, rateLimit)
            if (rateResetEpoch > 0L) putLong(KEY_RATE_RESET, rateResetEpoch)
        }.apply()
    }

    fun getMetadata(): GitHubSessionMetadata {
        val hasToken = !getToken().isNullOrBlank()
        return GitHubSessionMetadata(
            isConnected = hasToken,
            username = if (hasToken) prefs.getString(KEY_USERNAME, "").orEmpty() else "",
            scopes = if (hasToken) prefs.getString(KEY_SCOPES, "").orEmpty() else "",
            savedAtMs = if (hasToken) prefs.getLong(KEY_SAVED_AT, 0L) else 0L,
            expiresAtNote = if (hasToken) prefs.getString(KEY_EXPIRES_NOTE, "").orEmpty() else "",
            rateRemaining = prefs.getInt(KEY_RATE_REMAINING, -1),
            rateLimit = prefs.getInt(KEY_RATE_LIMIT, -1),
            rateResetEpoch = prefs.getLong(KEY_RATE_RESET, 0L)
        )
    }

    fun clearToken() {
        prefs.edit().clear().apply()
    }

    fun isTokenExpiredHint(): Boolean {
        val savedAt = prefs.getLong(KEY_SAVED_AT, 0L)
        if (savedAt == 0L) return false
        val note = prefs.getString(KEY_EXPIRES_NOTE, "").orEmpty().lowercase()
        val ageDays = (System.currentTimeMillis() - savedAt) / (1000L * 60L * 60L * 24L)
        return ("30" in note && ageDays >= 30) || ("7" in note && ageDays >= 7) || ("90" in note && ageDays >= 90)
    }

    /**
     * Strips tokens, Bearer headers, and common secret formats from logs before display or export.
     */
    fun sanitizeLogs(raw: String): String {
        var result = raw
        val activeToken = getToken()
        if (!activeToken.isNullOrBlank() && activeToken.length >= 8) {
            result = result.replace(activeToken, "[REDACTED_GITHUB_TOKEN]")
        }
        return Companion.sanitizeStatic(result)
    }

    companion object {
        private const val PREFS_NAME = "sonic_secure_prefs"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "sonic_github_token_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_TOKEN_CT = "gh_token_ct"
        private const val KEY_TOKEN_IV = "gh_token_iv"
        private const val KEY_USERNAME = "gh_username"
        private const val KEY_SCOPES = "gh_scopes"
        private const val KEY_EXPIRES_NOTE = "gh_expires_note"
        private const val KEY_SAVED_AT = "gh_saved_at"
        private const val KEY_RATE_REMAINING = "gh_rate_remaining"
        private const val KEY_RATE_LIMIT = "gh_rate_limit"
        private const val KEY_RATE_RESET = "gh_rate_reset"

        private val SECRET_PATTERNS = listOf(
            Regex("""gh[pousr]_[A-Za-z0-9_]{20,}""") to "[REDACTED_GH_TOKEN]",
            Regex("""github_pat_[A-Za-z0-9_]{20,}""") to "[REDACTED_GH_PAT]",
            Regex("""AIza[0-9A-Za-z\-_]{30,}""") to "[REDACTED_GOOGLE_KEY]",
            Regex("""sk-[A-Za-z0-9]{20,}""") to "[REDACTED_API_KEY]",
            Regex("""(?i)(bearer|token)\s+[A-Za-z0-9\-._~+/]+=*""") to "$1 [REDACTED]",
            Regex("""(?i)(password|storePassword|keyPassword)\s*[:=]\s*["'][^"']+["']""") to "$1 = \"[REDACTED]\""
        )

        fun sanitizeStatic(input: String): String {
            var out = input
            for ((regex, replacement) in SECRET_PATTERNS) {
                out = regex.replace(out, replacement)
            }
            return out
        }
    }
}
