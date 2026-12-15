package com.isitworthit.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.CopyCreate
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.ItemCreate
import com.isitworthit.app.data.Repository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate

/** All consoles, handhelds and other devices, with what they cost and were played. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HardwareScreen(repository: Repository, onBack: () -> Unit, openGame: (Int) -> Unit) {
    val (state, reload, refreshing) = rememberLoadable { repository.hardwareStats() }
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    Page("Hardware", onBack, floatingActionButton = {
        AddButton("Add device") { actions.run { addDevice(overlays, repository, onAdded = { openGame(it.id) }) } }
    }) {
        LoadableContent(state, onRetry = reload) { devices ->
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = reload) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 88.dp)) {
                    item { Hint(if (devices.isEmpty()) "No devices yet." else "Hours of all games played on the device.") }
                    // sold devices last
                    items(devices.sortedBy { it.copiesSummary.sold }, key = { it.id }) { device ->
                        HardwareRow(device, openGame)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

private suspend fun addDevice(overlays: Overlays, repository: Repository, onAdded: (Item) -> Unit) {
    val categories = repository.categories()
    val stores = repository.stores().map { it to it }
    overlays.form(
        "Add device",
        listOf(
            FormField("name", "Name", required = true),
            FormField("category_id", "Category", FieldKind.Id, required = true, options = categories.map { "${it.id}" to it.name }),
            FormField("buy_price_cents", "Price", FieldKind.Money, required = true),
            FormField("buy_date", "Bought on", FieldKind.Date),
            FormField("store", "Store", FieldKind.Suggest, options = stores),
            FormField("condition", "Condition", FieldKind.Choice, options = conditionOptions),
        ),
        initial = mapOf(
            "category_id" to (categories.find { it.type == "hardware_only" }?.id?.toString() ?: ""),
            "buy_date" to LocalDate.now().toString(),
        ),
        saveLabel = "Add",
    ) { form ->
        val copy = CopyCreate(
            buyPriceCents = form.getValue("buy_price_cents").jsonPrimitive.int,
            buyDate = form.text("buy_date"),
            store = form.text("store"),
            format = "physical",
            condition = form.text("condition"),
        )
        val device = ItemCreate(
            categoryId = form.getValue("category_id").jsonPrimitive.int, name = form.text("name")!!, kind = "hardware", firstCopy = copy,
        )
        onAdded(repository.addGame(device, rawgId = null).first)
    }
}

/** A text value of a form's body. */
fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

/** The games played on a device, most played first. */
@Composable
fun PlayedGamesSection(device: Item, openGame: (Int) -> Unit) {
    val games = device.playedGames.filter { it.hours > 0 }.sortedByDescending { it.hours }
    Section("Games played on it") {
        if (games.isEmpty()) Hint("No games played on this device yet.")
        games.forEach { game ->
            EntryRow(
                game.hardwareName + if (game.emulated) " (emulated)" else "",
                value = hours(game.hours),
                onClick = { openGame(game.hardwareId) },
            )
        }
    }
}
