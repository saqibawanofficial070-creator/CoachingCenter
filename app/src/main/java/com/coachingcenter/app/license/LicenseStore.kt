package com.coachingcenter.app.license

import android.content.Context
import com.coachingcenter.app.security.Crypto
import com.coachingcenter.app.security.SecureSigner

/**
 * License lives in its own SharedPreferences file, signed with a Keystore key.
 * It is NOT part of the Room database, so backup/restore can never touch it.
 */
class LicenseStore(context: Context) {
    private val prefs = context.getSharedPreferences("license_store", Context.MODE_PRIVATE)
    private val signer = SecureSigner()

    fun load(): LicenseRecord? {
        val sig = prefs.getString("sig", null) ?: return null
        val rec = LicenseRecord(
            activatedAt = prefs.getLong("activatedAt", 0),
            expiresAt = prefs.getLong("expiresAt", 0),
            lastSeenWall = prefs.getLong("lastSeenWall", 0),
            lastElapsed = prefs.getLong("lastElapsed", 0),
            lastBootCount = prefs.getInt("lastBootCount", -1),
            label = prefs.getString("label", "") ?: ""
        )
        val valid = try { Crypto.constantTimeEquals(signer.sign(rec.payload()), sig) } catch (e: Exception) { false }
        return if (valid) rec else null
    }

    /** @return false if the record could not be signed/saved. */
    fun save(rec: LicenseRecord): Boolean = try {
        prefs.edit()
            .putLong("activatedAt", rec.activatedAt)
            .putLong("expiresAt", rec.expiresAt)
            .putLong("lastSeenWall", rec.lastSeenWall)
            .putLong("lastElapsed", rec.lastElapsed)
            .putInt("lastBootCount", rec.lastBootCount)
            .putString("label", rec.label)
            .putString("sig", signer.sign(rec.payload()))
            .commit()
    } catch (e: Exception) { false }
}
