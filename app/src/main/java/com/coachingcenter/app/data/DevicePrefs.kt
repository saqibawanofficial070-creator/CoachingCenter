package com.coachingcenter.app.data

import android.content.Context

/** Device-specific settings. Deliberately NOT in the database, so a restore on another phone never imports them. */
class DevicePrefs(context: Context) {
    private val p = context.getSharedPreferences("device_prefs", Context.MODE_PRIVATE)

    var simSubId: Int
        get() = p.getInt("sim", -1)
        set(v) { p.edit().putInt("sim", v).apply() }

    var backupTree: String?
        get() = p.getString("tree", null)
        set(v) { p.edit().putString("tree", v).apply() }

    var smsPaused: Boolean
        get() = p.getBoolean("paused", false)
        set(v) { p.edit().putBoolean("paused", v).commit() }

    var lastBackup: Long
        get() = p.getLong("lastBackup", 0)
        set(v) { p.edit().putLong("lastBackup", v).apply() }
}
