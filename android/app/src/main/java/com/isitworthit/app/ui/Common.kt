package com.isitworthit.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.isitworthit.app.data.errorMessage
import kotlin.coroutines.cancellation.CancellationException

/** The saved server root, used to build image URLs. */
val LocalServerUrl = compositionLocalOf<String?> { null }

/** Category names by id. */
val LocalCategoryNames = compositionLocalOf<Map<Int, String>> { emptyMap() }

/** See [com.isitworthit.app.data.Repository.changes]. */
val LocalChanges = compositionLocalOf { 0 }

/** True while the server can't be reached and saved data is shown. */
val LocalOffline = compositionLocalOf { false }

/** A sign in the title bar that the page shows saved data. */
@Composable
fun OfflineSign() {
    if (LocalOffline.current) {
        Icon(Icons.Default.CloudOff, contentDescription = "Offline: saved data", Modifier.padding(horizontal = 8.dp))
    }
}

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Error(val message: String) : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

@Composable
fun <T> LoadableContent(state: Loadable<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        Loadable.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is Loadable.Error -> Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(state.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
            Button(onClick = onRetry) { Text("Retry") }
        }
        is Loadable.Ready -> content(state.value)
    }
}

@Composable
fun Cover(path: String?, name: String, width: Dp, modifier: Modifier = Modifier) {
    val server = LocalServerUrl.current
    val box = modifier
        .size(width, width * 4 / 3)
        .clip(RoundedCornerShape(6.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
    // The initial stays underneath, so a cover that fails to load still shows something.
    Box(box, contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
        if (path != null && server != null) {
            AsyncImage(
                model = "$server/api/v1/media/$path",
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** A page that isn't a tab: a title with a way back, and optional actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = { OfflineSign(); actions() },
            )
        },
        floatingActionButton = floatingActionButton,
    ) { padding -> Box(Modifier.padding(padding).fillMaxSize()) { content() } }
}

/** The floating "add" button of a page. */
@Composable
fun AddButton(label: String, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        icon = { Icon(Icons.Default.Add, contentDescription = label) },
        text = { Text(label) },
    )
}

/** A titled part of a page, with an optional button at the right of the title. */
@Composable
fun Section(title: String, action: String? = null, onAction: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            action?.let { TextButton(onClick = onAction) { Text(it) } }
        }
        content()
    }
}

/** Muted small text, for hints and empty sections. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A tappable line of a section: a title with a muted second line, and a value at the right. */
@Composable
fun EntryRow(title: String, detail: String? = null, value: String? = null, faded: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp)
            .alpha(if (faded) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (!detail.isNullOrBlank()) Hint(detail)
        }
        value?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

data class LoadableHandle<T>(val state: Loadable<T>, val reload: () -> Unit, val refreshing: Boolean)

/**
 * Runs [load] when [keys] change or `reload` is called. While reloading, the previous value stays
 * on screen and `refreshing` is true; a failed reload shows the error.
 */
@Composable
fun <T> rememberLoadable(vararg keys: Any?, load: suspend () -> T): LoadableHandle<T> {
    var state by remember { mutableStateOf<Loadable<T>>(Loadable.Loading) }
    var generation by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val changes = LocalChanges.current
    LaunchedEffect(*keys, generation, changes) {
        if (state !is Loadable.Ready) state = Loadable.Loading else refreshing = true
        state = try {
            Loadable.Ready(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Loadable.Error(errorMessage(e))
        } finally {
            refreshing = false
        }
    }
    return LoadableHandle(state, { generation++ }, refreshing)
}
