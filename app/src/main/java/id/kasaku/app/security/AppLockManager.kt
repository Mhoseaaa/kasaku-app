package id.kasaku.app.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppLockManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    @Volatile private var lastBackgroundAtMillis = 0L

    init {
        val enabled = prefs.getBoolean(KEY_ENABLED, false) && !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()
        _isEnabled.value = enabled
        _isLocked.value = enabled
    }

    fun onAppBackground() {
        if (_isEnabled.value) {
            lastBackgroundAtMillis = System.currentTimeMillis()
        }
    }

    fun onAppResume() {
        if (!_isEnabled.value) {
            _isLocked.value = false
            return
        }
        val elapsed = System.currentTimeMillis() - lastBackgroundAtMillis
        if (lastBackgroundAtMillis > 0L && elapsed >= LOCK_GRACE_MS) {
            _isLocked.value = true
        }
    }

    fun setPin(rawPin: String): Boolean {
        val clean = rawPin.trim()
        if (clean.length !in 4..6 || !clean.all(Char::isDigit)) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        val hash = hashPin(clean, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_ENABLED, true)
            .apply()
        _isEnabled.value = true
        _isLocked.value = false
        return true
    }

    fun verifyAndUnlock(rawPin: String): Boolean {
        val clean = rawPin.trim()
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val actual = hashPin(clean, salt)
        return if (MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())) {
            _isLocked.value = false
            true
        } else {
            false
        }
    }

    fun markUnlockedByDeviceCredential() {
        _isLocked.value = false
    }

    fun disableLock() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .putBoolean(KEY_ENABLED, false)
            .apply()
        _isEnabled.value = false
        _isLocked.value = false
    }

    private fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return digest.toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    companion object {
        private const val PREFS_NAME = "kasaku_app_lock"
        private const val KEY_ENABLED = "lock_enabled"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val LOCK_GRACE_MS = 30_000L
    }
}
