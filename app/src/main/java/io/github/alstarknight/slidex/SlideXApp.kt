package io.github.alstarknight.slidex

import android.app.Application

/** Runs before any activity or service, so the crash log catches crashes in the panel service too. */
class SlideXApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
