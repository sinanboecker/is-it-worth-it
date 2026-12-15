package com.isitworthit.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException

/** The server can't be reached and this wasn't loaded before. */
class OfflineException(cause: IOException) : IOException("You're offline, and this hasn't been loaded before.", cause)

/**
 * Keeps the last answer to every read, and gives it out while the server can't be reached. With a connection the
 * server is always asked, so saved answers never hide a change.
 */
class OfflineCache(directory: File) {
    /** True while saved answers are shown. */
    val offline = MutableStateFlow(false)
    private val cache = Cache(directory, 50L * 1024 * 1024)

    @Volatile
    private var lastFailure = 0L

    fun install(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        builder.cache(cache).addInterceptor(::answer).addNetworkInterceptor(::keep)

    private fun answer(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET") return chain.proceed(request)
        // don't wait for the connection to time out again for each part of a page
        if (System.currentTimeMillis() - lastFailure < RETRY_AFTER) saved(chain, request)?.let { return it }
        return try {
            chain.proceed(request).also {
                lastFailure = 0
                offline.value = false
            }
        } catch (e: IOException) {
            if (chain.call().isCanceled()) throw e
            lastFailure = System.currentTimeMillis()
            offline.value = true
            saved(chain, request) ?: throw OfflineException(e)
        }
    }

    private fun saved(chain: Interceptor.Chain, request: Request): Response? {
        val response = chain.proceed(request.newBuilder().cacheControl(CacheControl.FORCE_CACHE).build())
        if (response.isSuccessful) return response
        response.close()
        return null
    }

    /** Marks answers as "keep, but ask again"; backups are too large to keep. */
    private fun keep(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val isBackup = "/export/" in chain.request().url.encodedPath
        return response.newBuilder().header("Cache-Control", if (isBackup) "no-store" else "max-age=0").build()
    }

    private companion object {
        const val RETRY_AFTER = 15_000L
    }
}
