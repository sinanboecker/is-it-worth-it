package com.isitworthit.app

import com.isitworthit.app.data.ItemSummary
import com.isitworthit.app.data.ValueRead
import com.isitworthit.app.data.combineGroup
import com.isitworthit.app.data.groupSameGames
import com.isitworthit.app.ui.ggDealsUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SameGameTest {
    private fun game(id: Int, title: String, rawg: Int? = null, hours: Double = 0.0, cost: Int = 0, kind: String = "game") =
        ItemSummary(
            id = id, categoryId = id, kind = kind, name = title, titleKey = title.lowercase(), rawgId = rawg,
            value = ValueRead(hours = hours, netCostCents = cost, thresholdCph = 300),
        )

    private fun ids(vararg items: ItemSummary) = groupSameGames(items.toList()).map { group -> group.map { it.id } }

    @Test
    fun groupsByNameOrRawgGame() {
        assertEquals(listOf(listOf(1, 3), listOf(2)), ids(game(1, "Hades"), game(2, "Celeste"), game(3, "hades")))
        assertEquals(listOf(listOf(1, 2)), ids(game(1, "God of War", rawg = 5), game(2, "God of War (2018)", rawg = 5)))
    }

    @Test
    fun anEntryCanLinkTwoGroups() {
        assertEquals(listOf(listOf(1, 2, 3)), ids(game(1, "Ori"), game(2, "Ori DE", rawg = 7), game(3, "Ori", rawg = 7)))
    }

    @Test
    fun hardwareIsNeverGrouped() {
        assertEquals(listOf(listOf(1), listOf(2)), ids(game(1, "Deck", kind = "hardware"), game(2, "Deck", kind = "hardware")))
    }

    @Test
    fun combinesCostAndHoursUnderTheMostPlayedEntry() {
        val one = combineGroup(listOf(game(1, "Hades", hours = 2.0, cost = 1000), game(2, "Hades", hours = 3.0, cost = 2000)))
        assertEquals(2, one.id)
        assertEquals(5.0, one.value!!.hours, 0.0)
        assertEquals(600, one.value!!.costPerHourCents)
        assertFalse(one.value!!.worthIt)
        assertEquals(5.0, one.value!!.hoursToBreakEven, 0.0)
    }

    @Test
    fun ggDealsLink() {
        assertEquals("https://gg.deals/game/hades/", ggDealsUrl("Hades", "hades", 1145360))
        assertEquals("https://gg.deals/steam/app/1145360/", ggDealsUrl("Hades", null, 1145360))
        assertEquals("https://gg.deals/games/?title=Mafia%3A%20The%20Old%20Country", ggDealsUrl("Mafia: The Old Country", null, null))
    }
}
