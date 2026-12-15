package com.isitworthit.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Subsets of the server's OpenAPI schemas (frontend/openapi.json). Field names are mapped from
// snake_case by the Json naming strategy in Api.kt; unknown fields are ignored.

@Serializable
enum class GameStatus(val label: String, val key: String) {
    @SerialName("wishlist") Wishlist("Wishlist", "wishlist"),
    @SerialName("backlog") Backlog("Backlog", "backlog"),
    @SerialName("playing") Playing("Playing", "playing"),
    @SerialName("on_hold") OnHold("On hold", "on_hold"),
    @SerialName("played") Played("Played", "played"),
    @SerialName("finished") Finished("Finished", "finished"),
    @SerialName("abandoned") Abandoned("Abandoned", "abandoned"),
    @SerialName("endless") Endless("Endless", "endless"),
    @SerialName("not_redeemed") NotRedeemed("Not redeemed", "not_redeemed"),
}

@Serializable
data class ValueRead(
    val hours: Double = 0.0,
    val netCostCents: Int = 0,
    val costPerHourCents: Int? = null,
    val worthIt: Boolean = false,
    val hoursToBreakEven: Double = 0.0,
    val thresholdCph: Int = 0,
    val dlcCostCents: Int = 0,
    val totalPaidCents: Int = 0,
    val timesFinished: Int = 0,
    val lastFinishedOn: String? = null,
    val gamesPlayedOn: Int = 0,
    val emulatedGames: Int = 0,
)

@Serializable
data class CopiesSummary(
    val copiesCount: Int = 0,
    val ownedCopies: Int = 0,
    val soldCopies: Int = 0,
    val owned: Boolean = false,
    val sold: Boolean = false,
    val firstBoughtOn: String? = null,
    val stores: List<String> = emptyList(),
    val formats: List<String> = emptyList(),
)

@Serializable
data class PlayLink(
    val hardwareId: Int,
    val hardwareName: String,
    val emulated: Boolean = false,
    val hours: Double = 0.0,
    val lastPlayedAt: String? = null,
)

@Serializable
data class ItemSummary(
    val id: Int,
    val categoryId: Int,
    val kind: String,
    val name: String,
    val status: GameStatus? = null,
    val rating: Double? = null,
    val favorite: Boolean = false,
    val startedOn: String? = null,
    val lastPlayedOn: String? = null,
    val coverPath: String? = null,
    val imagePath: String? = null,
    val releaseDate: String? = null,
    val targetPriceCents: Int? = null,
    val rawgId: Int? = null,
    val titleKey: String? = null,
    val rawgTitleKey: String? = null,
    val copiesSummary: CopiesSummary = CopiesSummary(),
    val devices: List<PlayLink> = emptyList(),
    val value: ValueRead? = null,
) {
    val image get() = imagePath ?: coverPath
}

@Serializable
data class Item(
    val id: Int,
    val categoryId: Int,
    val kind: String,
    val name: String,
    val status: GameStatus? = null,
    val rating: Double? = null,
    val favorite: Boolean = false,
    val startedOn: String? = null,
    val lastPlayedOn: String? = null,
    val coverPath: String? = null,
    val imagePath: String? = null,
    val releaseDate: String? = null,
    val copiesSummary: CopiesSummary = CopiesSummary(),
    val devices: List<PlayLink> = emptyList(),
    val value: ValueRead? = null,
    val notes: String? = null,
    val summary: String? = null,
    val genres: String? = null,
    val developer: String? = null,
    val targetPriceCents: Int? = null,
    val rawgId: Int? = null,
    val rawgSlug: String? = null,
    val steamAppId: Int? = null,
    val ggdealsSlug: String? = null,
    val copies: List<Copy> = emptyList(),
    val completions: List<Completion> = emptyList(),
    val dlcs: List<Dlc> = emptyList(),
    val sessions: List<PlaySession> = emptyList(),
    /** For a device: the games played on it, with the game in place of the device. */
    val playedGames: List<PlayLink> = emptyList(),
    val unloggedHours: Double = 0.0,
    val worthItSince: String? = null,
    val otherPlatforms: List<OtherPlatform> = emptyList(),
    val allPlatforms: AllPlatforms? = null,
) {
    val image get() = imagePath ?: coverPath
}

@Serializable
data class Category(
    val id: Int,
    val name: String,
    val type: String = "platform",
    val defaultDeviceId: Int? = null,
    /** Cents per hour from which something is worth it; null uses the server's setting. */
    val breakEvenCph: Int? = null,
    val sortOrder: Int = 0,
    val icon: String? = null,
)

@Serializable
data class BreakEven(val hours: Double, val targetHours: Double, val hoursLeft: Double, val progress: Double)

@Serializable
data class NowPlayingCard(val item: ItemSummary, val daysSinceStart: Int? = null, val breakEven: BreakEven? = null)

@Serializable
data class NowPlaying(
    val playing: List<NowPlayingCard> = emptyList(),
    val onHold: List<NowPlayingCard> = emptyList(),
    val upNext: List<ItemSummary> = emptyList(),
)

@Serializable
data class HoursAdd(val hours: Double, val hardwareId: Int? = null, val playedOn: String? = null, val logSession: Boolean = true)

@Serializable
data class HoursResult(val item: Item, val suggestedStatus: GameStatus? = null)

@Serializable
data class Totals(
    val totalCostCents: Int = 0,
    val gamesCostCents: Int = 0,
    val dlcCostCents: Int = 0,
    val hardwareCostCents: Int = 0,
    val hours: Double = 0.0,
    val allInCostPerHourCents: Int? = null,
    val gamesCostPerHourCents: Int? = null,
    val statusCounts: Map<String, Int> = emptyMap(),
    val gamesCount: Int = 0,
    val hardwareCount: Int = 0,
    val worthItRate: Double? = null,
    val backlogValueCents: Int = 0,
)

@Serializable
data class YearStats(
    val year: Int,
    val spentCents: Int = 0,
    val gamesBought: Int = 0,
    val hours: Double = 0.0,
    val costPerHourCents: Int? = null,
    val gamesFinished: Int = 0,
    val dlcSpentCents: Int = 0,
    val averageRating: Double? = null,
    val worthItRate: Double? = null,
    val abandonedCount: Int = 0,
    val abandonedCostCents: Int = 0,
    /** From play sessions in that year. */
    val hoursPlayed: Double = 0.0,
)

@Serializable
data class CategoryTotals(val categoryId: Int, val name: String, val totals: Totals)

@Serializable
data class JournalEntry(
    val completionId: Int,
    val itemId: Int,
    val name: String,
    val coverPath: String? = null,
    val finishedOn: String? = null,
    val hardwareName: String? = null,
    val emulated: Boolean = false,
    val hours: Double = 0.0,
    val rating: Double? = null,
    val replay: Boolean = false,
    val costPerHourCents: Int? = null,
    val worthIt: Boolean? = null,
)

@Serializable
data class JournalMonth(val month: Int, val entries: List<JournalEntry> = emptyList())

@Serializable
data class JournalYear(
    val year: Int,
    val finishedCount: Int = 0,
    val totalHours: Double = 0.0,
    val averageRating: Double? = null,
    val mostUsedDevice: String? = null,
    val months: List<JournalMonth> = emptyList(),
)

@Serializable
data class Journal(val years: List<JournalYear> = emptyList(), val unknownDate: List<JournalEntry> = emptyList())

@Serializable
data class CopyCreate(
    val buyPriceCents: Int,
    val buyDate: String? = null,
    val store: String? = null,
    val format: String = "digital",
    val condition: String? = null,
)

@Serializable
data class ItemCreate(
    val categoryId: Int,
    val name: String,
    val kind: String = "game",
    val status: GameStatus? = null,
    val targetPriceCents: Int? = null,
    val firstCopy: CopyCreate? = null,
)

/** A RAWG search result: picking one loads the game's info and cover. */
@Serializable
data class RawgCandidate(
    val rawgId: Int,
    val name: String,
    val released: String? = null,
    val platforms: List<String> = emptyList(),
    val imageUrl: String? = null,
)

@Serializable
data class MetadataStatus(val rawg: Boolean = false)

@Serializable
data class ApplyMetadata(val rawgId: Int, val rename: Boolean = false)

@Serializable
data class BundleCopy(
    val copyId: Int,
    val itemId: Int,
    val itemName: String,
    val kind: String,
    /** What it costs alone, for a proportional split. */
    val referencePriceCents: Int? = null,
    val buyPriceCents: Int = 0,
    val sellPriceCents: Int? = null,
    val sellDate: String? = null,
    val status: GameStatus? = null,
    val coverPath: String? = null,
    val imagePath: String? = null,
    /** The whole game or device, not only this copy. */
    val value: ValueRead? = null,
) {
    val image get() = imagePath ?: coverPath
}

@Serializable
data class Bundle(
    val id: Int,
    val name: String,
    val buyDate: String,
    val totalPriceCents: Int = 0,
    val url: String? = null,
    val otherSalesCents: Int = 0,
    val store: String? = null,
    val notes: String? = null,
    val splitMode: String = "equal",
    val soldAsBundle: Boolean = false,
    val sellDate: String? = null,
    val sellTotalCents: Int? = null,
    val copies: List<BundleCopy> = emptyList(),
    /** What the bundle's copies and untracked parts were sold for so far. */
    val soldCents: Int = 0,
    /** The bundle as one purchase; hours are those of its games. */
    val value: ValueRead = ValueRead(),
) {
    /** Only games, no hardware (a console bundle is not one); the bundles page lists only these, like the web UI. */
    val isGameBundle get() = copies.all { it.kind == "game" }
}

/** Totals over several bundles, as on the web bundles page (frontend/src/lib/bundles.ts). */
data class BundleTotals(val count: Int, val spentCents: Int, val earnedCents: Int, val hours: Double) {
    val costCents get() = spentCents - earnedCents
    val costPerHourCents get() = if (hours > 0) Math.round(costCents / hours).toInt() else null

    companion object {
        fun of(bundles: List<Bundle>): BundleTotals {
            // a game in two bundles counts its hours once
            val gameHours = bundles.flatMap { it.copies }.filter { it.kind == "game" }
                .associate { it.itemId to (it.value?.hours ?: 0.0) }
            return BundleTotals(
                count = bundles.size,
                spentCents = bundles.sumOf { it.totalPriceCents },
                earnedCents = bundles.sumOf { it.soldCents },
                hours = Math.round(gameHours.values.sum() * 100) / 100.0,
            )
        }
    }
}

@Serializable
data class Copy(
    val id: Int,
    val buyDate: String? = null,
    val buyPriceCents: Int = 0,
    val store: String? = null,
    val format: String = "digital",
    val condition: String? = null,
    val sellPriceCents: Int? = null,
    val sellDate: String? = null,
    val note: String? = null,
    val won: Boolean = false,
    val traded: Boolean = false,
    val backup: Boolean = false,
    val loaned: Boolean = false,
    val bundleId: Int? = null,
    val isSold: Boolean = false,
    val daysOwned: Int? = null,
)

/** One time a game was finished. */
@Serializable
data class Completion(
    val id: Int,
    val finishedOn: String? = null,
    val startedOn: String? = null,
    val hardwareId: Int? = null,
    val hardwareName: String? = null,
    val review: String? = null,
)

@Serializable
data class Dlc(
    val id: Int,
    val name: String,
    val buyDate: String? = null,
    val store: String? = null,
    val priceCents: Int = 0,
    /** Came with the game: free and without a buy date of its own. */
    val included: Boolean = false,
    val finished: Boolean = false,
    val finishedOn: String? = null,
)

/** A DLC of the game found on Steam or RAWG. */
@Serializable
data class DlcSuggestion(
    val name: String,
    val source: String,
    val steamAppId: Int? = null,
    val rawgId: Int? = null,
    val priceCents: Int? = null,
    val currency: String? = null,
    val owned: Boolean = false,
)

/** Hours played on one day; they are part of the device's total. */
@Serializable
data class PlaySession(val id: Int, val playedOn: String, val hardwareId: Int, val hardwareName: String, val hours: Double)

/** The same game in another category. */
@Serializable
data class OtherPlatform(val id: Int, val categoryId: Int, val categoryName: String, val status: GameStatus? = null, val hours: Double = 0.0)

/** What a game cost and gave on all its platforms together. */
@Serializable
data class AllPlatforms(
    val entries: Int,
    val totalPaidCents: Int,
    val netCostCents: Int,
    val hours: Double,
    val costPerHourCents: Int? = null,
    val worthIt: Boolean,
    val hoursToBreakEven: Double,
    val timesFinished: Int,
)

/** How the games of "Up next" are picked from the backlog. */
enum class UpNextOrder(val label: String, val key: String) {
    Oldest("Oldest in backlog", "oldest"),
    Newest("Newest bought", "newest"),
    Expensive("Most expensive", "expensive"),
    Cheapest("Cheapest", "cheapest"),
    NewRelease("Newest release", "new_release"),
    OldRelease("Oldest release", "old_release"),
    Started("Already started", "started"),
    Random("Random", "random"),
}

/** Hours from play sessions in the current week, month and year. */
@Serializable
data class Played(val weekHours: Double, val monthHours: Double, val yearHours: Double, val anySessions: Boolean)

// --- the stats page

@Serializable
data class PlayedDay(val day: String, val hours: Double)

@Serializable
data class StoreStats(val store: String, val spentCents: Int, val copies: Int, val dlcs: Int)

@Serializable
data class FormatStats(
    val format: String,
    val copies: Int,
    val share: Double,
    val spentCents: Int,
    val receivedCents: Int,
    val averageNetCostCents: Int? = null,
)

@Serializable
data class ResaleStats(
    val group: String,
    val soldCopies: Int,
    val boughtCents: Int,
    val receivedCents: Int,
    val resaleRate: Double? = null,
)

@Serializable
data class DlcGame(val itemId: Int, val name: String, val dlcCount: Int, val dlcCostCents: Int)

@Serializable
data class DlcStats(val totalCents: Int = 0, val count: Int = 0, val topGames: List<DlcGame> = emptyList())

@Serializable
data class ValueFun(val itemId: Int, val name: String, val rating: Double, val costPerHourCents: Int, val hours: Double)

@Serializable
data class RatingStats(
    /** Games per rating, by the rating as text ("0.5" to "5.0"). */
    val distribution: Map<String, Int> = emptyMap(),
    val ratedGames: Int = 0,
    val averageRating: Double? = null,
    val valueVsFun: List<ValueFun> = emptyList(),
)

// --- PC builds and parts

@Serializable
data class PcPart(
    val id: Int,
    val name: String,
    val category: String,
    val buildId: Int? = null,
    val buildName: String? = null,
    val buyDate: String,
    val usedUntil: String? = null,
    val buyPriceCents: Int = 0,
    val sellPriceCents: Int? = null,
    val notes: String? = null,
    val purchaseId: Int? = null,
    val purchaseName: String? = null,
    /** What it's worth alone, for a purchase split by value. */
    val valueCents: Int? = null,
    val saleId: Int? = null,
    val saleName: String? = null,
    val inUse: Boolean = false,
    val usedDays: Int = 0,
    val costPerDayCents: Int? = null,
)

@Serializable
data class PcBuild(
    val id: Int,
    val name: String,
    val hardwareId: Int? = null,
    val hardwareName: String? = null,
    val notes: String? = null,
    val parts: List<PcPart> = emptyList(),
    val buyPriceCents: Int = 0,
    val firstBoughtOn: String? = null,
    val usedUntil: String? = null,
    val inUse: Boolean = false,
    val hours: Double? = null,
    val costPerHourCents: Int? = null,
)

/** Parts bought together, with one price split between them. */
@Serializable
data class PcPurchase(
    val id: Int,
    val name: String,
    val buyDate: String,
    val totalPriceCents: Int = 0,
    val store: String? = null,
    val splitMode: String = "equal",
    val notes: String? = null,
    val parts: List<PcPart> = emptyList(),
    val soldParts: Int = 0,
    val soldCents: Int = 0,
    val leftCents: Int = 0,
)

/** Parts sold together, with one price split between them. */
@Serializable
data class PcSale(
    val id: Int,
    val name: String? = null,
    val sellDate: String,
    val totalPriceCents: Int = 0,
    val splitMode: String = "proportional",
    val notes: String? = null,
    val parts: List<PcPart> = emptyList(),
)

@Serializable
data class SplitPreview(val sharesCents: List<Int>)

@Serializable
data class CameraGear(
    val id: Int,
    val name: String,
    val category: String,
    val manufacturer: String? = null,
    val buyDate: String? = null,
    val buyPriceCents: Int = 0,
    val sellDate: String? = null,
    val sellPriceCents: Int? = null,
    val notes: String? = null,
    val sold: Boolean = false,
    val netCostCents: Int = 0,
)

/** The settings kept on the server, for the web UI and the app alike. */
@Serializable
data class ServerConfig(val breakEvenCph: Int = 300, val bundleSplitMode: String = "proportional", val ggdealsRegion: String = "de")
