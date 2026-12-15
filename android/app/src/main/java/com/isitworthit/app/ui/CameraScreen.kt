package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.CameraGear
import com.isitworthit.app.data.Repository
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

private val gearCategories = listOf("body" to "Camera bodies", "lens" to "Lenses", "adapter" to "Adapters", "other" to "Other")

/** Camera gear by kind, newest first, with what it cost after sales. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(repository: Repository, onBack: () -> Unit) {
    val (state, reload, refreshing) = rememberLoadable { repository.cameraGear() }
    val overlays = LocalOverlays.current
    Page("Camera", onBack, floatingActionButton = {
        AddButton("Add gear") { editGear(overlays, repository, null, reload) }
    }) {
        LoadableContent(state, onRetry = reload) { gear ->
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = reload) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (gear.isEmpty()) item { Text("No camera gear yet.") } else item { TotalsCard(gear) }
                    gearCategories.forEach { (category, label) ->
                        val group = gear.filter { it.category == category }.sortedByDescending { it.buyDate ?: "" }
                        if (group.isNotEmpty()) {
                            item(key = category) {
                                TitledCard(label) {
                                    Hint("${group.size} item${if (group.size == 1) "" else "s"} · total ${money(group.sumOf { it.netCostCents })}")
                                    group.forEach { GearRow(it) { editGear(overlays, repository, it, reload) } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalsCard(gear: List<CameraGear>) = TitledCard("All camera gear") {
    val owned = gear.filter { !it.sold }
    Hint("${gear.size} items · ${gear.size - owned.size} sold")
    Figures(
        "Bodies" to "${owned.count { it.category == "body" }}",
        "Lenses" to "${owned.count { it.category == "lens" }}",
        "Adapters" to "${owned.count { it.category == "adapter" }}",
        "Money spent" to money(gear.sumOf { it.buyPriceCents }),
        "Earned" to money(gear.sumOf { it.sellPriceCents ?: 0 }),
        "Total" to money(gear.sumOf { it.netCostCents }),
        perRow = 3,
    )
}

@Composable
private fun GearRow(gear: CameraGear, onClick: () -> Unit) = EntryRow(
    title = listOfNotNull(gear.manufacturer, gear.name).joinToString(" "),
    detail = listOfNotNull(
        gear.buyDate?.let { "bought ${date(it)}" },
        gear.sellPriceCents?.let { price -> "sold for ${money(price)}" + (gear.sellDate?.let { " on ${date(it)}" } ?: "") },
        gear.notes,
    ).joinToString(" · "),
    value = money(gear.buyPriceCents),
    faded = gear.sold,
    onClick = onClick,
)

private fun editGear(overlays: Overlays, repository: Repository, gear: CameraGear?, changed: () -> Unit) = overlays.form(
    if (gear == null) "Add gear" else "Edit gear",
    listOf(
        FormField("name", "Name", required = true),
        FormField("category", "Kind", FieldKind.Choice, required = true, options = gearCategories),
        FormField("manufacturer", "Manufacturer"),
        FormField("buy_price_cents", "Price", FieldKind.Money, required = true),
        FormField("buy_date", "Bought on", FieldKind.Date),
        FormField("sell_price_cents", "Sold for", FieldKind.Money, hint = "Filled in means it is sold."),
        FormField("sell_date", "Sold on", FieldKind.Date, visible = { !it["sell_price_cents"].isNullOrBlank() }),
        FormField("notes", "Notes", FieldKind.Lines),
    ),
    initial = mapOf(
        "name" to (gear?.name ?: ""),
        "category" to (gear?.category ?: ""),
        "manufacturer" to (gear?.manufacturer ?: ""),
        "buy_price_cents" to centsText(gear?.buyPriceCents),
        "buy_date" to if (gear == null) LocalDate.now().toString() else gear.buyDate ?: "",
        "sell_price_cents" to centsText(gear?.sellPriceCents),
        "sell_date" to (gear?.sellDate ?: ""),
        "notes" to (gear?.notes ?: ""),
    ),
    onChange = { changed, values -> if (changed == "sell_price_cents") copyRules(changed, values, inBundle = false) else values },
    delete = gear?.let { Delete("Delete ${it.name}?", null) { repository.deleteCameraGear(it.id); changed() } },
) { form -> repository.saveCameraGear(gear?.id, JsonObject(mapOf("sell_date" to JsonNull) + form)); changed() }
