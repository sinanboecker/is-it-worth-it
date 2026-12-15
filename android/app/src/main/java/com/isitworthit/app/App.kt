package com.isitworthit.app

import android.app.Application
import com.isitworthit.app.data.AppPreferences
import com.isitworthit.app.data.Repository
import kotlinx.coroutines.flow.MutableStateFlow

class App : Application() {
    /** What a notification or widget asked the app to do, until it is done. */
    val request = MutableStateFlow<AppRequest?>(null)
    val repository by lazy { Repository(AppPreferences(this), cacheDir) }
}
