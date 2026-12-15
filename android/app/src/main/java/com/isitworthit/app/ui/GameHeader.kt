package com.isitworthit.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.AllPlatforms
import com.isitworthit.app.data.GameStatus
import com.isitworthit.app.data.Item
import com.isitworthit.app.data.RawgCandidate
import com.isitworthit.app.data.Repository
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cover, name, status and rating of a game or device. */
@Composable
fun ItemHeader(repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val actions = rememberActions()
    val overlays = LocalOverlays.current
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Cover(item.image, item.name, 120.dp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleLarge)
            if (item.kind == "game") {
                StatusMenu(item.status) { status ->
                    actions.run {
                        // finishing asks for the date, device and review
                        if (status == GameStatus.Finished) finishGame(overlays, repository, item, onChanged)
                        else onChanged(repository.setStatus(item.id, status))
                    }
                }
                if (item.status != GameStatus.Wishlist) {
                    Stars(item.rating) { rating -> actions.run { onChanged(repository.setRating(item.id, rating)) } }
                }
            }
            listOfNotNull(LocalCategoryNames.current[item.categoryId], item.developer, item.releaseDate?.take(4)).takeIf { it.isNotEmpty() }?.let {
                Text(it.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun StatusMenu(status: GameStatus?, onStatus: (GameStatus) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(status?.label ?: "No status") },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            GameStatus.entries.forEach { s ->
                DropdownMenuItem(text = { Text(s.label) }, onClick = { open = false; onStatus(s) })
            }
        }
    }
}

/** The "more" menu of a game or device: edit, RAWG match, own image, delete. */
@Composable
fun ItemMenu(repository: Repository, item: Item, onChanged: (Item) -> Unit, onDeleted: () -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var rawg by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { rawg = runCatching { repository.rawgEnabled() }.getOrDefault(false) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            actions.run("Image saved") {
                val image = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                onChanged(repository.uploadImage(item.id, image ?: throw IOException("can't read the image")))
            }
        }
    }

    @Composable
    fun Entry(label: String, onClick: () -> Unit) = DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onClick() })

    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Entry("Edit") { actions.run { editItem(overlays, repository, item, onChanged) } }
            if (item.kind == "game" && rawg) {
                Entry(if (item.rawgId == null) "Find info on RAWG" else "Change RAWG match") { pickRawg(overlays, repository, item, onChanged) }
            }
            if (item.rawgId != null) {
                Entry("Unlink from RAWG") { actions.run("Unlinked from RAWG") { onChanged(repository.removeRawg(item.id)) } }
            }
            Entry("Upload own image") { pickImage.launch("image/*") }
            if (item.imagePath != null) {
                Entry("Remove own image") { actions.run("Own image removed") { onChanged(repository.removeImage(item.id)) } }
            }
            Entry("Delete") { deleting = true }
        }
    }
    if (deleting) {
        ConfirmDialog(
            "Delete ${item.name}?", "Copies, hours, DLC and finishes are deleted too.", "Delete",
            onDismiss = { deleting = false },
        ) {
            actions.run("${item.name} deleted") {
                repository.deleteItem(item.id)
                onDeleted()
            }
        }
    }
}

private suspend fun editItem(overlays: Overlays, repository: Repository, item: Item, onChanged: (Item) -> Unit) {
    val isGame = item.kind == "game"
    val categories = repository.categories().filter { !isGame || it.type == "platform" }
    val fields = buildList {
        add(FormField("name", "Name", required = true))
        add(FormField("category_id", "Category", FieldKind.Id, required = true, options = categories.map { "${it.id}" to it.name }))
        if (isGame) {
            if (item.status == GameStatus.Wishlist) {
                add(FormField("target_price_cents", "Target price", FieldKind.Money))
            } else {
                add(FormField("started_on", "Started on", FieldKind.Date))
                add(FormField("last_played_on", "Last played on", FieldKind.Date))
            }
            add(FormField("steam_app_id", "Steam app ID", FieldKind.Int, hint = "Links the game to its Steam page."))
            add(FormField("ggdeals_slug", "gg.deals name", hint = "The last part of its address on gg.deals."))
        }
        add(FormField("notes", "Notes", FieldKind.Lines))
    }
    overlays.form(
        "Edit", fields,
        initial = mapOf(
            "name" to item.name,
            "category_id" to "${item.categoryId}",
            "target_price_cents" to centsText(item.targetPriceCents),
            "started_on" to (item.startedOn ?: ""),
            "last_played_on" to (item.lastPlayedOn ?: ""),
            "steam_app_id" to (item.steamAppId?.toString() ?: ""),
            "ggdeals_slug" to (item.ggdealsSlug ?: ""),
            "notes" to (item.notes ?: ""),
        ),
    ) { onChanged(repository.updateItem(item.id, it)) }
}

/** Search RAWG and link the picked game: its info and cover replace the current ones. */
private fun pickRawg(overlays: Overlays, repository: Repository, item: Item, onChanged: (Item) -> Unit) = overlays.open { close ->
    var name by remember { mutableStateOf(item.name) }
    var pick by remember { mutableStateOf<RawgCandidate?>(null) }
    FormPage(
        title = "Find info on RAWG", close = close, canSave = pick != null, saveLabel = "Use",
        save = { onChanged(repository.applyRawg(item.id, pick!!.rawgId)) },
    ) {
        OutlinedTextField(
            value = name, onValueChange = { name = it; pick = null }, label = { Text("Name") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        pick?.let { Text("Selected: ${it.name}${it.released?.let { d -> " (${d.take(4)})" } ?: ""}") }
        RawgSuggestions(repository, name) { pick = it }
    }
}

/** Switches between the entries of the same game on other platforms. */
@Composable
fun PlatformSwitch(item: Item, switchGame: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = true, onClick = {}, label = { Text(LocalCategoryNames.current[item.categoryId] ?: "This platform") })
        item.otherPlatforms.forEach { other ->
            FilterChip(
                selected = false,
                onClick = { switchGame(other.id) },
                label = { Text(if (other.hours > 0) "${other.categoryName} · ${hours(other.hours)}" else other.categoryName) },
            )
        }
    }
}

/** What all platforms of a game cost and gave together. */
@Composable
fun AllPlatformsCard(all: AllPlatforms) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("All platforms", style = MaterialTheme.typography.titleMedium)
            Figures(
                "Total paid" to money(all.totalPaidCents),
                "Net cost" to money(all.netCostCents),
                "Hours" to hours(all.hours),
                "Per hour" to perHour(all.costPerHourCents),
                "Break even" to if (all.worthIt) "Worth it" else "${hours(all.hoursToBreakEven)} to go",
                "Finished" to "${all.timesFinished}×",
                perRow = 3,
            )
        }
    }
}

/** The game on Steam, when its app ID is known, and on gg.deals while it's on the wishlist. */
@Composable
fun StoreLinks(item: Item) {
    val uriHandler = LocalUriHandler.current
    val links = listOfNotNull(
        item.steamAppId?.let { "Steam" to "https://store.steampowered.com/app/$it/" },
        if (item.status == GameStatus.Wishlist) "gg.deals" to ggDealsUrl(item.name, item.ggdealsSlug, item.steamAppId) else null,
        item.rawgSlug?.let { "RAWG" to "https://rawg.io/games/$it" },
    )
    if (links.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        links.forEach { (label, url) ->
            AssistChip(
                onClick = { uriHandler.openUri(url) },
                label = { Text(label) },
                trailingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, Modifier.size(16.dp)) },
            )
        }
    }
}

/** The game's page on gg.deals when its name there is known, else by Steam app ID, else a search for it. */
fun ggDealsUrl(name: String, slug: String?, steamAppId: Int?): String {
    fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    return when {
        slug != null -> "https://gg.deals/game/${encode(slug)}/"
        steamAppId != null -> "https://gg.deals/steam/app/$steamAppId/"
        else -> "https://gg.deals/games/?title=${encode(name)}"
    }
}
