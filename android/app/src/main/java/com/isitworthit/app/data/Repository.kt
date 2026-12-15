package com.isitworthit.app.data

import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException

data class Dashboard(
    val totals: Totals,
    val years: List<YearStats>,
    val categories: List<CategoryTotals>,
    val nowPlaying: NowPlaying,
    val almostWorthIt: List<ItemSummary>,
    val bestValue: List<ItemSummary>,
    val worstValue: List<ItemSummary>,
    val bestSales: List<ItemSummary>,
    val bundles: BundleTotals,
)

data class Stats(
    val years: List<YearStats>,
    /** Only without a category filter. */
    val categories: List<CategoryTotals>,
    val stores: List<StoreStats>,
    val formats: List<FormatStats>,
    val resale: List<ResaleStats>,
    val dlc: DlcStats,
    val ratings: RatingStats,
    val hardware: List<ItemSummary>,
)

class NoServerException : Exception("No server set. Add its address in Settings.")

class Repository(val preferences: AppPreferences, cacheDir: File) {
    private val cache = OfflineCache(File(cacheDir, "answers"))
    private val client = Api.client(cache)
    val offline: StateFlow<Boolean> = cache.offline
    private var cached: Pair<String, Api>? = null

    /** Counts changes made on top of a page, such as hours logged from the timer; open pages reload on each. */
    val changes = MutableStateFlow(0)

    private suspend fun api(): Api {
        val url = preferences.serverUrl.first() ?: throw NoServerException()
        cached?.let { (cachedUrl, api) -> if (cachedUrl == url) return api }
        return Api.create(url, client).also { cached = url to it }
    }

    suspend fun nowPlaying(upNext: UpNextOrder = UpNextOrder.Oldest) = api().nowPlaying(upNext.key)
    suspend fun played() = api().played()
    suspend fun games(
        q: String? = null,
        status: GameStatus? = null,
        sort: String = "name",
        category: Int? = null,
        year: Int? = null,
        favorite: Boolean = false,
    ): List<ItemSummary> = try {
        api().items(
            q = q?.ifBlank { null }, status = status?.key, sort = sort,
            category = category, year = year, favorite = true.takeIf { favorite },
        )
    } catch (e: OfflineException) {
        // not this search, but maybe the whole library has been loaded before
        filterGames(api().items(), q, status, sort, category, year, favorite)
    }

    /** Loads what the tabs show ahead, so they work offline without having been opened. */
    suspend fun loadForOffline() {
        val now = runCatching { nowPlaying(preferences.upNext.first()) }.getOrNull()
        listOf<suspend () -> Any>(
            { games() }, { journal() }, { gameBundles() }, { hardware() }, { hardwareStats() }, { stores() }, { years() }, { played() },
        ).forEach { runCatching { it() } }
        now?.playing?.forEach { runCatching { item(it.item.id) } }
    }
    suspend fun totals(category: Int?, year: Int?) = api().summary(category, year)

    /** The years games were bought in, newest first. */
    suspend fun years() = api().yearly().map { it.year }.sortedDescending()
    suspend fun item(id: Int) = api().item(id)
    suspend fun updateItem(id: Int, body: JsonObject) = api().updateItem(id, body)
    suspend fun setStatus(id: Int, status: GameStatus) = updateItem(id, buildJsonObject { put("status", status.key) })
    suspend fun setRating(id: Int, rating: Double?) = updateItem(id, buildJsonObject { put("rating", rating) })
    suspend fun setFavorite(id: Int, favorite: Boolean) = updateItem(id, buildJsonObject { put("favorite", favorite) })
    suspend fun deleteItem(id: Int) = api().deleteItem(id)
    suspend fun applyRawg(id: Int, rawgId: Int) = api().applyMetadata(id, ApplyMetadata(rawgId))
    suspend fun removeRawg(id: Int) = api().removeMetadata(id)
    suspend fun uploadImage(id: Int, image: ByteArray) =
        api().uploadImage(id, MultipartBody.Part.createFormData("file", "image", image.toRequestBody()))
    suspend fun removeImage(id: Int) = api().removeImage(id)
    suspend fun addHours(id: Int, body: HoursAdd) = api().addHours(id, body)
    suspend fun hardware() = api().hardware()
    suspend fun hardwareStats() = api().hardwareStats()
    suspend fun addCompletion(id: Int, body: JsonObject) = api().addCompletion(id, body)
    suspend fun updateCompletion(id: Int, completion: Int, body: JsonObject) = api().updateCompletion(id, completion, body)
    suspend fun deleteCompletion(id: Int, completion: Int) = api().deleteCompletion(id, completion)
    suspend fun addCopy(id: Int, body: JsonObject) = api().addCopy(id, body)
    suspend fun updateCopy(id: Int, copy: Int, body: JsonObject) = api().updateCopy(id, copy, body)
    suspend fun deleteCopy(id: Int, copy: Int) = api().deleteCopy(id, copy)
    suspend fun dlcSuggestions(id: Int) = api().dlcSuggestions(id)
    suspend fun addDlc(id: Int, body: JsonObject) = api().addDlc(id, body)
    suspend fun updateDlc(id: Int, dlc: Int, body: JsonObject) = api().updateDlc(id, dlc, body)
    suspend fun deleteDlc(id: Int, dlc: Int) = api().deleteDlc(id, dlc)
    suspend fun setPlayLinks(id: Int, links: List<JsonObject>) = api().setPlayLinks(id, JsonArray(links))
    suspend fun updateSession(id: Int, body: JsonObject) = api().updateSession(id, body)
    suspend fun deleteSession(id: Int) = api().deleteSession(id)
    suspend fun previewSplit(total: Int, mode: String, references: List<Int?>, manual: List<Int?>) = api().previewSplit(
        buildJsonObject {
            put("total_price_cents", total)
            put("split_mode", mode)
            put("reference_prices", JsonArray(references.map { JsonPrimitive(it) }))
            put("manual_shares", JsonArray(manual.map { JsonPrimitive(it) }))
            put("count", references.size)
        },
    ).sharesCents
    suspend fun pcBuilds() = api().pcBuilds()
    suspend fun pcParts() = api().pcParts()
    suspend fun pcPurchases() = api().pcPurchases()
    suspend fun pcSale(id: Int) = api().pcSale(id)
    suspend fun savePcBuild(id: Int?, body: JsonObject) = if (id == null) api().addPcBuild(body) else api().updatePcBuild(id, body)
    suspend fun deletePcBuild(id: Int) = api().deletePcBuild(id)
    suspend fun savePcPart(id: Int?, body: JsonObject) = if (id == null) api().addPcPart(body) else api().updatePcPart(id, body)
    suspend fun deletePcPart(id: Int) = api().deletePcPart(id)
    suspend fun savePcPurchase(id: Int?, body: JsonObject) = if (id == null) api().addPcPurchase(body) else api().updatePcPurchase(id, body)
    suspend fun deletePcPurchase(id: Int) = api().deletePcPurchase(id)
    suspend fun savePcSale(id: Int?, body: JsonObject) = if (id == null) api().addPcSale(body) else api().updatePcSale(id, body)
    suspend fun deletePcSale(id: Int) = api().deletePcSale(id)
    suspend fun cameraGear() = api().cameraGear()
    suspend fun saveCameraGear(id: Int?, body: JsonObject) = if (id == null) api().addCameraGear(body) else api().updateCameraGear(id, body)
    suspend fun deleteCameraGear(id: Int) = api().deleteCameraGear(id)
    /** Writes a backup of everything to [out]: JSON, or a ZIP with the images. */
    suspend fun export(images: Boolean, out: OutputStream) = withContext(Dispatchers.IO) {
        api().export(images).use { it.byteStream().copyTo(out) }
    }
    suspend fun importJson(file: RequestBody, replace: Boolean) = api().importJson(if (replace) "replace" else "empty", filePart(file))
        .also { categories() }
    suspend fun importFile(path: String, file: RequestBody, options: Map<String, String> = emptyMap()) =
        api().importFile(path, options.map { (key, value) -> MultipartBody.Part.createFormData(key, value) } + filePart(file))
    suspend fun importRows(path: String, rows: JsonElement) = api().importRows(path, JsonObject(mapOf("rows" to rows)))
    private fun filePart(file: RequestBody) = MultipartBody.Part.createFormData("file", "import", file)
    suspend fun journal() = api().journal()
    suspend fun gameBundles() = api().bundles().filter { it.isGameBundle }
    suspend fun bundle(id: Int) = api().bundle(id)
    suspend fun saveBundle(id: Int?, body: JsonObject) = if (id == null) api().addBundle(body) else api().updateBundle(id, body)
    suspend fun deleteBundle(id: Int) = api().deleteBundle(id)

    /** All games and devices. */
    suspend fun everything() = api().items(kind = null)

    /** The categories as last loaded, for showing their names anywhere in the app. */
    val knownCategories = MutableStateFlow<List<Category>>(emptyList())
    suspend fun categories() = api().categories().also { knownCategories.value = it }

    suspend fun saveCategory(id: Int?, body: JsonObject) {
        if (id == null) api().addCategory(body) else api().updateCategory(id, body)
        categories()
    }
    suspend fun deleteCategory(id: Int) {
        api().deleteCategory(id)
        categories()
    }
    suspend fun serverConfig() = api().settings()
    suspend fun updateServerConfig(body: JsonObject) = api().updateSettings(body)
    suspend fun stores() = api().stores()
    suspend fun rawgEnabled() = api().metadataStatus().rawg
    suspend fun searchRawg(q: String) = api().searchMetadata(q)

    /**
     * Creates the game, then loads its RAWG info if one was picked. A failed RAWG load doesn't undo the game;
     * the second value is the error message then.
     */
    suspend fun addGame(body: ItemCreate, rawgId: Int?): Pair<Item, String?> {
        val api = api()
        val item = api.createItem(body)
        if (rawgId == null) return item to null
        return try {
            api.applyMetadata(item.id, ApplyMetadata(rawgId)) to null
        } catch (e: Exception) {
            item to "Added, but loading the RAWG info failed: ${errorMessage(e)}"
        }
    }

    /** Everything the dashboard shows, loaded in parallel. */
    suspend fun dashboard(): Dashboard = coroutineScope {
        val api = api()
        val summary = async { api.summary() }
        val yearly = async { api.yearly() }
        val categories = async { api.categoryTotals() }
        val nowPlaying = async { api.nowPlaying() }
        val almost = async { api.top("hours_to_break_even", "asc") }
        val best = async { api.top("cost_per_hour", "asc") }
        val worst = async { api.top("cost_per_hour", "desc") }
        val sales = async { api.top("gain", "desc") }
        val bundles = async { api.bundles().filter { it.isGameBundle } }
        Dashboard(
            summary.await(), yearly.await(), categories.await(), nowPlaying.await(),
            almost.await(), best.await(), worst.await(), sales.await(), BundleTotals.of(bundles.await()),
        )
    }

    suspend fun playedDays(year: Int) = api().playedDays(year)

    /** Everything on the stats page but the hours per day, for all games or one category. */
    suspend fun stats(category: Int?): Stats = coroutineScope {
        val api = api()
        val yearly = async { api.yearly(category) }
        val categories = async { if (category == null) api.categoryTotals() else emptyList() }
        val stores = async { api.storeStats(category) }
        val formats = async { api.formatStats(category) }
        val resale = async { api.resaleStats(category) }
        val dlc = async { api.dlcStats(category) }
        val ratings = async { api.ratingStats(category) }
        val hardware = async { api.hardwareStats(category) }
        Stats(
            yearly.await(), categories.await(), stores.await(), formats.await(),
            resale.await(), dlc.await(), ratings.await(), hardware.await(),
        )
    }

    /** Checks [url] without saving it; returns null on success or an error message. */
    suspend fun testConnection(url: String): String? = try {
        Api.create(normalizeServerUrl(url), Api.client()).health()
        null
    } catch (e: Exception) {
        errorMessage(e)
    }
}

/** A short, human-readable message for a failed request, using the server's `detail` when it sent one. */
fun errorMessage(e: Throwable): String = when (e) {
    is HttpException -> serverDetail(e) ?: "Server error ${e.code()}"
    is NoServerException -> e.message!!
    is IllegalArgumentException -> "That doesn't look like a server address."
    is OfflineException -> e.message!!
    is IOException -> "Can't reach the server (${e.message ?: e.javaClass.simpleName})."
    else -> e.message ?: e.javaClass.simpleName
}

private fun serverDetail(e: HttpException): String? = try {
    val body = e.response()?.errorBody()?.string() ?: return null
    when (val detail = Api.json.parseToJsonElement(body).jsonObject["detail"]) {
        is JsonPrimitive -> detail.content
        null -> null
        // FastAPI validation errors: a list of {loc, msg, ...}, where loc ends with the field name
        else -> detail.jsonArray.joinToString("; ") { error ->
            val field = error.jsonObject["loc"]?.jsonArray?.lastOrNull()?.jsonPrimitive?.content
            val message = error.jsonObject["msg"]?.jsonPrimitive?.content ?: ""
            if (field != null) "$field: $message" else message
        }
    }
} catch (_: Exception) {
    null
}
