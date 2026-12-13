package com.coachingcenter.app.security

import android.content.Context
import android.os.SystemClock

/** Daily-use app password (set by the coaching center). Stored only as a salted PBKDF2 hash. */
class PasswordStore(context: Context) {
    private val prefs = context.getSharedPreferences("auth_store", Context.MODE_PRIVATE)

    fun hasPassword(): Boolean = prefs.contains("hash")

    fun set(password: String) {
        val salt = Crypto.randomSalt()
        val hash = Crypto.pbkdf2Hex(password, salt, ITERATIONS)
        prefs.edit().putString("salt", salt).putString("hash", hash).putInt("iter", ITERATIONS).commit()
    }

    fun verify(password: String): Boolean {
        val salt = prefs.getString("salt", null) ?: return false
        val hash = prefs.getString("hash", null) ?: return false
        val iter = prefs.getInt("iter", ITERATIONS)
        return Crypto.constantTimeEquals(Crypto.pbkdf2Hex(password, salt, iter), hash)
    }

    companion object { private const val ITERATIONS = 100_000 }
}

/** Blocks guessing: 5 wrong tries lock input for 30 seconds. */
class AttemptLimiter(private val maxFails: Int = 5, private val lockMs: Long = 30_000) {
    private var fails = 0
    private var lockedUntil = 0L

    fun lockedSeconds(): Long {
        val r = lockedUntil - SystemClock.elapsedRealtime()
        return if (r > 0) (r + 999) / 1000 else 0
    }

    fun recordFailure() {
        fails++
        if (fails >= maxFails) {
            lockedUntil = SystemClock.elapsedRealtime() + lockMs
            fails = 0
        }
    }

    fun reset() { fails = 0; lockedUntil = 0 }
}
