package com.coachingcenter.app

import android.app.Application
import com.coachingcenter.app.data.DevicePrefs
import com.coachingcenter.app.data.Repo
import com.coachingcenter.app.data.db.AppDatabase
import com.coachingcenter.app.license.LicenseManager

class CoachingApp : Application() {
    val database get() = AppDatabase.get(this)
    val licenseManager by lazy { LicenseManager(this) }
    val repo by lazy { Repo(this) }
    val prefs by lazy { DevicePrefs(this) }

    override fun onCreate() {
        super.onCreate()
        licenseManager.refresh()
    }
}
