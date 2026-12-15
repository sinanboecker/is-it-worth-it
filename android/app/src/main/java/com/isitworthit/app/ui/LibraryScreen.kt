package com.isitworthit.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.GameStatus
import com.isitworthit.app.data.ItemSummary
import com.isitworthit.app.data.Repository
import com.isitworthit.app.data.Totals
import com.isitworthit.app.data.combineGroup
import com.isitworthit.app.data.groupSameGames
import kotlinx.coroutines.delay

// The sort keys the server accepts (GET /items?sort=); "-" means descending.
private val sorts = listOf(
    "name" to "Name",
    "-last_played" to "Last played",
    "-hours" to "Most hours",
    "cost_per_hour" to "Cost per hour",
    "-rating" to "Rating",
    "-first_bought" to "Recently bought",
)

@Composable
fun LibraryScreen(repository: Repository, padding: PaddingValues, openGame: (Int) -> Unit, addGame: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf<GameStatus?>(null) }
    var sort by rememberSaveable { mutableStateOf("name") }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf<Int?>(null) }
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    var sortMenu by rememberSaveable { mutableStateOf(false) }

    val (state, reload) = rememberLoadable(query, status, sort, favorites, category, year) {
        delay(300) // debounce typing
        repository.games(query, status, sort, category, year, favorites)
    }
    val (years) = rememberLoadable { repository.years() }
    val (totals) = rememberLoadable(category, year) { if (category == null) null else repository.totals(category, year) }

    Box(Modifier.padding(padding).fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search games") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, contentDescription = "Clear") }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort")
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        sorts.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(if (key == sort) "✓ $label" else label) },
                                onClick = { sort = key; sortMenu = false },
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = favorites,
                    onClick = { favorites = !favorites },
                    label = { Icon(Icons.Default.Favorite, contentDescription = "Favorites", Modifier.size(18.dp)) },
                )
                MenuChip("Category", category, LocalCategoryNames.current.toList()) { category = it }
                MenuChip("Year", year, (years as? Loadable.Ready)?.value.orEmpty().map { it to "$it" }) { year = it }
                GameStatus.entries.forEach { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { status = if (status == s) null else s },
                        label = { Text(s.label) },
                    )
                }
            }
            LoadableContent(state, onRetry = reload) { entries ->
                // the same game on several platforms is one row
                val groups = remember(entries) { groupSameGames(entries) }
                val games = groups.map(::combineGroup)
                val names = LocalCategoryNames.current
                val platforms = games.map { it.id }.zip(groups).filter { it.second.size > 1 }
                    .associate { (id, group) -> id to group.mapNotNull { names[it.categoryId] }.joinToString(", ") }
                if (games.isEmpty()) {
                    Text("No games found.", modifier = Modifier.padding(16.dp))
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    val t = (totals as? Loadable.Ready)?.value
                    // always there and never empty: a list keeps its first item in place, so one added above it would be hidden
                    item(key = "totals") {
                        Box(Modifier.heightIn(min = 1.dp)) { if (category != null && t != null) CategoryTotals(t) }
                    }
                    items(games, key = { it.id }) { game ->
                        GameRow(game, onClick = { openGame(game.id) }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), platforms[game.id])
                        HorizontalDivider()
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = addGame,
            icon = { Icon(Icons.Default.Add, contentDescription = "Add game") },
            text = { Text("Add game") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

/** A filter with several values: opens a menu, and shows the picked value. */
@Composable
fun <T> MenuChip(label: String, selected: T?, options: List<Pair<T, String>>, onPick: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = { Text(options.find { it.first == selected }?.second ?: label) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (selected != null) DropdownMenuItem(text = { Text("All") }, onClick = { onPick(null); open = false })
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onPick(value); open = false })
            }
        }
    }
}

/** The figures of the web UI's category page, for the picked category (and year). */
@Composable
private fun CategoryTotals(t: Totals) {
    ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp)) {
            Figures(
                "Total cost" to money(t.totalCostCents),
                "Hours" to hours(t.hours),
                "All-in €/h" to perHour(t.allInCostPerHourCents),
                "Games" to "${t.gamesCount}",
                "Worth it" to percent(t.worthItRate),
                "Backlog" to money(t.backlogValueCents),
                perRow = 3,
            )
        }
    }
}

@Composable
fun GameRow(
    game: ItemSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    platforms: String? = null,
    detail: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).then(modifier),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(game.image, game.name, 44.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    game.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (game.favorite) {
                    Icon(
                        Icons.Default.Favorite, contentDescription = "Favorite",
                        tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp),
                    )
                }
            }
            Text(
                detail ?: listOfNotNull(game.status?.label, platforms ?: game.devices.firstOrNull()?.hardwareName).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailing != null) trailing() else game.value?.let { v ->
            Column(horizontalAlignment = Alignment.End) {
                Text(hours(v.hours), style = MaterialTheme.typography.bodyMedium)
                Text(
                    perHour(v.costPerHourCents),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (v.worthIt) WorthItGreen else NotYetOrange,
                )
            }
        }
    }
}
