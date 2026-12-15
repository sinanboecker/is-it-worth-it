package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.ItemSummary
import com.isitworthit.app.data.Repository
import com.isitworthit.app.data.Stats
import com.isitworthit.app.data.YearStats

private const val SHORT_LIST = 6

/** The stats page of the web UI, its tables as lists: what matters most at the right, the rest below the name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(repository: Repository, onBack: () -> Unit, openGame: (Int) -> Unit) {
    var category by rememberSaveable { mutableStateOf<Int?>(null) }
    val (state, reload, refreshing) = rememberLoadable(category) { repository.stats(category) }

    Page("Stats", onBack) {
        LoadableContent(state, onRetry = reload) { stats ->
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = reload) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item { MenuChip("All categories", category, LocalCategoryNames.current.toList()) { category = it } }
                    item { YearsCard(stats.years) }
                    val playedYears = stats.years.filter { it.hoursPlayed > 0 }.map { it.year }.sortedDescending()
                    // play sessions aren't counted per category
                    if (category == null && playedYears.isNotEmpty()) item { PlayedCalendarCard(repository, playedYears) }
                    if (stats.categories.isNotEmpty()) item { CategoriesCard(stats) }
                    item { RatingsCard(stats.ratings) }
                    if (stats.ratings.valueVsFun.isNotEmpty()) item { ValueFunCard(stats.ratings.valueVsFun, openGame) }
                    item { StoresCard(stats) }
                    item { FormatsCard(stats) }
                    item { ResaleCard(stats) }
                    item { DlcCard(stats, openGame) }
                    item { HardwareCard(stats.hardware, openGame) }
                }
            }
        }
    }
}

/** The first rows of a list, with a button for the rest. */
@Composable
private fun <T> ShortList(rows: List<T>, row: @Composable (T) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    if (rows.isEmpty()) Hint("No data yet.")
    rows.take(if (all) rows.size else SHORT_LIST).forEach { row(it) }
    if (rows.size > SHORT_LIST) {
        TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${rows.size}") }
    }
}

private fun details(vararg parts: String?) = parts.filterNotNull().joinToString(" · ")

@Composable
private fun YearsCard(years: List<YearStats>) = TitledCard("Per year") {
    Hint("Games and DLC by the year they were bought in. “Played” are the hours of play sessions in that year.")
    ShortList(years.sortedByDescending { it.year }) { y ->
        EntryRow(
            title = "${y.year}",
            detail = details(
                "${y.gamesBought} bought",
                "${y.gamesFinished} finished",
                if (y.dlcSpentCents > 0) "${money(y.dlcSpentCents)} DLC" else null,
                if (y.hours > 0) "${hours(y.hours)} at ${perHour(y.costPerHourCents)}" else null,
                if (y.hoursPlayed > 0) "played ${hours(y.hoursPlayed)}" else null,
                y.averageRating?.let { "Ø ${numberText(it)} ★" },
                y.worthItRate?.let { "${percent(it)} worth it" },
                if (y.abandonedCount > 0) "${y.abandonedCount} abandoned (${money(y.abandonedCostCents)})" else null,
            ),
            value = money(y.spentCents),
        )
    }
}

@Composable
private fun CategoriesCard(stats: Stats) = TitledCard("Categories") {
    Hint("Lifetime totals including hardware.")
    ShortList(stats.categories.sortedByDescending { it.totals.totalCostCents }) { c ->
        val t = c.totals
        EntryRow(
            title = c.name,
            detail = details(
                if (t.gamesCostCents != 0) "games ${money(t.gamesCostCents)}" else null,
                if (t.hardwareCostCents != 0) "hardware ${money(t.hardwareCostCents)}" else null,
                if (t.hours > 0) "${hours(t.hours)} at ${perHour(t.gamesCostPerHourCents)}" else null,
                if (t.hours > 0) "all-in ${perHour(t.allInCostPerHourCents)}" else null,
                t.worthItRate?.let { "${percent(it)} worth it" },
            ),
            value = money(t.totalCostCents),
        )
    }
}

@Composable
private fun StoresCard(stats: Stats) = TitledCard("Stores") {
    ShortList(stats.stores) { s ->
        EntryRow(s.store, details("${s.copies} copies", if (s.dlcs > 0) "${s.dlcs} DLC" else null), money(s.spentCents))
    }
}

@Composable
private fun FormatsCard(stats: Stats) = TitledCard("Physical vs digital") {
    ShortList(stats.formats) { f ->
        EntryRow(
            title = formatOptions.toMap()[f.format] ?: f.format,
            detail = details(
                "${f.copies} copies (${percent(f.share)})",
                "${money(f.receivedCents)} back from sales",
                "Ø net cost ${money(f.averageNetCostCents)}",
            ),
            value = money(f.spentCents),
        )
    }
}

@Composable
private fun ResaleCard(stats: Stats) = TitledCard("Resale") {
    Hint("Sold copies: how much of the buy price came back.")
    ShortList(stats.resale) { r ->
        EntryRow(
            r.group,
            details("${r.soldCopies} sold", "bought for ${money(r.boughtCents)}", "sold for ${money(r.receivedCents)}"),
            percent(r.resaleRate),
        )
    }
}

@Composable
private fun DlcCard(stats: Stats, openGame: (Int) -> Unit) = TitledCard("DLC") {
    Hint("${stats.dlc.count} DLC · ${money(stats.dlc.totalCents)}")
    if (stats.dlc.topGames.isNotEmpty()) {
        ShortList(stats.dlc.topGames) { g ->
            EntryRow(g.name, "${g.dlcCount} DLC", money(g.dlcCostCents), onClick = { openGame(g.itemId) })
        }
    }
}

@Composable
private fun HardwareCard(hardware: List<ItemSummary>, openGame: (Int) -> Unit) = TitledCard("Hardware") {
    Hint("Hours of all games played on the device.")
    ShortList(hardware) { HardwareRow(it, openGame) }
}

/** A device with its cost, hours and games. */
@Composable
fun HardwareRow(device: ItemSummary, openGame: (Int) -> Unit) {
    val v = device.value
    EntryRow(
        title = device.name,
        detail = details(
            hours(v?.hours),
            perHour(v?.costPerHourCents),
            v?.let { "${it.gamesPlayedOn} games" + if (it.emulatedGames > 0) " (${it.emulatedGames} emulated)" else "" },
            v?.let { if (it.worthIt) "worth it" else "${hours(it.hoursToBreakEven)} to go" },
        ),
        value = money(v?.netCostCents),
        faded = device.copiesSummary.sold,
        onClick = { openGame(device.id) },
    )
}
