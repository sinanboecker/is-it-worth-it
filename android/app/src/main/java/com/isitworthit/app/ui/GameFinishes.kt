package com.isitworthit.app.ui

import androidx.compose.runtime.Composable
import com.isitworthit.app.data.Completion
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.PlayLink
import com.isitworthit.app.data.Repository
import java.time.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Every device as options of a device picker. */
suspend fun Repository.deviceOptions(): List<Pair<String, String>> = hardware().map { "${it.id}" to it.name }

/** The device played on last, preselected when logging hours or finishing a game. */
fun lastUsedDevice(devices: List<PlayLink>): PlayLink? =
    devices.sortedWith(compareByDescending<PlayLink> { it.lastPlayedAt ?: "" }.thenByDescending { it.hours }).firstOrNull()

/** Asks when, where and how a game was finished; saving it also sets the status. */
suspend fun finishGame(overlays: Overlays, repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val fields = listOf(
        FormField("finished_on", "Finished on", FieldKind.Date, hint = "Clear it if you don't know the date."),
        FormField("hardware_id", "Device", FieldKind.Id, options = repository.deviceOptions()),
        FormField("review", "Review", FieldKind.Lines),
        FormField("rating", "Rating", FieldKind.Rating),
    )
    overlays.form(
        "Finished", fields,
        initial = mapOf(
            "finished_on" to LocalDate.now().toString(),
            "hardware_id" to (lastUsedDevice(item.devices)?.hardwareId?.toString() ?: ""),
            "rating" to numberText(item.rating),
        ),
    ) { body ->
        var result = repository.addCompletion(item.id, JsonObject(body - "rating"))
        val rating = body["rating"]?.jsonPrimitive?.doubleOrNull
        if (rating != item.rating) result = repository.setRating(item.id, rating)
        onChanged(result)
    }
}

@Composable
fun CompletionsSection(repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    Section("Finished", "Add", onAction = { actions.run { finishGame(overlays, repository, item, onChanged) } }) {
        if (item.completions.isEmpty()) Hint("Not finished yet.")
        item.completions.forEach { c ->
            EntryRow(
                title = c.finishedOn?.let(::date) ?: "Date unknown",
                detail = listOfNotNull(c.startedOn?.let { "started ${date(it)}" }, c.hardwareName, c.review).joinToString(" · "),
                onClick = { actions.run { editCompletion(overlays, repository, item, c, onChanged) } },
            )
        }
    }
}

private suspend fun editCompletion(
    overlays: Overlays, repository: Repository, item: Item, completion: Completion, onChanged: (Item) -> Unit,
) = overlays.form(
    "Edit finish",
    listOf(
        FormField("started_on", "Started on", FieldKind.Date),
        FormField("finished_on", "Finished on", FieldKind.Date),
        FormField("hardware_id", "Device", FieldKind.Id, options = repository.deviceOptions()),
        FormField("review", "Review", FieldKind.Lines),
    ),
    initial = mapOf(
        "started_on" to (completion.startedOn ?: ""),
        "finished_on" to (completion.finishedOn ?: ""),
        "hardware_id" to (completion.hardwareId?.toString() ?: ""),
        "review" to (completion.review ?: ""),
    ),
    delete = Delete("Delete this finish?", null) { onChanged(repository.deleteCompletion(item.id, completion.id)) },
) { onChanged(repository.updateCompletion(item.id, completion.id, it)) }
