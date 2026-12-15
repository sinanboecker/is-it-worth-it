package com.isitworthit.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.isitworthit.app.data.Bundle
import com.isitworthit.app.data.Repository
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

/** A game or device of the bundle being edited: one that is in it already ([copyId]), or one to add. */
private data class BundleEntry(
    val name: String,
    val copyId: Int? = null,
    /** An existing game to add a copy to; else a new one is created in [categoryId]. */
    val itemId: Int? = null,
    val categoryId: Int? = null,
    val hardware: Boolean = false,
    val format: String = "digital",
    val reference: Int? = null,
    val share: Int? = null,
) {
    fun toJson(mode: String) = buildJsonObject {
        put("item_id", itemId)
        if (itemId == null) {
            put("new_item", buildJsonObject {
                put("category_id", categoryId)
                put("kind", if (hardware) "hardware" else "game")
                put("name", name)
            })
        }
        put("reference_price_cents", reference)
        put("buy_price_cents", share.takeIf { mode == MANUAL })
        put("format", if (hardware) "physical" else format)
    }
}

/** Adds a bundle, or edits [bundle]: its price, how that is split, and its games. */
suspend fun editBundle(
    overlays: Overlays, repository: Repository, bundle: Bundle?, onSaved: (Bundle) -> Unit, onDeleted: () -> Unit,
) {
    val stores = repository.stores().map { it to it }
    val gamesOnly = bundle?.isGameBundle ?: true
    val categories = repository.categories().filter { !gamesOnly || it.type == "platform" }.map { "${it.id}" to it.name }
    // existing games by the name they're picked with; the category tells platforms apart
    val names = categories.toMap()
    val existing = repository.everything().filter { !gamesOnly || it.kind == "game" }
        .associateBy { "${it.name} (${names["${it.categoryId}"] ?: "?"})" }

    val fields = buildList {
        add(FormField("name", "Name", required = true))
        add(FormField("url", "Link", FieldKind.Url, hint = "Starts with http:// or https://"))
        add(FormField("buy_date", "Bought on", FieldKind.Date, required = true))
        add(FormField("store", "Store", FieldKind.Suggest, options = stores))
        add(FormField("total_price_cents", "Price", FieldKind.Money, required = true))
        add(
            FormField(
                "other_sales_cents", "Earned from other sales", FieldKind.Money,
                hint = "Games or keys you sold without listing them. Lowers what the listed games cost.",
            ),
        )
        add(FormField("split_mode", "Split the price", FieldKind.Choice, required = true, options = splitOptions("By standalone prices")))
        add(FormField("notes", "Notes", FieldKind.Lines))
        if (bundle != null) {
            val sold = { v: FormValues -> v["sold_as_bundle"] == "true" }
            add(FormField("sold_as_bundle", "Sold as a whole", FieldKind.Switch))
            add(FormField("sell_total_cents", "Sold for", FieldKind.Money, required = true, visible = sold))
            add(FormField("sell_date", "Sold on", FieldKind.Date, required = true, visible = sold))
        }
    }
    overlays.open { close ->
        var values by remember {
            mutableStateOf<FormValues>(
                mapOf(
                    "name" to (bundle?.name ?: ""),
                    "url" to (bundle?.url ?: ""),
                    "buy_date" to (bundle?.buyDate ?: LocalDate.now().toString()),
                    "store" to (bundle?.store ?: ""),
                    "total_price_cents" to centsText(bundle?.totalPriceCents),
                    "other_sales_cents" to centsText(bundle?.otherSalesCents?.takeIf { it > 0 }),
                    "split_mode" to (bundle?.splitMode ?: EQUAL),
                    "notes" to (bundle?.notes ?: ""),
                    "sold_as_bundle" to "${bundle?.soldAsBundle == true}",
                    "sell_total_cents" to centsText(bundle?.sellTotalCents),
                    "sell_date" to (bundle?.sellDate ?: LocalDate.now().toString()),
                ),
            )
        }
        val entries = remember {
            mutableStateListOf<BundleEntry>().apply {
                bundle?.copies?.forEach {
                    add(BundleEntry(it.itemName, copyId = it.copyId, reference = it.referencePriceCents, share = it.buyPriceCents))
                }
            }
        }
        val mode = values.getValue("split_mode")
        val total = parseCents(values["total_price_cents"].orEmpty())
            ?.let { maxOf(0, it - (parseCents(values["other_sales_cents"].orEmpty()) ?: 0)) }
        val split = rememberSplit(repository, total, mode, entries.map { it.reference }, entries.map { it.share })

        fun editEntry(index: Int?) {
            val entry = index?.let { entries[it] }
            val last = entries.lastOrNull { it.copyId == null }
            val isNew = { v: FormValues -> v["name"] !in existing }
            val entryFields = buildList {
                if (entry?.copyId == null) {
                    add(
                        FormField(
                            "name", "Name", FieldKind.Suggest, required = true, options = existing.keys.map { it to it },
                            hint = "Pick one you already have, or type a new name.",
                        ),
                    )
                    add(FormField("category", "Category", FieldKind.Id, required = true, options = categories, visible = isNew))
                    if (!gamesOnly) add(FormField("hardware", "A device, not a game", FieldKind.Switch, visible = isNew))
                    add(FormField("format", "Format", FieldKind.Choice, required = true, options = formatOptions))
                }
                if (mode == PROPORTIONAL) add(FormField("reference", "Standalone price", FieldKind.Money))
                if (mode == MANUAL) add(FormField("share", "Share of the price", FieldKind.Money, required = true))
            }
            overlays.form(
                title = entry?.name ?: if (gamesOnly) "Add game" else "Add game or device",
                fields = entryFields,
                saveLabel = "Done",
                initial = mapOf(
                    // an existing game is shown by the name it was picked with
                    "name" to (entry?.let { e -> existing.entries.find { it.value.id == e.itemId }?.key ?: e.name } ?: ""),
                    // a new game starts like the one before
                    "category" to ((entry ?: last)?.categoryId?.toString() ?: categories.firstOrNull()?.first ?: ""),
                    "hardware" to "${entry?.hardware == true}",
                    "format" to ((entry ?: last)?.format ?: "digital"),
                    "reference" to centsText(entry?.reference),
                    "share" to centsText(entry?.share),
                ),
            ) { form ->
                val picked = existing[form.text("name")]
                val base = if (entry?.copyId != null) entry else BundleEntry(
                    name = picked?.name ?: form.text("name")!!,
                    itemId = picked?.id,
                    categoryId = picked?.categoryId ?: form.int("category"),
                    hardware = form.text("hardware") == "true",
                    format = form.text("format")!!,
                )
                val new = base.copy(
                    reference = if ("reference" in form) form.int("reference") else entry?.reference,
                    share = if ("share" in form) form.int("share") else entry?.share,
                )
                if (index == null) entries.add(new) else entries[index] = new
            }
        }

        FormPage(
            title = if (bundle == null) "Add bundle" else "Edit bundle", close = close,
            canSave = formValid(fields, values) && split.isValid(entries.size),
            delete = bundle?.let {
                Delete("Delete ${it.name}?", "The copies bought in this bundle are deleted; the games and devices stay.") {
                    repository.deleteBundle(it.id)
                    onDeleted()
                }
            },
            save = {
                val (kept, added) = entries.partition { it.copyId != null }
                val newEntries = JsonArray(added.map { it.toJson(mode) })
                fun perCopy(value: (BundleEntry) -> Int?) =
                    JsonObject(kept.mapNotNull { e -> value(e)?.let { "${e.copyId}" to JsonPrimitive(it) } }.toMap())
                val form = formBody(fields, values).let { if (it["other_sales_cents"] == JsonNull) it + ("other_sales_cents" to JsonPrimitive(0)) else it }
                val body = if (bundle == null) form + ("entries" to newEntries) else {
                    mapOf("sell_total_cents" to JsonNull, "sell_date" to JsonNull) + form + mapOf(
                        "new_entries" to newEntries,
                        "reference_prices" to perCopy { it.reference },
                        "manual_shares" to if (mode == MANUAL) perCopy { it.share ?: 0 } else JsonNull,
                    )
                }
                onSaved(repository.saveBundle(bundle?.id, JsonObject(body)))
            },
        ) {
            FormFields(fields, values) { key, value -> values = values + (key to value) }
            Text(if (gamesOnly) "Games" else "Games and devices", style = MaterialTheme.typography.titleMedium)
            if (entries.isEmpty()) Hint("Without games the bundle only keeps its price and the money from its sales.")
            entries.forEachIndexed { index, entry ->
                // what is in the bundle already can't be taken out, and only its share can change
                val editable = entry.copyId == null || mode != EQUAL
                SplitRow(
                    entry.name,
                    listOfNotNull(
                        if (entry.copyId != null) null else if (entry.itemId != null) "existing" else "new",
                        entry.categoryId?.let { names["$it"] },
                        entry.reference?.takeIf { mode == PROPORTIONAL }?.let { "alone ${money(it)}" },
                    ).joinToString(" · "),
                    split.shares?.getOrNull(index),
                    onRemove = if (entry.copyId == null) ({ entries.removeAt(index); Unit }) else null,
                    onClick = if (editable) ({ editEntry(index) }) else null,
                )
            }
            SplitError(split)
            OutlinedButton(onClick = { editEntry(null) }) { Text(if (gamesOnly) "Add game" else "Add game or device") }
        }
    }
}
