package com.isitworthit.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.isitworthit.app.data.ThemeMode
import com.isitworthit.app.ui.AppRoot
import com.isitworthit.app.ui.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as App
        val repository = app.repository
        if (savedInstanceState == null) app.request.value = AppRequest.from(intent)
        setContent {
            val theme by repository.preferences.theme.collectAsState(initial = ThemeMode.System)
            AppTheme(theme) {
                AppRoot(repository, app.request)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // what was changed in the app shows in the widget
        (application as App).updateWidget()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppRequest.from(intent)?.let { (application as App).request.value = it }
    }
}
