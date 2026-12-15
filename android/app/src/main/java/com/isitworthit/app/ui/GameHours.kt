package com.isitworthit.app.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.PlayLink
import com.isitworthit.app.data.PlaySession
import com.isitworthit.app.data.Repository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val RECENT_SESSIONS = 5

/** The devices a game was played on, with their total hours. */
@Composable
fun DevicesSection(repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    Section("Devices & hours", "Add", onAction = { actions.run { editDevice(overlays, repository, item, null, onChanged) } }) {
        if (item.devices.isEmpty()) Hint("No device yet.")
        item.devices.forEach { link ->
            EntryRow(
                title = link.hardwareName + if (link.emulated) " (emulated)" else "",
                value = hours(link.hours),
                onClick = { actions.run { editDevice(overlays, repository, item, link, onChanged) } },
            )
        }
    }
}

/** Sets a device's total hours. The server takes the whole list of devices, so the others are sent along. */
private suspend fun editDevice(overlays: Overlays, repository: Repository, item: Item, link: PlayLink?, onChanged: (Item) -> Unit) {
    val others = item.devices.filter { it.hardwareId != link?.hardwareId }
    val taken = others.map { "${it.hardwareId}" }.toSet()
    val keep = others.map {
        buildJsonObject {
            put("hardware_id", it.hardwareId)
            put("hours", it.hours)
            put("emulated", it.emulated)
        }
    }
    overlays.form(
        title = if (link == null) "Add device" else "Device & hours",
        fields = listOfNotNull(
            FormField("hardware_id", "Device", FieldKind.Id, required = true, options = repository.deviceOptions().filter { it.first !in taken }),
            FormField("hours", "Total hours", FieldKind.Number, required = true),
            // a new device gets the server's default for this
            link?.let { FormField("emulated", "Emulated", FieldKind.Switch) },
        ),
        initial = mapOf(
            "hardware_id" to (link?.hardwareId?.toString() ?: ""),
            "hours" to numberText(link?.hours ?: 0.0),
            "emulated" to "${link?.emulated == true}",
        ),
        delete = link?.let {
            Delete("Remove ${it.hardwareName}?", "Its ${hours(it.hours)} are removed from this game.") {
                onChanged(repository.setPlayLinks(item.id, keep))
            }
        },
    ) { body: JsonObject -> onChanged(repository.setPlayLinks(item.id, keep + body)) }
}

/** When the game was played; hours logged without a session are only counted. */
@Composable
fun SessionsSection(repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    var showAll by rememberSaveable { mutableStateOf(false) }
    Section("Sessions (${item.sessions.size})") {
        item.sessions.take(if (showAll) item.sessions.size else RECENT_SESSIONS).forEach { session ->
            EntryRow(
                title = date(session.playedOn),
                detail = session.hardwareName,
                value = hours(session.hours),
                onClick = { actions.run { editSession(overlays, repository, session, onChanged) } },
            )
        }
        if (item.sessions.size > RECENT_SESSIONS) {
            TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Show fewer" else "Show all ${item.sessions.size}") }
        }
        if (item.unloggedHours > 0) Hint("${hours(item.unloggedHours)} without a session")
    }
}

private suspend fun editSession(overlays: Overlays, repository: Repository, session: PlaySession, onChanged: (Item) -> Unit) =
    overlays.form(
        "Edit session",
        listOf(
            FormField("played_on", "Played on", FieldKind.Date, required = true),
            FormField("hardware_id", "Device", FieldKind.Id, required = true, options = repository.deviceOptions()),
            FormField("hours", "Hours", FieldKind.Number, required = true, hint = "The device's total hours change with the session."),
        ),
        initial = mapOf(
            "played_on" to session.playedOn,
            "hardware_id" to "${session.hardwareId}",
            "hours" to numberText(session.hours),
        ),
        delete = Delete(
            "Delete the session of ${date(session.playedOn)}?",
            "Its ${hours(session.hours)} are taken off ${session.hardwareName}'s total.",
        ) { onChanged(repository.deleteSession(session.id)) },
    ) { onChanged(repository.updateSession(session.id, it)) }
