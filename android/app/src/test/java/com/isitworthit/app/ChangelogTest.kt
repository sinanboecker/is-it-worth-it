package com.isitworthit.app

import com.isitworthit.app.data.compareVersions
import com.isitworthit.app.data.parseChangelog
import com.isitworthit.app.data.releasesSince
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {
    private val text = """
        |# Changelog
        |
        |Intro.
        |
        |## 0.2.10 – 2026-12-11
        |
        |- One change
        |  over two lines.
        |- Another.
        |
        |## 0.2.9
        |
        |- Old.
    """.trimMargin()

    @Test
    fun readsReleases() {
        val (new, old) = parseChangelog(text)
        assertEquals("0.2.10", new.version)
        assertEquals("2026-12-11", new.date)
        assertEquals(listOf("One change over two lines.", "Another."), new.changes)
        assertEquals(null, old.date)
        assertEquals(listOf("Old."), old.changes)
    }

    @Test
    fun comparesVersionsAsNumbers() {
        assertTrue(compareVersions("0.2.10", "0.2.9") > 0)
        assertEquals(listOf("0.2.10"), releasesSince(parseChangelog(text), "0.2.9", "0.2.10").map { it.version })
        assertEquals(emptyList<String>(), releasesSince(parseChangelog(text), "0.2.10", "0.2.10").map { it.version })
    }
}
