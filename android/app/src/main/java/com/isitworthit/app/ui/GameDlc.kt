package com.isitworthit.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import com.isitworthit.app.data.Dlc
import com.isitworthit.app.data.DlcSuggestion
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.Repository
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

@Composable
fun DlcSection(repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    val cost = item.value?.dlcCostCents ?: 0
    Section(if (cost > 0) "DLC · ${money(cost)}" else "DLC", "Add", onAction = {
        // the names found on Steam or RAWG arrive while the form is already open
        val suggestions = mutableStateListOf<Pair<String, String>>()
        val found = mutableMapOf<String, DlcSuggestion>()
        actions.run { editDlc(overlays, repository, item, null, suggestions, found, onChanged) }
        actions.run {
            runCatching { repository.dlcSuggestions(item.id) }.getOrDefault(emptyList()).filter { !it.owned }.forEach {
                found[it.name] = it
                suggestions.add(it.name to it.name)
            }
        }
    }) {
        if (item.dlcs.isEmpty()) Hint("No DLC.")
        item.dlcs.forEach { dlc ->
            EntryRow(
                title = dlc.name,
                detail = listOfNotNull(
                    if (dlc.included) "included with the game" else dlc.buyDate?.let { "bought ${date(it)}" },
                    dlc.store,
                    if (dlc.finished) "finished" + (dlc.finishedOn?.let { " ${date(it)}" } ?: "") else null,
                ).joinToString(" · "),
                value = if (dlc.included) null else money(dlc.priceCents),
                onClick = { actions.run { editDlc(overlays, repository, item, dlc, emptyList(), emptyMap(), onChanged) } },
            )
        }
    }
}

private suspend fun editDlc(
    overlays: Overlays,
    repository: Repository,
    item: Item,
    dlc: Dlc?,
    suggestions: List<Pair<String, String>>,
    found: Map<String, DlcSuggestion>,
    onChanged: (Item) -> Unit,
) {
    val bought = { v: FormValues -> v["included"] != "true" }
    val stores = repository.stores().map { it to it }
    overlays.form(
        title = if (dlc == null) "Add DLC" else "Edit DLC",
        fields = listOf(
            FormField("name", "Name", FieldKind.Suggest, required = true, options = suggestions),
            FormField("included", "Included with the game", FieldKind.Switch),
            FormField("price_cents", "Price", FieldKind.Money, required = true, visible = bought),
            FormField("buy_date", "Bought on", FieldKind.Date, required = true, visible = bought),
            FormField("store", "Store", FieldKind.Suggest, options = stores, visible = bought),
            FormField("finished", "Finished", FieldKind.Switch),
            FormField("finished_on", "Finished on", FieldKind.Date, visible = { it["finished"] == "true" }),
        ),
        initial = mapOf(
            "name" to (dlc?.name ?: ""),
            "included" to "${dlc?.included == true}",
            "price_cents" to centsText(dlc?.priceCents),
            "buy_date" to (dlc?.buyDate ?: LocalDate.now().toString()),
            "store" to (dlc?.store ?: ""),
            "finished" to "${dlc?.finished == true}",
            "finished_on" to (dlc?.finishedOn ?: ""),
        ),
        onChange = { changed, values ->
            val pick = found[values["name"]].takeIf { changed == "name" }
            val price = pick?.priceCents?.takeIf { pick.currency == null || pick.currency == "EUR" }
            values +
                (if (price != null) mapOf("price_cents" to centsText(price)) else emptyMap()) +
                (if (pick?.source == "steam" && values["store"].isNullOrBlank()) mapOf("store" to "Steam") else emptyMap())
        },
        delete = dlc?.let { Delete("Delete ${it.name}?", null) { onChanged(repository.deleteDlc(item.id, it.id)) } },
    ) { form ->
        val hidden = mapOf("price_cents" to JsonPrimitive(0), "buy_date" to JsonNull, "store" to JsonNull, "finished_on" to JsonNull)
        val pick = found[(form["name"] as JsonPrimitive).content]
        val ids = if (pick == null) emptyMap() else {
            mapOf("steam_app_id" to JsonPrimitive(pick.steamAppId), "rawg_id" to JsonPrimitive(pick.rawgId))
        }
        val body = JsonObject(hidden + form + ids)
        onChanged(if (dlc == null) repository.addDlc(item.id, body) else repository.updateDlc(item.id, dlc.id, body))
    }
}
