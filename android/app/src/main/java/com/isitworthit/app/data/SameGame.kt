package com.isitworthit.app.data

// The same game on several platforms is a separate entry per platform. These put such entries together, with the same
// rules as the web UI (frontend/src/lib/titles.ts).

/**
 * Groups entries that have a name in common ([ItemSummary.titleKey] or RAWG's name) or the same RAWG game. Hardware is
 * never grouped. Groups keep the order of their first entry.
 */
fun groupSameGames(items: List<ItemSummary>): List<List<ItemSummary>> {
    val groups = mutableListOf<MutableList<ItemSummary>>()
    val byKey = mutableMapOf<String, MutableList<ItemSummary>>()
    for (item in items) {
        val keys = if (item.kind != "game") emptyList() else listOfNotNull(
            item.titleKey?.let { "name:$it" },
            item.rawgTitleKey?.let { "name:$it" },
            item.rawgId?.let { "rawg:$it" },
        )
        // an entry can link two groups: one by name, one by RAWG game
        val found = mutableListOf<MutableList<ItemSummary>>()
        keys.mapNotNull { byKey[it] }.forEach { group -> if (found.none { it === group }) found.add(group) }
        val group = found.firstOrNull() ?: mutableListOf<ItemSummary>().also { groups.add(it) }
        found.drop(1).forEach { other ->
            group.addAll(other)
            groups.removeAll { it === other }
            byKey.entries.filter { it.value === other }.forEach { it.setValue(group) }
        }
        group.add(item)
        keys.forEach { byKey[it] = group }
    }
    return groups
}

/** The entry that stands for a group: the most played one, else the most recently bought, else the first. */
fun mainEntry(group: List<ItemSummary>): ItemSummary = group.reduce { best, item ->
    val byHours = compareValues(item.value?.hours ?: 0.0, best.value?.hours ?: 0.0)
    val byDate = compareValues(item.copiesSummary.firstBoughtOn ?: "", best.copiesSummary.firstBoughtOn ?: "")
    if (byHours > 0 || (byHours == 0 && byDate > 0)) item else best
}

/** A group as one entry: the main entry with the cost, hours and finishes of all platforms added up. */
fun combineGroup(group: List<ItemSummary>): ItemSummary {
    val main = mainEntry(group)
    val value = main.value
    val values = group.mapNotNull { it.value }
    if (value == null || values.size < 2) return main
    val hours = Math.round(values.sumOf { it.hours } * 100) / 100.0
    val netCost = values.sumOf { it.netCostCents }
    return main.copy(
        value = value.copy(
            hours = hours,
            netCostCents = netCost,
            dlcCostCents = values.sumOf { it.dlcCostCents },
            totalPaidCents = values.sumOf { it.totalPaidCents },
            timesFinished = values.sumOf { it.timesFinished },
            lastFinishedOn = values.mapNotNull { it.lastFinishedOn }.maxOrNull(),
            costPerHourCents = if (hours > 0) Math.round(netCost / hours).toInt() else null,
            worthIt = netCost <= 0 || (hours > 0 && netCost <= value.thresholdCph * hours),
            hoursToBreakEven = if (netCost <= 0 || value.thresholdCph <= 0) 0.0
            else Math.round(maxOf(0.0, netCost.toDouble() / value.thresholdCph - hours) * 10) / 10.0,
        ),
    )
}

/** What `GET /items` does with these filters, for searching the saved library while offline. */
fun filterGames(
    games: List<ItemSummary>, q: String?, status: GameStatus?, sort: String, category: Int?, year: Int?, favorite: Boolean,
): List<ItemSummary> {
    val found = games.filter { game ->
        (q.isNullOrBlank() || game.name.contains(q.trim(), ignoreCase = true)) &&
            (status == null || game.status == status) &&
            (category == null || game.categoryId == category) &&
            (year == null || game.copiesSummary.firstBoughtOn?.startsWith("$year") == true) &&
            (!favorite || game.favorite)
    }
    val key: (ItemSummary) -> Comparable<*>? = when (sort.removePrefix("-")) {
        "last_played" -> { game -> game.lastPlayedOn }
        "hours" -> { game -> game.value?.hours }
        "cost_per_hour" -> { game -> game.value?.costPerHourCents }
        "rating" -> { game -> game.rating }
        "first_bought" -> { game -> game.copiesSummary.firstBoughtOn }
        else -> return found.sortedBy { it.name.lowercase() }
    }
    // games without a value come last in both directions
    val (with, without) = found.partition { key(it) != null }
    val sorted = with.sortedWith { a, b -> compareValues(key(a) as Comparable<Any>?, key(b) as Comparable<Any>?) }
    return (if (sort.startsWith("-")) sorted.reversed() else sorted) + without
}
