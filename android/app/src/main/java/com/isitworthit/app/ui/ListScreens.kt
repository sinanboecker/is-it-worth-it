package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.GameStatus
import com.isitworthit.app.data.ItemSummary
import com.isitworthit.app.data.Repository
import com.isitworthit.app.data.combineGroup
import com.isitworthit.app.data.groupSameGames

@Composable
fun WishlistScreen(repository: Repository, onBack: () -> Unit, openGame: (Int) -> Unit, addGame: () -> Unit) {
    val names = LocalCategoryNames.current
    Page("Wishlist", onBack, floatingActionButton = { AddButton("Add to wishlist", addGame) }) {
        GameList(empty = "Your wishlist is empty.", load = { repository.games(status = GameStatus.Wishlist) }) { game ->
            GameRow(game, { openGame(game.id) }, rowPadding, detail = names[game.categoryId] ?: "") {
                game.targetPriceCents?.let { Amount(money(it), "target") }
            }
        }
    }
}

@Composable
fun FavoritesScreen(repository: Repository, onBack: () -> Unit, openGame: (Int) -> Unit) {
    val names = LocalCategoryNames.current
    Page("Favorites", onBack) {
        // the same game on several platforms is one favorite
        GameList(
            empty = "No favorites yet. Tap the heart on a game's page.",
            load = { groupSameGames(repository.games(favorite = true)) },
            key = { it.first().id },
        ) { group ->
            val game = combineGroup(group)
            GameRow(game, { openGame(game.id) }, rowPadding, platforms = group.mapNotNull { names[it.categoryId] }.joinToString(", "))
        }
    }
}

@Composable
fun BacklogScreen(repository: Repository, onBack: () -> Unit, openGame: (Int) -> Unit) {
    val names = LocalCategoryNames.current
    Page("Backlog", onBack) {
        GameList(
            hint = "Bought but not started yet, oldest first.",
            empty = "Nothing in your backlog.",
            load = { repository.games(status = GameStatus.Backlog, sort = "first_bought") },
        ) { game ->
            val detail = listOfNotNull(names[game.categoryId], game.copiesSummary.firstBoughtOn?.let { "bought ${date(it)}" })
            GameRow(game, { openGame(game.id) }, rowPadding, detail = detail.joinToString(" · ")) {
                Amount(money(game.value?.netCostCents), game.value?.let { if (it.worthIt) "worth it" else "worth it in ${hours(it.hoursToBreakEven)}" })
            }
        }
    }
}

private val rowPadding = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)

@Composable
private fun Amount(value: String, hint: String?) {
    Column(horizontalAlignment = Alignment.End) {
        Text(value, style = MaterialTheme.typography.bodyMedium)
        hint?.let { Hint(it) }
    }
}

@Composable
private fun GameList(empty: String, hint: String? = null, load: suspend () -> List<ItemSummary>, row: @Composable (ItemSummary) -> Unit) =
    GameList(empty, hint, load, key = { it.id }, row)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> GameList(
    empty: String, hint: String? = null, load: suspend () -> List<T>, key: (T) -> Any, row: @Composable (T) -> Unit,
) {
    val (state, reload, refreshing) = rememberLoadable(load = load)
    LoadableContent(state, onRetry = reload) { games ->
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = reload) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                item { Hint(hint ?: "${games.size} game${if (games.size == 1) "" else "s"}", rowPadding) }
                if (games.isEmpty()) item { Text(empty, rowPadding) }
                items(games, key) { game ->
                    row(game)
                    HorizontalDivider()
                }
            }
        }
    }
}
