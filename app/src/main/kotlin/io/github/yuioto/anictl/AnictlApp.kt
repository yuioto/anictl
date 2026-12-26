package io.github.yuioto.anictl

import android.app.Application
import io.github.yuioto.anictl.data.AniflowRepository
import io.github.yuioto.anictl.data.config.ConnectionPreferences
import java.io.File

class AppContainer(app: Application) {
    val preferences = ConnectionPreferences(app)
    val repository = AniflowRepository(
        preferences = preferences,
        knownHostsFile = File(app.filesDir, "known_hosts"),
    )
}

class AnictlApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
