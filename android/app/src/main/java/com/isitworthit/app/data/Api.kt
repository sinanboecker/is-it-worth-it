package com.isitworthit.app.data

import java.util.concurrent.TimeUnit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url

interface Api {
    @GET("health")
    suspend fun health(): JsonObject

    @GET("now-playing")
    suspend fun nowPlaying(@Query("up_next") upNext: String? = null): NowPlaying

    @GET("stats/played")
    suspend fun played(): Played

    @GET("categories")
    suspend fun categories(): List<Category>

    @GET("items")
    suspend fun items(
        @Query("kind") kind: String? = "game",
        @Query("q") q: String? = null,
        @Query("status") status: String? = null,
        @Query("sort") sort: String = "name",
        @Query("category") category: Int? = null,
        @Query("year") year: Int? = null,
        @Query("favorite") favorite: Boolean? = null,
    ): List<ItemSummary>

    @GET("items/{id}")
    suspend fun item(@Path("id") id: Int): Item

    @PATCH("items/{id}")
    suspend fun updateItem(@Path("id") id: Int, @Body body: JsonObject): Item

    @DELETE("items/{id}")
    suspend fun deleteItem(@Path("id") id: Int)

    @DELETE("items/{id}/metadata")
    suspend fun removeMetadata(@Path("id") id: Int): Item

    @Multipart
    @POST("items/{id}/image")
    suspend fun uploadImage(@Path("id") id: Int, @Part file: MultipartBody.Part): Item

    @DELETE("items/{id}/image")
    suspend fun removeImage(@Path("id") id: Int): Item

    @POST("items/{id}/hours")
    suspend fun addHours(@Path("id") id: Int, @Body body: HoursAdd): HoursResult

    @GET("hardware")
    suspend fun hardware(): List<ItemSummary>

    @GET("stats/summary")
    suspend fun summary(@Query("category") category: Int? = null, @Query("year") year: Int? = null): Totals

    @GET("stats/yearly")
    suspend fun yearly(@Query("category") category: Int? = null): List<YearStats>

    @GET("stats/categories")
    suspend fun categoryTotals(): List<CategoryTotals>

    /** `metric`: cost_per_hour, hours_to_break_even, hours, net_cost or gain. */
    @GET("stats/top")
    suspend fun top(
        @Query("metric") metric: String,
        @Query("order") order: String,
        @Query("limit") limit: Int = 5,
    ): List<ItemSummary>

    @POST("items")
    suspend fun createItem(@Body body: ItemCreate): Item

    @POST("items/{id}/completions")
    suspend fun addCompletion(@Path("id") id: Int, @Body body: JsonObject): Item

    @PATCH("items/{id}/completions/{completion}")
    suspend fun updateCompletion(@Path("id") id: Int, @Path("completion") completion: Int, @Body body: JsonObject): Item

    @DELETE("items/{id}/completions/{completion}")
    suspend fun deleteCompletion(@Path("id") id: Int, @Path("completion") completion: Int): Item

    @POST("items/{id}/copies")
    suspend fun addCopy(@Path("id") id: Int, @Body body: JsonObject): Item

    @PATCH("items/{id}/copies/{copy}")
    suspend fun updateCopy(@Path("id") id: Int, @Path("copy") copy: Int, @Body body: JsonObject): Item

    @DELETE("items/{id}/copies/{copy}")
    suspend fun deleteCopy(@Path("id") id: Int, @Path("copy") copy: Int): Item

    @GET("items/{id}/dlc/available")
    suspend fun dlcSuggestions(@Path("id") id: Int): List<DlcSuggestion>

    @POST("items/{id}/dlc")
    suspend fun addDlc(@Path("id") id: Int, @Body body: JsonObject): Item

    @PATCH("items/{id}/dlc/{dlc}")
    suspend fun updateDlc(@Path("id") id: Int, @Path("dlc") dlc: Int, @Body body: JsonObject): Item

    @DELETE("items/{id}/dlc/{dlc}")
    suspend fun deleteDlc(@Path("id") id: Int, @Path("dlc") dlc: Int): Item

    @PUT("items/{id}/play-links")
    suspend fun setPlayLinks(@Path("id") id: Int, @Body body: JsonArray): Item

    @PATCH("sessions/{id}")
    suspend fun updateSession(@Path("id") id: Int, @Body body: JsonObject): Item

    @DELETE("sessions/{id}")
    suspend fun deleteSession(@Path("id") id: Int): Item

    @GET("stores")
    suspend fun stores(): List<String>

    @GET("metadata/status")
    suspend fun metadataStatus(): MetadataStatus

    @GET("metadata/search")
    suspend fun searchMetadata(@Query("q") q: String): List<RawgCandidate>

    @POST("items/{id}/metadata")
    suspend fun applyMetadata(@Path("id") id: Int, @Body body: ApplyMetadata): Item

    @GET("stats/played-days")
    suspend fun playedDays(@Query("year") year: Int): List<PlayedDay>

    @GET("stats/stores")
    suspend fun storeStats(@Query("category") category: Int? = null): List<StoreStats>

    @GET("stats/format")
    suspend fun formatStats(@Query("category") category: Int? = null): List<FormatStats>

    @GET("stats/resale")
    suspend fun resaleStats(@Query("category") category: Int? = null): List<ResaleStats>

    @GET("stats/dlc")
    suspend fun dlcStats(@Query("category") category: Int? = null): DlcStats

    @GET("stats/ratings")
    suspend fun ratingStats(@Query("category") category: Int? = null): RatingStats

    @GET("stats/hardware")
    suspend fun hardwareStats(@Query("category") category: Int? = null): List<ItemSummary>

    @GET("bundles")
    suspend fun bundles(): List<Bundle>

    @GET("bundles/{id}")
    suspend fun bundle(@Path("id") id: Int): Bundle

    @POST("bundles")
    suspend fun addBundle(@Body body: JsonObject): Bundle

    @PATCH("bundles/{id}")
    suspend fun updateBundle(@Path("id") id: Int, @Body body: JsonObject): Bundle

    @DELETE("bundles/{id}")
    suspend fun deleteBundle(@Path("id") id: Int)

    /** How a price would be split, worked out by the server as on saving. */
    @POST("bundles/preview-split")
    suspend fun previewSplit(@Body body: JsonObject): SplitPreview

    @GET("pc/builds")
    suspend fun pcBuilds(): List<PcBuild>

    @GET("pc/parts")
    suspend fun pcParts(): List<PcPart>

    @GET("pc/purchases")
    suspend fun pcPurchases(): List<PcPurchase>

    @GET("pc/sales/{id}")
    suspend fun pcSale(@Path("id") id: Int): PcSale

    @POST("pc/builds")
    suspend fun addPcBuild(@Body body: JsonObject): PcBuild

    @PATCH("pc/builds/{id}")
    suspend fun updatePcBuild(@Path("id") id: Int, @Body body: JsonObject): PcBuild

    @DELETE("pc/builds/{id}")
    suspend fun deletePcBuild(@Path("id") id: Int)

    @POST("pc/parts")
    suspend fun addPcPart(@Body body: JsonObject): PcPart

    @PATCH("pc/parts/{id}")
    suspend fun updatePcPart(@Path("id") id: Int, @Body body: JsonObject): PcPart

    @DELETE("pc/parts/{id}")
    suspend fun deletePcPart(@Path("id") id: Int)

    @POST("pc/purchases")
    suspend fun addPcPurchase(@Body body: JsonObject): PcPurchase

    @PUT("pc/purchases/{id}")
    suspend fun updatePcPurchase(@Path("id") id: Int, @Body body: JsonObject): PcPurchase

    @DELETE("pc/purchases/{id}")
    suspend fun deletePcPurchase(@Path("id") id: Int)

    @POST("pc/sales")
    suspend fun addPcSale(@Body body: JsonObject): PcSale

    @PUT("pc/sales/{id}")
    suspend fun updatePcSale(@Path("id") id: Int, @Body body: JsonObject): PcSale

    @DELETE("pc/sales/{id}")
    suspend fun deletePcSale(@Path("id") id: Int)

    @GET("camera/gear")
    suspend fun cameraGear(): List<CameraGear>

    @POST("camera/gear")
    suspend fun addCameraGear(@Body body: JsonObject): CameraGear

    @PATCH("camera/gear/{id}")
    suspend fun updateCameraGear(@Path("id") id: Int, @Body body: JsonObject): CameraGear

    @DELETE("camera/gear/{id}")
    suspend fun deleteCameraGear(@Path("id") id: Int)

    @POST("categories")
    suspend fun addCategory(@Body body: JsonObject): Category

    @PATCH("categories/{id}")
    suspend fun updateCategory(@Path("id") id: Int, @Body body: JsonObject): Category

    @DELETE("categories/{id}")
    suspend fun deleteCategory(@Path("id") id: Int)

    @GET("settings")
    suspend fun settings(): ServerConfig

    @PUT("settings")
    suspend fun updateSettings(@Body body: JsonObject): ServerConfig

    @Streaming
    @GET("export/json")
    suspend fun export(@Query("images") images: Boolean): ResponseBody

    @Multipart
    @POST("import/json")
    suspend fun importJson(@Query("mode") mode: String, @Part file: MultipartBody.Part): Map<String, Int>

    /** The CSV imports: a preview of what a file would change, then the same again to do it. */
    @Multipart
    @POST
    suspend fun importFile(@Url path: String, @Part parts: List<MultipartBody.Part>): JsonObject

    @POST
    suspend fun importRows(@Url path: String, @Body body: JsonObject): JsonObject

    @GET("journal")
    suspend fun journal(): Journal

    companion object {
        @OptIn(ExperimentalSerializationApi::class)
        val json = Json {
            ignoreUnknownKeys = true
            // Defaults such as ItemCreate.kind are sent; nulls are left out.
            encodeDefaults = true
            explicitNulls = false
            coerceInputValues = true
            namingStrategy = JsonNamingStrategy.SnakeCase
        }

        fun client(cache: OfflineCache? = null): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS) // an import or a RAWG lookup takes a while
            .apply { cache?.install(this) }
            .build()

        /** [serverUrl] is the normalized server root, e.g. `http://192.168.1.10:8820`. */
        fun create(serverUrl: String, client: OkHttpClient): Api = Retrofit.Builder()
            .baseUrl("$serverUrl/api/v1/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(Api::class.java)
    }
}
