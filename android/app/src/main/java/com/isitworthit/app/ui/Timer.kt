package com.isitworthit.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isitworthit.app.AppRequest
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.PlayTimer
import com.isitworthit.app.data.Repository
import com.isitworthit.app.updateTimerNotification
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Where a page leaves a request for the dialogs of the whole app, such as stopping the timer. */
val LocalRequests = staticCompositionLocalOf<MutableStateFlow<AppRequest?>> { error("no requests") }

/** Minutes as `1:05`. */
fun clock(minutes: Long): String = "%d:%02d".format(minutes / 60, minutes % 60)

/** The timer's minutes as hours with two decimals, at least one minute. */
fun timerHours(minutes: Long): Double = Math.round(maxOf(1, minutes) / 60.0 * 100) / 100.0

@Composable
private fun rememberMinutes(timer: PlayTimer): Long {
    val minutes by produceState(timer.minutes(), timer) {
        while (true) {
            value = timer.minutes()
            delay(1_000)
        }
    }
    return minutes
}

/** Starts a timer for a game, or stops the one that is running for it. */
@Composable
fun TimerButton(repository: Repository, item: Item) {
    val timer by repository.preferences.timer.collectAsState(initial = null)
    val requests = LocalRequests.current
    val actions = rememberActions()
    val start = { actions.run { repository.preferences.startTimer(item.id, item.name) } }
    // the timer also runs when its notification isn't allowed
    val askAndStart = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    val running = timer
    if (running == null) {
        OutlinedButton(onClick = {
            if (Build.VERSION.SDK_INT >= 33) askAndStart.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
        }) {
            Icon(Icons.Default.Timer, contentDescription = null, Modifier.size(18.dp))
            Text("Start timer", Modifier.padding(start = 8.dp))
        }
    } else if (running.itemId == item.id) {
        OutlinedButton(onClick = { requests.value = AppRequest.StopTimer }) {
            Icon(Icons.Default.Timer, contentDescription = null, Modifier.size(18.dp))
            Text("Stop timer · ${clock(rememberMinutes(running))}", Modifier.padding(start = 8.dp))
        }
    } else {
        Hint("A timer is running for ${running.name}.")
    }
}

/** The running timer above the tabs. */
@Composable
fun TimerBar(repository: Repository, openGame: (Int) -> Unit) {
    val timer by repository.preferences.timer.collectAsState(initial = null)
    val requests = LocalRequests.current
    val running = timer ?: return
    Surface(Modifier.fillMaxWidth().clickable { openGame(running.itemId) }, color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Default.Timer, contentDescription = "Timer")
            Text(running.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(clock(rememberMinutes(running)), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { requests.value = AppRequest.StopTimer }) { Text("Stop") }
        }
    }
}

/** Does what the notification, the widget or the timer bar asked for, on top of whatever page is open. */
@Composable
fun AppRequests(repository: Repository, requests: MutableStateFlow<AppRequest?>, openGame: (Int) -> Unit) {
    val context = LocalContext.current
    val overlays = LocalOverlays.current
    val request by requests.collectAsState()
    val timer by repository.preferences.timer.collectAsState(initial = null)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val actions = rememberActions()
    // the game to log hours for, with the timer's hours
    var logging by remember { mutableStateOf<Pair<Item, Double?>?>(null) }

    LaunchedEffect(Unit) { repository.preferences.timer.collect { updateTimerNotification(context, it) } }
    LaunchedEffect(request) {
        when (val r = request) {
            null -> return@LaunchedEffect
            is AppRequest.OpenGame -> {
                logging = null
                overlays.pages.clear()
                openGame(r.itemId)
            }
            is AppRequest.LogHours -> actions.run { logging = repository.item(r.itemId) to null }
            AppRequest.StopTimer -> {
                val running = repository.preferences.timer.first()
                if (running != null) actions.run { logging = repository.item(running.itemId) to timerHours(running.minutes()) }
            }
        }
        requests.value = null
    }

    Box(Modifier.fillMaxSize().systemBarsPadding()) { SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp)) }
    logging?.let { (item, hours) ->
        val fromTimer = hours != null && timer != null
        LogHoursDialog(
            repository, item.id, item.name, item.devices,
            initialHours = hours,
            onDiscard = if (fromTimer) ({ logging = null; actions.run { repository.preferences.clearTimer() } }) else null,
            onDismiss = { logging = null },
            onLogged = { result ->
                logging = null
                if (fromTimer) actions.run { repository.preferences.clearTimer() }
                repository.changes.value++
                scope.launch { snackbar.reportLogged(repository, result) { repository.changes.value++ } }
            },
        )
    }
}
