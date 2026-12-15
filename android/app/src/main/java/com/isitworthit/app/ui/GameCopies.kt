package com.isitworthit.app.ui

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.isitworthit.app.data.Copy
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.Repository
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

val formatOptions = listOf("digital" to "Digital", "physical" to "Physical")
val conditionOptions = listOf("new" to "New", "used" to "Used")

@Composable
fun CopiesSection(repository: Repository, item: Item, openBundle: (Int) -> Unit, onChanged: (Item) -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    val counts = item.copiesSummary
    val title = if (counts.soldCopies > 0) "Copies (${counts.ownedCopies} owned, ${counts.soldCopies} sold)" else "Copies"
    Section(title, "Add", onAction = { actions.run { editCopy(overlays, repository, item, null, onChanged) } }) {
        if (item.copies.isEmpty()) Hint("No copies yet.")
        item.copies.forEach { copy ->
            EntryRow(
                title = copyTitle(copy),
                detail = copyDetail(copy),
                value = money(copy.buyPriceCents),
                faded = copy.isSold,
                onClick = { actions.run { editCopy(overlays, repository, item, copy, onChanged) } },
            )
            copy.bundleId?.let { id -> TextButton(onClick = { openBundle(id) }) { Text("Open bundle") } }
        }
    }
}

private fun copyTitle(copy: Copy): String = listOfNotNull(
    formatOptions.toMap()[copy.format],
    copy.condition?.let { conditionOptions.toMap()[it] },
    copy.store,
).joinToString(" · ")

private fun copyDetail(copy: Copy): String = listOfNotNull(
    if (copy.backup || copy.loaned) null else copy.buyDate?.let { "bought ${date(it)}" } ?: "buy date unknown",
    if (copy.isSold) "sold for ${money(copy.sellPriceCents)}${copy.sellDate?.let { " on ${date(it)}" } ?: ""}" else null,
    copy.daysOwned?.takeIf { !copy.isSold }?.let { "owned $it days" },
    "won".takeIf { copy.won },
    "traded".takeIf { copy.traded },
    "backup copy".takeIf { copy.backup },
    "loaned copy".takeIf { copy.loaned },
    copy.note,
).joinToString(" · ")

/** The target price of a wishlist game, and the way off the wishlist: buying it. */
@Composable
fun WishlistSection(repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    Section("Wishlist") {
        EntryRow("Target price", value = money(item.targetPriceCents), onClick = {
            overlays.form(
                "Target price", listOf(FormField("target_price_cents", "Target price", FieldKind.Money)),
                initial = mapOf("target_price_cents" to centsText(item.targetPriceCents)),
            ) { onChanged(repository.updateItem(item.id, it)) }
        })
        Button(onClick = { actions.run { editCopy(overlays, repository, item, null, onChanged) } }) { Text("Bought it") }
    }
}

/** Adds a copy, or edits [copy]. Buying a wishlist game is adding its first copy. */
private suspend fun editCopy(overlays: Overlays, repository: Repository, item: Item, copy: Copy?, onChanged: (Item) -> Unit) {
    val isGame = item.kind == "game"
    val inBundle = copy?.bundleId != null
    // backup and loaned copies are free, have no buy date and can't be sold
    val free = { v: FormValues -> v["backup"] == "true" || v["loaned"] == "true" }
    val fields = buildList {
        if (inBundle) {
            add(FormField("note", "Note", hint = "Bought in a bundle, which sets the buy date and price."))
        } else {
            add(FormField("buy_price_cents", "Price", FieldKind.Money, required = true, enabled = { !free(it) }))
            add(FormField("buy_date", "Bought on", FieldKind.Date, enabled = { !free(it) }))
            add(FormField("note", "Note"))
        }
        add(FormField("store", "Store", FieldKind.Suggest, options = repository.stores().map { it to it }))
        if (isGame) {
            add(FormField("format", "Format", FieldKind.Choice, required = true, options = formatOptions, enabled = { it["backup"] != "true" }))
        }
        add(FormField("condition", "Condition", FieldKind.Choice, options = conditionOptions, visible = { !isGame || it["format"] == "physical" }))
        add(FormField("sell_price_cents", "Sold for", FieldKind.Money, hint = "Filled in means this copy is sold.", enabled = { !free(it) }))
        add(FormField("sell_date", "Sold on", FieldKind.Date, visible = { !it["sell_price_cents"].isNullOrBlank() }))
        add(FormField("won", "Won, e.g. in a giveaway", FieldKind.Switch))
        add(FormField("traded", "Got it in a trade", FieldKind.Switch))
        if (isGame && !inBundle) {
            add(FormField("backup", "Backup copy", FieldKind.Switch, hint = "Free, digital, no buy date; can't be sold."))
            add(FormField("loaned", "Loaned copy", FieldKind.Switch, hint = "Borrowed: free, no buy date; can't be sold."))
        }
    }
    overlays.form(
        title = if (copy == null) "Add copy" else "Edit copy",
        fields = fields,
        initial = mapOf(
            "buy_price_cents" to centsText(copy?.buyPriceCents),
            "buy_date" to if (copy == null) LocalDate.now().toString() else copy.buyDate ?: "",
            "store" to (copy?.store ?: ""),
            "format" to (copy?.format ?: "digital"),
            "condition" to (copy?.condition ?: ""),
            "sell_price_cents" to centsText(copy?.sellPriceCents),
            "sell_date" to (copy?.sellDate ?: ""),
            "note" to (copy?.note ?: ""),
            "won" to "${copy?.won == true}",
            "traded" to "${copy?.traded == true}",
            "backup" to "${copy?.backup == true}",
            "loaned" to "${copy?.loaned == true}",
        ),
        onChange = { changed, values -> copyRules(changed, values, inBundle) },
        delete = copy?.takeIf { !inBundle }?.let {
            Delete("Delete this copy?", null) { onChanged(repository.deleteCopy(item.id, it.id)) }
        },
    ) { form ->
        // a digital copy has no condition and an unsold one no sell date: hidden fields are cleared
        var body = JsonObject(mapOf("condition" to JsonNull, "sell_date" to JsonNull) + form)
        if (!isGame) body = JsonObject(body + ("format" to FormField("format", "").toJson("physical")))
        onChanged(if (copy == null) repository.addCopy(item.id, body) else repository.updateCopy(item.id, copy.id, body))
    }
}

/** What else changes with a field, the same as in the web form (frontend/src/components/CopyModal.tsx). */
fun copyRules(changed: String, values: FormValues, inBundle: Boolean): FormValues {
    val on = values[changed] == "true"
    return when {
        // won and traded copies cost nothing; a bundle copy's price comes from the bundle
        changed in setOf("won", "traded") && on && !inBundle -> values + ("buy_price_cents" to "0,00")
        changed in setOf("backup", "loaned") && on -> {
            val digital = if (changed == "backup") mapOf("format" to "digital", "condition" to "") else emptyMap()
            values + digital + mapOf(
                "backup" to "${changed == "backup"}", "loaned" to "${changed == "loaned"}",
                "buy_price_cents" to "0,00", "buy_date" to "", "sell_price_cents" to "", "sell_date" to "",
            )
        }
        changed == "sell_price_cents" -> {
            val sold = !values[changed].isNullOrBlank()
            values + ("sell_date" to if (!sold) "" else values["sell_date"].orEmpty().ifBlank { LocalDate.now().toString() })
        }
        else -> values
    }
}
