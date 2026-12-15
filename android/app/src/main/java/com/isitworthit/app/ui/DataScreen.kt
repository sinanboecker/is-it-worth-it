package com.isitworthit.app.ui

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.Repository
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import java.time.LocalDate

/** A file picked on the phone, streamed to the server: a backup with images can be large. */
private class PickedFile(private val resolver: ContentResolver, private val uri: Uri) : RequestBody() {
    override fun contentType() = null
    override fun writeTo(sink: BufferedSink) {
        val input = resolver.openInputStream(uri) ?: throw IOException("can't read the file")
        input.use { sink.writeAll(it.source()) }
    }
}

/** The spreadsheets the server can import, with the counts of their previews. */
private enum class CsvImport(val label: String, val path: String, val hint: String, val counts: List<Pair<String, String>>) {
    Games(
        "Games of a category", "import-csv", "One game per row. The server finds the columns by their names.",
        listOf("create" to "New games", "add_copy" to "Added copies", "wishlist" to "Wishlist", "skip" to "Skipped"),
    ),
    Bundles(
        "Bundles", "bundles/import", "One bundle with its games per block.",
        listOf("new_bundles" to "New bundles", "new_games" to "New games", "moved_copies" to "Moved copies", "added_copies" to "Added copies"),
    ),
    Finishes(
        "Finish dates", "import/finish-dates", "A date and a name per row. Names that fit several games are skipped here; pick them in the web UI.",
        listOf("fill" to "Filled dates", "add" to "New finishes", "already" to "Known", "skip" to "Skipped"),
    ),
}

/** Backups of everything, and imports. */
@Composable
fun DataScreen(repository: Repository, onBack: () -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    val resolver = LocalContext.current.contentResolver
    var replace by rememberSaveable { mutableStateOf(false) }
    var csv by rememberSaveable { mutableStateOf(CsvImport.Games) }

    fun save(uri: Uri?, images: Boolean) {
        if (uri == null) return
        actions.run("Backup saved") {
            (resolver.openOutputStream(uri, "wt") ?: throw IOException("can't write the file")).use { repository.export(images, it) }
        }
    }
    val saveJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { save(it, images = false) }
    val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { save(it, images = true) }

    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            overlays.open { close ->
                FormPage(
                    title = "Restore a backup", close = close, canSave = true, saveLabel = if (replace) "Replace" else "Import",
                    success = "Backup restored",
                    save = { repository.importJson(PickedFile(resolver, uri), replace) },
                ) {
                    if (replace) {
                        Text(
                            "All games, hardware, bundles, PC parts and camera gear on the server are deleted and replaced by the " +
                                "content of this file. This can't be undone.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text("The file is imported into the empty server.")
                    }
                }
            }
        }
    }
    val openCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) actions.run { importCsv(overlays, repository, csv, PickedFile(resolver, uri)) }
    }

    Page("Data", onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section("Back up") {
                Hint("Everything on the server as one file, which can be restored later.")
                OutlinedButton(onClick = { saveJson.launch("is-it-worth-it-${LocalDate.now()}.json") }) { Text("Save backup") }
                OutlinedButton(onClick = { saveZip.launch("is-it-worth-it-${LocalDate.now()}.zip") }) { Text("Save backup with images") }
            }
            Section("Restore") {
                Hint("An empty server takes a backup as it is. A server in use has to be replaced completely.")
                OutlinedButton(onClick = { replace = false; openBackup.launch(arrayOf("*/*")) }) { Text("Import into an empty server") }
                OutlinedButton(onClick = { replace = true; openBackup.launch(arrayOf("*/*")) }) {
                    Text("Replace everything", color = MaterialTheme.colorScheme.error)
                }
            }
            Section("Import a spreadsheet (CSV)") {
                Dropdown("What's in it", csv.label, CsvImport.entries.map { it.label }) { csv = CsvImport.entries[it] }
                Hint(csv.hint)
                Button(onClick = { openCsv.launch(arrayOf("*/*")) }) { Text("Choose a file") }
                Hint("You see what would change before anything is saved.")
            }
        }
    }
}

/** Asks where the games belong, shows what the file would change, and imports it. */
private suspend fun importCsv(overlays: Overlays, repository: Repository, csv: CsvImport, file: RequestBody) {
    if (csv == CsvImport.Finishes) {
        val preview = repository.importFile("${csv.path}/preview", file)
        return showPreview(overlays, csv, preview, preview) { repository.importRows("${csv.path}/commit", preview.getValue("rows")) }
    }
    val categories = repository.categories().filter { it.type == "platform" }.map { "${it.id}" to it.name }
    val devices = repository.deviceOptions()
    val storeKey = if (csv == CsvImport.Games) "default_store" else "store"
    val formatKey = if (csv == CsvImport.Games) "default_format" else "format"
    overlays.form(
        "Import CSV",
        listOf(
            FormField("category_id", "Category", FieldKind.Id, required = true, options = categories),
            FormField("hardware_id", "Device the hours were played on", FieldKind.Id, options = devices),
            FormField(storeKey, "Store", FieldKind.Suggest, options = repository.stores().map { it to it }),
            FormField(formatKey, "Format", FieldKind.Choice, required = true, options = formatOptions),
        ),
        initial = mapOf("category_id" to (categories.firstOrNull()?.first ?: ""), formatKey to "digital"),
        saveLabel = "Preview",
    ) { form ->
        val options = form.mapNotNull { (key, value) -> value.jsonPrimitive.contentOrNull?.let { key to it } }.toMap()
        if (csv == CsvImport.Games) {
            val path = "categories/${options["category_id"]}/${csv.path}"
            val preview = repository.importFile("$path/preview", file, options - "category_id")
            showPreview(overlays, csv, preview, preview.getValue("totals").jsonObject) {
                repository.importRows("$path/commit", preview.getValue("rows"))
            }
        } else {
            val preview = repository.importFile("${csv.path}/preview", file, options)
            showPreview(overlays, csv, preview, preview) { repository.importFile("${csv.path}/commit", file, options) }
        }
    }
}

private fun showPreview(overlays: Overlays, csv: CsvImport, preview: JsonObject, counts: JsonObject, commit: suspend () -> JsonObject) {
    val rows = (preview["rows"] ?: preview["bundles"]) as? JsonArray ?: JsonArray(emptyList())
    val problems = rows.map { it.jsonObject }.flatMap { row ->
        listOf("errors", "warnings").flatMap { key -> (row[key] as? JsonArray).orEmpty() }
            .map { "Line ${row["line"]?.jsonPrimitive?.content} (${row.text("name") ?: "?"}): ${it.jsonPrimitive.content}" }
    }
    overlays.open { close ->
        FormPage(
            title = "Preview", close = close, canSave = preview["can_commit"] == JsonPrimitive(true), saveLabel = "Import",
            success = "Imported", save = { commit() },
        ) {
            Figures(*csv.counts.map { (key, label) -> label to "${counts.int(key) ?: 0}" }.toTypedArray(), perRow = 2)
            if (preview["can_commit"] != JsonPrimitive(true)) {
                Text("This file can't be imported as it is.", color = MaterialTheme.colorScheme.error)
            }
            problems.forEach { Hint(it) }
        }
    }
}
