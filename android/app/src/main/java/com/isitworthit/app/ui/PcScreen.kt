package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.PcBuild
import com.isitworthit.app.data.PcPart
import com.isitworthit.app.data.PcPurchase
import com.isitworthit.app.data.Repository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** In the order the parts of a build are listed. */
val pcPartCategories = listOf(
    "cpu" to "CPU", "gpu" to "GPU", "mainboard" to "Mainboard", "memory" to "Memory", "storage" to "Storage",
    "power_supply" to "Power supply", "cooling" to "Cooling", "case" to "Case", "other" to "Other",
)

private fun byCategory(parts: List<PcPart>) =
    parts.sortedWith(compareBy({ part -> pcPartCategories.indexOfFirst { it.first == part.category } }, { it.buyDate }))

/** What the page shows; the forms need the builds too. */
class PcData(val builds: List<PcBuild>, val purchases: List<PcPurchase>, val parts: List<PcPart>)

@Composable
fun PcScreen(repository: Repository, onBack: () -> Unit, openGame: (Int) -> Unit) {
    val (state, reload) = rememberLoadable {
        coroutineScope {
            val builds = async { repository.pcBuilds() }
            val purchases = async { repository.pcPurchases() }
            val parts = async { repository.pcParts() }
            PcData(builds.await(), purchases.await(), parts.await())
        }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val forms = PcForms(repository, LocalOverlays.current, rememberActions(), reload)
    val data = (state as? Loadable.Ready)?.value

    Page("PC builds", onBack, floatingActionButton = {
        if (data != null) {
            when (tab) {
                0 -> AddButton("New build") { forms.build(null) }
                1 -> AddButton("Add purchase") { forms.purchase(null, data.builds) }
                else -> AddButton("Add part") { forms.part(null, data.builds) }
            }
        }
    }) {
        Column {
            TabRow(tab) {
                listOf("Builds", "Purchases", "All parts").forEachIndexed { index, title ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                }
            }
            LoadableContent(state, onRetry = reload) { pc ->
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (tab) {
                        0 -> {
                            val loose = pc.parts.filter { it.buildId == null }
                            if (pc.builds.isEmpty()) item { Text("No PC builds yet.") }
                            items(pc.builds, key = { it.id }) { BuildCard(it, pc, forms, openGame) }
                            if (loose.isNotEmpty()) {
                                item { TitledCard("Not in a build") { byCategory(loose).forEach { PartRow(it) { forms.part(it, pc.builds) } } } }
                            }
                        }
                        1 -> {
                            if (pc.purchases.isEmpty()) item { Text("Parts bought together, e.g. a whole PC, share one price here.") }
                            items(pc.purchases, key = { it.id }) { PurchaseCard(it, pc, forms) }
                        }
                        else -> {
                            val unsold = pc.parts.filter { it.saleId == null && it.sellPriceCents == null }
                            if (pc.parts.isEmpty()) item { Text("No parts yet.") }
                            if (unsold.isNotEmpty()) {
                                item { OutlinedButton(onClick = { forms.sell(byCategory(unsold)) }) { Text("Sell parts together") } }
                            }
                            items(byCategory(pc.parts), key = { it.id }) { part ->
                                PartRow(part, showBuild = true) { forms.part(part, pc.builds) }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildCard(build: PcBuild, pc: PcData, forms: PcForms, openGame: (Int) -> Unit) = TitledCard(build.name) {
    Hint(
        listOfNotNull(
            build.firstBoughtOn?.let { "since ${date(it)}" },
            if (build.parts.isEmpty()) null else if (build.inUse) "in use" else "used until ${date(build.usedUntil)}",
            "${build.parts.size} part${if (build.parts.size == 1) "" else "s"}",
            build.notes,
        ).joinToString(" · "),
    )
    if (build.parts.isNotEmpty()) {
        Figures(
            *listOfNotNull(
                "Bought for" to money(build.buyPriceCents),
                build.hours?.let { "Game hours" to hours(it) },
                build.costPerHourCents?.let { "Per hour" to perHour(it) },
            ).toTypedArray(),
        )
    }
    byCategory(build.parts).forEach { PartRow(it) { forms.part(it, pc.builds) } }
    Row {
        TextButton(onClick = { forms.part(null, pc.builds, build.id) }) { Text("Add part") }
        TextButton(onClick = { forms.build(build) }) { Text("Edit") }
        build.hardwareId?.let { id -> TextButton(onClick = { openGame(id) }) { Text(build.hardwareName ?: "Device") } }
    }
}

@Composable
private fun PurchaseCard(purchase: PcPurchase, pc: PcData, forms: PcForms) = TitledCard(purchase.name) {
    Hint(
        listOfNotNull(
            "bought ${date(purchase.buyDate)}", purchase.store,
            "${purchase.soldParts} of ${purchase.parts.size} parts sold", purchase.notes,
        ).joinToString(" · "),
    )
    val profit = purchase.leftCents < 0
    Figures(
        "Price" to money(purchase.totalPriceCents),
        "Sold so far" to if (purchase.soldCents > 0) money(purchase.soldCents) else "–",
        (if (profit) "Profit" else "What's left") to money(if (profit) -purchase.leftCents else purchase.leftCents),
    )
    byCategory(purchase.parts).forEach { PartRow(it, showBuild = true) { forms.part(it, pc.builds) } }
    TextButton(onClick = { forms.purchase(purchase, pc.builds) }) { Text("Edit") }
}

@Composable
private fun PartRow(part: PcPart, showBuild: Boolean = false, onClick: () -> Unit) = EntryRow(
    title = part.name,
    detail = listOfNotNull(
        pcPartCategories.toMap()[part.category],
        part.buildName.takeIf { showBuild },
        if (part.inUse) "in use" else part.usedUntil?.let { "until ${date(it)}" },
        "${part.usedDays} days",
        part.costPerDayCents?.let { "${money(it)} a day" },
        part.sellPriceCents?.let { "sold for ${money(it)}" },
    ).joinToString(" · "),
    value = money(part.buyPriceCents),
    faded = part.sellPriceCents != null,
    onClick = onClick,
)
