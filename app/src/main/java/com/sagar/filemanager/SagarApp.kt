package com.sagar.filemanager

import android.app.Application
import com.sagar.filemanager.core.PrefsManager
import com.topjohnwu.superuser.Shell

class SagarApp : Application() {

    lateinit var prefs: PrefsManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = PrefsManager(this)
        prefs.applyTheme()

        Shell.enableVerboseLogging = BuildConfig.DEBUG
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setFlags(Shell.FLAG_REDIRECT_STDERR)
                .setTimeout(10)
        )
    }

    companion object {
        lateinit var instance: SagarApp
            private set
    }
}
