package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.PcBuild
import com.isitworthit.app.data.PcPart
import com.isitworthit.app.data.PcPurchase
import com.isitworthit.app.data.PcSale
import com.isitworthit.app.data.Repository
import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The forms of the PC page; [changed] reloads it after each save. */
class PcForms(private val repository: Repository, private val overlays: Overlays, private val actions: Actions, private val changed: () -> Unit) {

    fun build(build: PcBuild?) = actions.run {
        overlays.form(
            if (build == null) "New build" else "Edit build",
            listOf(
                FormField("name", "Name", required = true),
                FormField(
                    "hardware_id", "Device", FieldKind.Id, options = repository.deviceOptions(),
                    hint = "The hardware your game hours are logged on, to show them for this build.",
                ),
                FormField("notes", "Notes", FieldKind.Lines),
            ),
            initial = mapOf(
                "name" to (build?.name ?: ""),
                "hardware_id" to (build?.hardwareId?.toString() ?: ""),
                "notes" to (build?.notes ?: ""),
            ),
            delete = build?.let {
                Delete("Delete ${it.name}?", "Its parts stay, without a build.") { repository.deletePcBuild(it.id); changed() }
            },
        ) { repository.savePcBuild(build?.id, it); changed() }
    }

    fun part(part: PcPart?, builds: List<PcBuild>, buildId: Int? = null) {
        val sold = { v: FormValues -> !v["sell_price_cents"].isNullOrBlank() }
        val fromPurchase = part?.purchaseId != null
        val inSale = part?.saleId != null
        overlays.form(
            if (part == null) "Add part" else "Edit part",
            listOf(
                FormField("name", "Name", required = true),
                FormField("category", "Category", FieldKind.Choice, required = true, options = pcPartCategories),
                FormField(
                    "build_id", "Build", FieldKind.Id, options = builds.map { "${it.id}" to it.name },
                    // a sold part isn't in a build any more
                    visible = { !sold(it) },
                ),
                FormField("buy_date", "Bought on", FieldKind.Date, required = true, enabled = { !fromPurchase }),
                FormField(
                    "buy_price_cents", "Price", FieldKind.Money, required = true, enabled = { !fromPurchase },
                    hint = part?.purchaseName?.let { "Date and price are set by the purchase “$it”." },
                ),
                FormField("used_until", "Used until", FieldKind.Date, hint = "Leave it empty while the part is in use."),
                FormField(
                    "sell_price_cents", "Sold for", FieldKind.Money, enabled = { !inSale },
                    hint = if (inSale) "Sold together with other parts${part?.saleName?.let { " (“$it”)" } ?: ""}." else null,
                ),
                FormField("notes", "Notes", FieldKind.Lines),
            ),
            initial = mapOf(
                "name" to (part?.name ?: ""),
                "category" to (part?.category ?: ""),
                "build_id" to ((if (part == null) buildId else part.buildId)?.toString() ?: ""),
                "buy_date" to (part?.buyDate ?: LocalDate.now().toString()),
                "buy_price_cents" to centsText(part?.buyPriceCents),
                "used_until" to (part?.usedUntil ?: ""),
                "sell_price_cents" to centsText(part?.sellPriceCents),
                "notes" to (part?.notes ?: ""),
            ),
            delete = part?.let { Delete("Delete ${it.name}?", "The part is removed for good.") { repository.deletePcPart(it.id); changed() } },
            valid = { it["used_until"].isNullOrBlank() || it["used_until"]!! >= it["buy_date"].orEmpty() },
            footer = part?.saleId?.let { id ->
                { close -> OutlinedButton(onClick = { close(); actions.run { editSale(id) } }) { Text("Edit the sale") } }
            },
        ) { form -> repository.savePcPart(part?.id, JsonObject(mapOf("build_id" to JsonNull) + form)); changed() }
    }

    /** A part of a purchase while it's edited; [id] is null for a new one. */
    private data class PartDraft(
        val id: Int?, val name: String, val category: String, val value: Int?, val share: Int?, val build: Int?, val sold: Boolean,
    )

    fun purchase(purchase: PcPurchase?, builds: List<PcBuild>) = actions.run {
        val stores = repository.stores().map { it to it }
        val fields = listOf(
            FormField("name", "Name", required = true, hint = "e.g. Used gaming PC"),
            FormField("buy_date", "Bought on", FieldKind.Date, required = true),
            FormField("store", "Store", FieldKind.Suggest, options = stores),
            FormField("total_price_cents", "Price", FieldKind.Money, required = true),
            FormField("split_mode", "Split the price", FieldKind.Choice, required = true, options = splitOptions("By the parts' values")),
            FormField("notes", "Notes", FieldKind.Lines),
        )
        overlays.open { close ->
            var values by remember {
                mutableStateOf<FormValues>(
                    mapOf(
                        "name" to (purchase?.name ?: ""),
                        "buy_date" to (purchase?.buyDate ?: LocalDate.now().toString()),
                        "store" to (purchase?.store ?: ""),
                        "total_price_cents" to centsText(purchase?.totalPriceCents),
                        "split_mode" to (purchase?.splitMode ?: EQUAL),
                        "notes" to (purchase?.notes ?: ""),
                    ),
                )
            }
            val rows = remember {
                mutableStateListOf<PartDraft>().apply {
                    purchase?.parts?.forEach {
                        add(PartDraft(it.id, it.name, it.category, it.valueCents, it.buyPriceCents, it.buildId, it.sellPriceCents != null))
                    }
                }
            }
            val mode = values.getValue("split_mode")
            val split = rememberSplit(
                repository, parseCents(values["total_price_cents"].orEmpty()), mode, rows.map { it.value }, rows.map { it.share },
            )

            fun editRow(index: Int?) {
                val row = index?.let { rows[it] }
                val rowFields = listOfNotNull(
                    FormField("name", "Part", required = true),
                    FormField("category", "Category", FieldKind.Choice, required = true, options = pcPartCategories),
                    if (mode == PROPORTIONAL) FormField("value", "Worth alone", FieldKind.Money, required = true) else null,
                    if (mode == MANUAL) FormField("share", "Share of the price", FieldKind.Money, required = true) else null,
                    if (row?.sold == true) null else FormField("build", "Build", FieldKind.Id, options = builds.map { "${it.id}" to it.name }),
                )
                overlays.form(
                    if (row == null) "Add part" else "Edit part", rowFields, saveLabel = "Done",
                    initial = mapOf(
                        "name" to (row?.name ?: ""), "category" to (row?.category ?: ""), "value" to centsText(row?.value),
                        "share" to centsText(row?.share), "build" to (row?.build?.toString() ?: ""),
                    ),
                ) { form ->
                    val new = PartDraft(
                        id = row?.id, name = form.text("name")!!, category = form.text("category")!!,
                        value = form.int("value") ?: row?.value, share = form.int("share") ?: row?.share,
                        build = form.int("build"), sold = row?.sold == true,
                    )
                    if (index == null) rows.add(new) else rows[index] = new
                }
            }

            FormPage(
                title = if (purchase == null) "Add purchase" else "Edit purchase", close = close,
                canSave = formValid(fields, values) && split.isValid(rows.size),
                delete = purchase?.let {
                    Delete("Delete ${it.name}?", "Its parts stay, with the price they have now.") { repository.deletePcPurchase(it.id); changed() }
                },
                save = {
                    val parts = JsonArray(rows.map { row ->
                        buildJsonObject {
                            put("id", row.id)
                            put("name", row.name)
                            put("category", row.category)
                            put("value_cents", row.value)
                            put("buy_price_cents", row.share.takeIf { mode == MANUAL })
                            put("build_id", row.build.takeIf { !row.sold })
                        }
                    })
                    repository.savePcPurchase(purchase?.id, JsonObject(formBody(fields, values) + ("parts" to parts)))
                    changed()
                },
            ) {
                FormFields(fields, values) { key, value -> values = values + (key to value) }
                Text("Parts", style = MaterialTheme.typography.titleMedium)
                if (purchase != null) Hint("Taking a part out of the purchase keeps the part.")
                rows.forEachIndexed { index, row ->
                    SplitRow(
                        row.name,
                        listOfNotNull(
                            pcPartCategories.toMap()[row.category],
                            builds.find { it.id == row.build }?.name,
                            "sold".takeIf { row.sold },
                            row.value?.takeIf { mode == PROPORTIONAL }?.let { "worth ${money(it)}" },
                        ).joinToString(" · "),
                        split.shares?.getOrNull(index),
                        onRemove = { rows.removeAt(index) },
                        onClick = { editRow(index) },
                    )
                }
                SplitError(split)
                OutlinedButton(onClick = { editRow(null) }) { Text("Add part") }
            }
        }
    }

    private suspend fun editSale(id: Int) = repository.pcSale(id).let { saleForm(it, it.parts) }

    /** Sells some of [parts] together for one price. */
    fun sell(parts: List<PcPart>) = saleForm(null, parts)

    private fun saleForm(sale: PcSale?, parts: List<PcPart>) {
        val fields = listOf(
            FormField("total_price_cents", "Sold for", FieldKind.Money, required = true),
            FormField("sell_date", "Sold on", FieldKind.Date, required = true),
            FormField("split_mode", "Split the price", FieldKind.Choice, required = true, options = splitOptions("By the buy prices")),
            FormField("name", "Name", hint = "e.g. Kleinanzeigen bundle"),
            FormField("notes", "Notes", FieldKind.Lines),
        )
        overlays.open { close ->
            var values by remember {
                mutableStateOf<FormValues>(
                    mapOf(
                        "total_price_cents" to centsText(sale?.totalPriceCents),
                        "sell_date" to (sale?.sellDate ?: LocalDate.now().toString()),
                        "split_mode" to (sale?.splitMode ?: PROPORTIONAL),
                        "name" to (sale?.name ?: ""),
                        "notes" to (sale?.notes ?: ""),
                    ),
                )
            }
            val selected = remember { mutableStateListOf<Int>().apply { if (sale != null) addAll(parts.map { it.id }) } }
            val shares = remember { mutableStateMapOf<Int, String>().apply { parts.forEach { put(it.id, centsText(it.sellPriceCents)) } } }
            val sold = parts.filter { it.id in selected }
            val mode = values.getValue("split_mode")
            val weights = sold.map { it.buyPriceCents }
            // like the server: parts that cost nothing share equally
            val effectiveMode = if (mode == PROPORTIONAL && weights.all { it == 0 }) EQUAL else mode
            val split = rememberSplit(
                repository, parseCents(values["total_price_cents"].orEmpty()), effectiveMode, weights, sold.map { parseCents(shares[it.id].orEmpty()) },
            )
            val early = sold.find { it.buyDate > values["sell_date"].orEmpty() }

            FormPage(
                title = if (sale == null) "Sell together" else "Edit sale", close = close,
                canSave = formValid(fields, values) && sold.isNotEmpty() && split.isValid(sold.size) && early == null,
                saveLabel = if (sale == null) "Sell" else "Save",
                delete = sale?.let { Delete("Delete this sale?", "Its parts aren't sold any more.") { repository.deletePcSale(it.id); changed() } },
                save = {
                    val body = JsonArray(sold.map { part ->
                        buildJsonObject {
                            put("id", part.id)
                            put("sell_price_cents", if (mode == MANUAL) JsonPrimitive(parseCents(shares[part.id].orEmpty())) else JsonNull)
                        }
                    })
                    repository.savePcSale(sale?.id, JsonObject(formBody(fields, values) + ("parts" to body)))
                    changed()
                },
            ) {
                Hint("The parts leave their builds and count as used until the sale.")
                FormFields(fields, values) { key, value -> values = values + (key to value) }
                early?.let { Text("${it.name} was bought later.", color = MaterialTheme.colorScheme.error) }
                SplitError(split)
                Text("Parts", style = MaterialTheme.typography.titleMedium)
                parts.forEach { part ->
                    val checked = part.id in selected
                    Row(
                        Modifier.toggleable(checked, role = Role.Checkbox) { if (it) selected.add(part.id) else selected.remove(part.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, Modifier.padding(end = 12.dp))
                        EntryRow(
                            part.name, "bought for ${money(part.buyPriceCents)}",
                            split.shares?.getOrNull(sold.indexOf(part))?.takeIf { checked }?.let { money(it) },
                        )
                    }
                    if (checked && mode == MANUAL) {
                        MoneyField("Share of ${part.name}", shares[part.id].orEmpty(), { shares[part.id] = it }, Modifier)
                    }
                }
            }
        }
    }
}
