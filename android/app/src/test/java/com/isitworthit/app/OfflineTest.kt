package com.isitworthit.app

import com.isitworthit.app.data.Api
import com.isitworthit.app.data.CopiesSummary
import com.isitworthit.app.data.GameStatus
import com.isitworthit.app.data.ItemSummary
import com.isitworthit.app.data.OfflineCache
import com.isitworthit.app.data.OfflineException
import com.isitworthit.app.data.filterGames
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun givesOutTheLastAnswerWhileTheServerIsAway() {
        val cache = OfflineCache(folder.root)
        val client = Api.client(cache)
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("old"))
        server.enqueue(MockResponse().setBody("new"))
        server.start()
        val items = server.url("/items")
        fun getItems() = client.newCall(Request.Builder().url(items).build()).execute().use { it.body!!.string() }

        assertEquals("old", getItems())
        // with a connection the server is asked every time
        assertEquals("new", getItems())
        assertFalse(cache.offline.value)

        val other = server.url("/other")
        server.shutdown()
        assertEquals("new", getItems())
        assertTrue(cache.offline.value)
        assertThrows(OfflineException::class.java) { client.newCall(Request.Builder().url(other).build()).execute() }
    }

    @Test
    fun searchesTheSavedLibrary() {
        fun game(id: Int, name: String, status: GameStatus, rating: Double?, bought: String) = ItemSummary(
            id = id, categoryId = 1, kind = "game", name = name, status = status, rating = rating,
            copiesSummary = CopiesSummary(firstBoughtOn = bought),
        )
        val games = listOf(
            game(1, "Hades", GameStatus.Playing, 4.0, "2024-01-01"),
            game(2, "Celeste", GameStatus.Finished, null, "2025-01-01"),
            game(3, "Hades II", GameStatus.Playing, 5.0, "2025-06-01"),
        )
        fun ids(q: String? = null, status: GameStatus? = null, sort: String = "name", year: Int? = null) =
            filterGames(games, q, status, sort, category = null, year = year, favorite = false).map { it.id }
        assertEquals(listOf(2, 1, 3), ids())
        assertEquals(listOf(1, 3), ids(q = "hades"))
        assertEquals(listOf(2), ids(status = GameStatus.Finished))
        assertEquals(listOf(2, 3), ids(year = 2025))
        assertEquals(listOf(3, 1, 2), ids(sort = "-rating"))
        assertEquals(listOf(1, 3, 2), ids(sort = "rating"))
    }
}
