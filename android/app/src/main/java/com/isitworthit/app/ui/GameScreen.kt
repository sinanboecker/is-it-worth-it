package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreTime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.GameStatus
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.Repository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(repository: Repository, id: Int, onBack: () -> Unit, openBundle: (Int) -> Unit, switchGame: (Int) -> Unit, openGame: (Int) -> Unit) {
    val (state, reload) = rememberLoadable(id) { repository.item(id) }
    // Responses from edits replace the loaded item until the next reload.
    var edited by remember(LocalChanges.current) { mutableStateOf<Item?>(null) }
    val item = edited ?: (state as? Loadable.Ready)?.value
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val actions = rememberActions()
    var logging by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    OfflineSign()
                    if (item != null) {
                        if (item.kind == "game") {
                            IconButton(onClick = { actions.run { edited = repository.setFavorite(id, !item.favorite) } }) {
                                Icon(
                                    if (item.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = if (item.favorite) "Remove from favorites" else "Add to favorites",
                                    tint = if (item.favorite) MaterialTheme.colorScheme.error else LocalContentColor.current,
                                )
                            }
                        }
                        ItemMenu(repository, item, onChanged = { edited = it }, onDeleted = onBack)
                    }
                },
            )
        },
        floatingActionButton = {
            if (item != null && item.kind == "game" && item.status != GameStatus.Wishlist) {
                ExtendedFloatingActionButton(
                    onClick = { logging = true },
                    icon = { Icon(Icons.Default.MoreTime, contentDescription = "Log hours") },
                    text = { Text("Log hours") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            LoadableContent(state, onRetry = reload) {
                GameDetails(repository, item!!, openBundle, switchGame, openGame, onChanged = { edited = it })
            }
        }
    }

    if (logging && item != null) {
        LogHoursDialog(
            repository, item.id, item.name, item.devices,
            onDismiss = { logging = false },
            onLogged = { result ->
                logging = false
                edited = result.item
                scope.launch { snackbar.reportLogged(repository, result) { edited = it } }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameDetails(
    repository: Repository,
    item: Item,
    openBundle: (Int) -> Unit,
    switchGame: (Int) -> Unit,
    openGame: (Int) -> Unit,
    onChanged: (Item) -> Unit,
) {
    val value = item.value

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ItemHeader(repository, item, onChanged)
        if (item.otherPlatforms.isNotEmpty()) PlatformSwitch(item, switchGame)
        if (item.kind == "game") StoreLinks(item)
        if (item.kind == "game" && item.status != GameStatus.Wishlist) TimerButton(repository, item)

        if (value != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("Hours", hours(value.hours))
                Stat("Net cost", money(value.netCostCents))
                Stat("Per hour", perHour(value.costPerHourCents), if (value.worthIt) WorthItGreen else NotYetOrange)
                Stat(
                    "Break even",
                    if (value.worthIt) "Worth it" else "${hours(value.hoursToBreakEven)} to go",
                    if (value.worthIt) WorthItGreen else null,
                )
                if (value.timesFinished > 0) Stat("Finished", "${value.timesFinished}×")
                if (item.kind == "hardware") Stat("Games", "${value.gamesPlayedOn}")
            }
        }

        item.allPlatforms?.let { AllPlatformsCard(it) }

        if (item.kind == "hardware") PlayedGamesSection(item, openGame)
        if (item.kind == "game" && item.status != GameStatus.Wishlist) {
            DevicesSection(repository, item, onChanged)
            CompletionsSection(repository, item, onChanged)
            DlcSection(repository, item, onChanged)
            if (item.sessions.isNotEmpty()) SessionsSection(repository, item, onChanged)
        }

        if (item.status != GameStatus.Wishlist) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("Dates")
                DateRow("First bought", item.copiesSummary.firstBoughtOn)
                if (item.kind == "game") {
                    DateRow("Started", item.startedOn)
                    DateRow("Last played", item.lastPlayedOn)
                }
                item.worthItSince?.let { DateRow("Worth it since", it) }
                value?.lastFinishedOn?.let { DateRow("Last finished", it) }
            }
        }

        if (item.status == GameStatus.Wishlist) WishlistSection(repository, item, onChanged)
        else CopiesSection(repository, item, openBundle, onChanged)

        item.summary?.takeIf { it.isNotBlank() }?.let {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("About")
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item.notes?.takeIf { it.isNotBlank() }?.let {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("Notes")
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
        // Room for the floating button.
        Box(Modifier.padding(bottom = 64.dp))
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color? = null) {
    OutlinedCard {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).width(96.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, color = color ?: Color.Unspecified)
        }
    }
}

@Composable
private fun DateRow(label: String, iso: String?) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(date(iso))
    }
}
