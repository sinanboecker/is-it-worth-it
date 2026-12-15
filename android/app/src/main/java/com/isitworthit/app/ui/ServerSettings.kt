package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.Category
import com.isitworthit.app.data.Repository

private val categoryTypes = listOf("platform" to "Platform (games and hardware)", "hardware_only" to "Hardware only")
private val categoryIcons = listOf(
    "pc" to "PC", "playstation" to "PlayStation", "ps4" to "PS4", "ps5" to "PS5", "nintendo" to "Nintendo",
    "switch2" to "Switch 2", "xbox" to "Xbox", "xbox360" to "Xbox 360", "xbox_one" to "Xbox One",
    "xbox_series" to "Xbox Series", "handheld" to "Handheld", "folder" to "Folder",
)
private val splitModes = splitOptions("By standalone prices")

/** The settings kept on the server: they apply to the web UI too. */
@Composable
fun ServerSettings(repository: Repository, openData: () -> Unit, openChangelog: () -> Unit) {
    val overlays = LocalOverlays.current
    val actions = rememberActions()
    val (config, reloadConfig) = rememberLoadable { repository.serverConfig() }
    val (categories, reloadCategories) = rememberLoadable { repository.categories() }

    Column(Modifier.padding(top = 24.dp)) {
        (config as? Loadable.Ready)?.value?.let { c ->
            Section("Worth it", "Edit", onAction = {
                overlays.form(
                    "Server settings",
                    listOf(
                        FormField(
                            "break_even_cph", "Break-even per hour", FieldKind.Money, required = true,
                            hint = "A game or device is worth it at this cost per hour or less. Categories can override it.",
                        ),
                        FormField("bundle_split_mode", "Default bundle split", FieldKind.Choice, required = true, options = splitModes),
                        FormField("ggdeals_region", "gg.deals region", required = true),
                    ),
                    initial = mapOf(
                        "break_even_cph" to centsText(c.breakEvenCph),
                        "bundle_split_mode" to c.bundleSplitMode,
                        "ggdeals_region" to c.ggdealsRegion,
                    ),
                ) { repository.updateServerConfig(it); reloadConfig() }
            }) {
                EntryRow("Break-even", value = perHour(c.breakEvenCph))
                EntryRow("Default bundle split", value = splitModes.toMap()[c.bundleSplitMode])
            }
        }
        (categories as? Loadable.Ready)?.value?.let { list ->
            Section("Categories", "Add", onAction = { actions.run { editCategory(overlays, repository, null, reloadCategories) } }) {
                list.forEach { category ->
                    EntryRow(
                        category.name,
                        listOfNotNull(
                            categoryTypes.toMap()[category.type],
                            category.breakEvenCph?.let { "break-even ${perHour(it)}" },
                        ).joinToString(" · "),
                        onClick = { actions.run { editCategory(overlays, repository, category, reloadCategories) } },
                    )
                    HorizontalDivider()
                }
            }
        }
        Section("Data", "Open", onAction = openData) { Hint("Back up everything to a file, restore a backup, or import spreadsheets.") }
        Section("About", "Changelog", onAction = openChangelog) { Hint("What's new in each version.") }
        (config as? Loadable.Error)?.let { Hint("Server settings: ${it.message}") }
    }
}

private suspend fun editCategory(overlays: Overlays, repository: Repository, category: Category?, changed: () -> Unit) = overlays.form(
    if (category == null) "Add category" else "Edit category",
    listOf(
        FormField("name", "Name", required = true),
        FormField("type", "Type", FieldKind.Choice, required = true, options = categoryTypes),
        FormField("icon", "Icon in the web UI", FieldKind.Choice, options = categoryIcons),
        FormField(
            "default_device_id", "Default device", FieldKind.Id, options = repository.deviceOptions(),
            hint = "Linked to new games of this category.",
        ),
        FormField("break_even_cph", "Own break-even per hour", FieldKind.Money, hint = "Empty uses the server's setting."),
        FormField("sort_order", "Position", FieldKind.Int, required = true, hint = "Lower numbers come first."),
    ),
    initial = mapOf(
        "name" to (category?.name ?: ""),
        "type" to (category?.type ?: "platform"),
        "icon" to (category?.icon ?: "folder"),
        "default_device_id" to (category?.defaultDeviceId?.toString() ?: ""),
        "break_even_cph" to centsText(category?.breakEvenCph),
        "sort_order" to "${category?.sortOrder ?: 0}",
    ),
    delete = category?.let {
        Delete("Delete ${it.name}?", "Only empty categories can be deleted.") { repository.deleteCategory(it.id); changed() }
    },
) { repository.saveCategory(category?.id, it); changed() }
