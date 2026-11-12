package io.github.yz8023.aghmanager

import android.app.Application
import io.github.yz8023.aghmanager.core.AppContainer
import io.github.yz8023.aghmanager.data.CrashLogger
import io.github.yz8023.aghmanager.data.Prefs

/** Application entry that owns the dependency container. */
class ZeroApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        CrashLogger.install(this, container.settings.settings.value.crashLog)
    }
}
