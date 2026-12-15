package com.isitworthit.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.isitworthit.app.BuildConfig
import com.isitworthit.app.data.Release
import com.isitworthit.app.data.Repository
import com.isitworthit.app.data.parseChangelog
import com.isitworthit.app.data.releasesSince
import kotlinx.coroutines.flow.first

private fun releases(context: Context) =
    parseChangelog(context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() })

/** What's new in each version, of the web UI and the app alike. */
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val all = remember { releases(context) }
    Page("Changelog", onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(all) { ReleaseNotes(it) }
        }
    }
}

@Composable
private fun ReleaseNotes(release: Release) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(release.version, style = MaterialTheme.typography.titleMedium)
        release.date?.let { Hint(date(it)) }
        release.changes.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Shows the changes once after an update; nothing on the first start. */
@Composable
fun WhatsNewDialog(repository: Repository) {
    val context = LocalContext.current
    var news by remember { mutableStateOf<List<Release>>(emptyList()) }
    LaunchedEffect(Unit) {
        val seen = repository.preferences.lastSeenVersion.first()
        if (seen != BuildConfig.VERSION_NAME) {
            if (seen != null) news = releasesSince(releases(context), seen, BuildConfig.VERSION_NAME)
            repository.preferences.setLastSeenVersion(BuildConfig.VERSION_NAME)
        }
    }
    if (news.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { news = emptyList() },
            title = { Text("What's new") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    news.forEach { ReleaseNotes(it) }
                }
            },
            confirmButton = { TextButton(onClick = { news = emptyList() }) { Text("OK") } },
        )
    }
}
