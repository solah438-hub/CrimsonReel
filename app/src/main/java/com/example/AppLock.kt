package com.example

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.*
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class LockMethod(val label: String) {
    NONE("Off"), PIN("PIN"), PATTERN("Pattern");

    fun accepts(value: String) = when (this) {
        NONE -> false
        PIN -> value.length in 4..12 && value.all { it in '0'..'9' }
        PATTERN -> value.length in 4..9 && value.all { it in '0'..'8' } && value.toSet().size == value.length
    }
}

internal fun lockExpired(leftAt: Long, now: Long, seconds: Int): Boolean =
    seconds <= 0 || now < leftAt || now - leftAt >= seconds * 1000L

internal fun retryDelay(failures: Int) =
    if (failures < 5) 0L else 30000L shl (failures - 5).coerceAtMost(5)

class AppLock(private val context: Context) {
    private val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)
    var method by mutableStateOf(LockMethod.valueOf(prefs.getString("method", "NONE")!!))
        private set
    val enabled get() = method != LockMethod.NONE
    var biometrics by mutableStateOf(prefs.getBoolean("bio", false))
        private set
    var timeout by mutableIntStateOf(prefs.getInt("seconds", 0))
        private set
    var locked by mutableStateOf(enabled)
        private set
    private var visible = 0
    private var leftAt: Long? = null
    private val mutex = Mutex()
    private val timer = android.os.Handler(android.os.Looper.getMainLooper())
    private val expire = Runnable { if (visible == 0 && enabled) lock() }
    private var epoch by mutableIntStateOf(0)
    val session get() = epoch
    private var promptedSession: Int? = null

    // Android may resume the activity again when the biometric dialog closes.
    // Only a new locked visit gets an automatic attempt. Manual retry stays available.
    fun claimAutomaticPrompt(expectedSession: Int): Boolean {
        if (!locked || !biometrics || visible == 0 || expectedSession != epoch || promptedSession == epoch) return false
        promptedSession = epoch
        return true
    }

    fun enter() {
        timer.removeCallbacks(expire)
        if (visible++ == 0) {
            if (enabled && leftAt?.let { lockExpired(it, SystemClock.elapsedRealtime(), timeout) } == true) lock()
            leftAt = null
        }
    }

    fun leave(changing: Boolean) {
        visible = (visible - 1).coerceAtLeast(0)
        if (visible == 0 && !changing) {
            epoch++
            leftAt = SystemClock.elapsedRealtime()
            if (enabled && !locked) {
                if (timeout == 0) lock() else timer.postDelayed(expire, timeout * 1000L)
            }
        }
    }

    fun lock() {
        epoch++
        locked = enabled
    }

    fun lockAfterInactivity() {
        if (!enabled) return
        lock()
        // Wait for a deliberate unlock or the next visit before scanning again.
        promptedSession = epoch
    }

    fun unlock(expectedSession: Int) {
        if (visible > 0 && epoch == expectedSession) locked = false
    }

    fun changeTimeout(value: Int) {
        if (locked) return
        prefs.edit().putInt("seconds", value).apply()
        timeout = value
    }

    fun changeBiometrics(value: Boolean) {
        if (locked || !enabled) return
        prefs.edit().putBoolean("bio", value).apply()
        biometrics = value
    }

    private fun verifier(type: LockMethod, value: String, salt: ByteArray, create: Boolean): ByteArray {
        val alias = "crimsonreel.app_lock.v1"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val key = store.getKey(alias, null) as? SecretKey ?: run {
            check(create)
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setDigests(KeyProperties.DIGEST_SHA256).build())
                generateKey()
            }
        }
        return Mac.getInstance("HmacSHA256").run {
            init(key)
            update(salt)
            doFinal((type.name + "/" + value).toByteArray())
        }
    }

    suspend fun configure(type: LockMethod, value: String) = mutex.withLock {
        check(!locked)
        val expected = epoch
        val edit = prefs.edit().clear()
        if (type != LockMethod.NONE) {
            require(type.accepts(value))
            val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val proof = withContext(Dispatchers.IO) { verifier(type, value, salt, true) }
            edit.putString("method", type.name).putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("proof", Base64.encodeToString(proof, Base64.NO_WRAP))
                .putInt("seconds", timeout).putBoolean("bio", biometrics)
        }
        check(expected == epoch && !locked)
        check(edit.commit())
        method = type
        if (enabled) com.example.ytdlp.DownloadNotificationHelper.cancelContinueWatching(context)
        if (!enabled) {
            timeout = 0
            biometrics = false
        }
    }

    fun waitSeconds(): Long {
        val remaining = prefs.getLong("until", 0L) - System.currentTimeMillis()
        return (remaining.coerceAtLeast(0L) + 999L) / 1000L
    }

    suspend fun verify(value: String): Boolean = mutex.withLock {
        val type = method
        if (waitSeconds() > 0 || !type.accepts(value)) return@withLock false
        val salt = Base64.decode(prefs.getString("salt", null)!!, Base64.NO_WRAP)
        val proof = Base64.decode(prefs.getString("proof", null)!!, Base64.NO_WRAP)
        val valid = withContext(Dispatchers.IO) {
            MessageDigest.isEqual(proof, verifier(type, value, salt, false))
        }
        val failures = if (valid) 0 else prefs.getInt("failures", 0) + 1
        val delay = retryDelay(failures)
        prefs.edit().putInt("failures", failures)
            .putLong("until", if (delay == 0L) 0 else System.currentTimeMillis() + delay).apply()
        valid
    }
}
