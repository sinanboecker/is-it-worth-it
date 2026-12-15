package com.isitworthit.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private class Entry(val label: String, val route: String, val icon: ImageVector)

private val entries = listOf(
    Entry("Wishlist", "wishlist", Icons.Default.CardGiftcard),
    Entry("Favorites", "favorites", Icons.Default.Favorite),
    Entry("Backlog", "backlog", Icons.Default.Layers),
    Entry("Bundles", "bundles", Icons.Default.Inventory2),
    Entry("Hardware", "hardware", Icons.Default.SportsEsports),
    Entry("PC builds", "pc", Icons.Default.Computer),
    Entry("Camera", "camera", Icons.Default.PhotoCamera),
    Entry("Stats", "stats", Icons.Default.BarChart),
    Entry("Settings", "settings", Icons.Default.Settings),
)

/** The pages that have no tab of their own. */
@Composable
fun MoreScreen(padding: PaddingValues, open: (route: String) -> Unit) {
    Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("More", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(16.dp))
        entries.forEach { entry ->
            Row(
                Modifier.fillMaxWidth().clickable { open(entry.route) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(entry.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(entry.label, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
