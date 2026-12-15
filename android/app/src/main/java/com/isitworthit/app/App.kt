package com.isitworthit.app

import android.app.Application
import androidx.glance.appwidget.updateAll
import com.isitworthit.app.data.AppPreferences
import com.isitworthit.app.data.Repository
import com.isitworthit.app.widget.NowPlayingWidget
import com.isitworthit.app.widget.WidgetGames
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class App : Application() {
    /** What a notification or widget asked the app to do, until it is done. */
    val request = MutableStateFlow<AppRequest?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repository by lazy { Repository(AppPreferences(this), cacheDir) }

    fun updateWidget() {
        scope.launch {
            WidgetGames.load(repository)
            NowPlayingWidget().updateAll(this@App)
        }
    }
}
