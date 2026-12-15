package com.isitworthit.app.data

class Release(val version: String, val date: String?, val changes: List<String>)

private val heading = Regex("""^## (\d+\.\d+\.\d+)(?:\s+[–-]\s+(\S+))?""")

/** The releases in CHANGELOG.md, newest first; a change may go on over indented lines (like frontend/src/lib/changelog.ts). */
fun parseChangelog(text: String): List<Release> {
    val releases = mutableListOf<Release>()
    var changes = mutableListOf<String>()
    for (line in text.lines()) {
        val match = heading.find(line)
        when {
            match != null -> {
                changes = mutableListOf()
                releases.add(Release(match.groupValues[1], match.groupValues[2].ifEmpty { null }, changes))
            }
            releases.isNotEmpty() && line.startsWith("- ") -> changes.add(line.drop(2).trim())
            changes.isNotEmpty() && line.startsWith(" ") && line.isNotBlank() -> changes[changes.lastIndex] += " ${line.trim()}"
        }
    }
    return releases
}

/** Compares "0.2.10" and "0.2.9" as versions, not as text. */
fun compareVersions(a: String, b: String): Int {
    val (x, y) = listOf(a, b).map { version -> version.split(".").map { it.toIntOrNull() ?: 0 } }
    return (0..2).map { x.getOrElse(it) { 0 }.compareTo(y.getOrElse(it) { 0 }) }.find { it != 0 } ?: 0
}

/** The releases after [seen], up to and including [current]. */
fun releasesSince(releases: List<Release>, seen: String, current: String) =
    releases.filter { compareVersions(it.version, seen) > 0 && compareVersions(it.version, current) <= 0 }
