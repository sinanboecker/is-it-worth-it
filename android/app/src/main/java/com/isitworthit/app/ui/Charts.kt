package com.isitworthit.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.PlayedDay
import com.isitworthit.app.data.RatingStats
import com.isitworthit.app.data.Repository
import com.isitworthit.app.data.ValueFun
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

// The charts of the stats page. Each shows one series in the theme's primary color; tap a mark to read its value.

@Composable
fun RatingsCard(ratings: RatingStats) = TitledCard("Ratings") {
    if (ratings.ratedGames == 0) {
        Hint("No rated games yet.")
        return@TitledCard
    }
    Hint("${ratings.ratedGames} rated games · Ø ${numberText(ratings.averageRating)} ★")
    val rows = ratings.distribution.mapNotNull { (stars, games) -> stars.toDoubleOrNull()?.let { it to games } }
    val max = rows.maxOfOrNull { it.second } ?: 0
    rows.sortedByDescending { it.first }.forEach { (stars, games) ->
        BarRow("${numberText(stars)} ★", games.toDouble(), max.toDouble(), "$games")
    }
}

/** Hours per day of a year as a calendar of weeks, Monday at the top; darker is longer. */
@Composable
fun PlayedCalendarCard(repository: Repository, years: List<Int>) = TitledCard("Hours per day") {
    var year by rememberSaveable { mutableStateOf(years.first()) }
    var picked by remember(year) { mutableStateOf<LocalDate?>(null) }
    val (state) = rememberLoadable(year) { repository.playedDays(year) }
    val days = (state as? Loadable.Ready)?.value.orEmpty()
    val byDay = days.associate { LocalDate.parse(it.day) to it.hours }

    Row(verticalAlignment = Alignment.CenterVertically) {
        val day = picked
        Text(
            if (day != null) "${date("$day")}: ${byDay[day]?.let(::hours) ?: "not played"}" else playedSummary(days),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        MenuChip("$year", year, years.map { it to "$it" }) { year = it ?: years.first() }
    }
    YearCalendar(year, byDay, onPick = { picked = it })
    Hint("From play sessions; hours without a session have no date.")
}

private fun playedSummary(days: List<PlayedDay>) = "${hours(days.sumOf { it.hours })} on ${days.size} day${if (days.size == 1) "" else "s"}"

private val CELL = 14.dp
private val GAP = 2.dp

@Composable
private fun YearCalendar(year: Int, hours: Map<LocalDate, Double>, onPick: (LocalDate?) -> Unit) {
    val first = LocalDate.of(year, 1, 1)
    val start = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weeks = ChronoUnit.WEEKS.between(start, LocalDate.of(year, 12, 31)).toInt() + 1
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val full = MaterialTheme.colorScheme.primary
    val scroll = rememberScrollState()
    // the current year opens at today, not in January
    LaunchedEffect(year, scroll.maxValue) {
        if (year == LocalDate.now().year && scroll.maxValue in 1 until Int.MAX_VALUE) {
            scroll.scrollTo(scroll.maxValue * LocalDate.now().dayOfYear / 366)
        }
    }
    Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
        Canvas(
            Modifier
                .size((CELL + GAP) * weeks, (CELL + GAP) * 7)
                .semantics { contentDescription = "Hours played per day in $year" }
                .pointerInput(year) {
                    detectTapGestures { tap ->
                        val step = (CELL + GAP).toPx()
                        val day = start.plusDays((tap.x / step).toLong() * 7 + (tap.y / step).toLong())
                        onPick(day.takeIf { it.year == year })
                    }
                },
        ) {
            val step = (CELL + GAP).toPx()
            for (index in 0 until weeks * 7) {
                val day = start.plusDays(index.toLong())
                if (day.year != year) continue
                drawRoundRect(
                    color = hours[day]?.let { shade(it, empty, full) } ?: empty,
                    topLeft = Offset(index / 7 * step, index % 7 * step),
                    size = Size(CELL.toPx(), CELL.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
        }
    }
}

/** Four steps of one color: up to 1, 2 and 4 hours, and more. */
private fun shade(hours: Double, empty: Color, full: Color): Color = lerp(
    empty, full,
    when {
        hours <= 1 -> 0.35f
        hours <= 2 -> 0.55f
        hours <= 4 -> 0.78f
        else -> 1f
    },
)

/** Games dearer than this per hour sit at the right edge, so a few outliers don't squeeze all the others together. */
private const val MAX_CENTS_PER_HOUR = 1000

/** Rating over cost per hour: the top left is cheap and great. */
@Composable
fun ValueFunCard(games: List<ValueFun>, openGame: (Int) -> Unit) = TitledCard("Value vs fun") {
    Hint("Rating by cost per hour: the top left is cheap and great. Tap a point.")
    var picked by remember(games) { mutableStateOf<ValueFun?>(null) }
    val point = MaterialTheme.colorScheme.primary
    val highlight = MaterialTheme.colorScheme.tertiary
    val surface = MaterialTheme.colorScheme.surface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()

    fun place(game: ValueFun, size: Size, left: Float, bottom: Float, inset: Float) = Offset(
        left + inset + (size.width - left - 2 * inset) * (game.costPerHourCents.coerceIn(0, MAX_CENTS_PER_HOUR) / MAX_CENTS_PER_HOUR.toFloat()),
        inset + (size.height - bottom - 2 * inset) * (1 - (game.rating / 5).toFloat()),
    )

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(240.dp)
            .semantics { contentDescription = "Rating by cost per hour of ${games.size} games" }
            .pointerInput(games) {
                detectTapGestures { tap ->
                    val area = Size(size.width.toFloat(), size.height.toFloat())
                    val near = games.minByOrNull { (place(it, area, 24.dp.toPx(), 20.dp.toPx(), 8.dp.toPx()) - tap).getDistance() }
                    picked = near?.takeIf { (place(it, area, 24.dp.toPx(), 20.dp.toPx(), 8.dp.toPx()) - tap).getDistance() < 32.dp.toPx() }
                }
            },
    ) {
        val left = 24.dp.toPx()
        val bottom = 20.dp.toPx()
        val inset = 8.dp.toPx()
        for (stars in 0..5) {
            val y = inset + (size.height - bottom - 2 * inset) * (1 - stars / 5f)
            drawLine(grid, Offset(left, y), Offset(size.width, y), strokeWidth = 1f)
            val label = measurer.measure("$stars", axisStyle)
            drawText(label, topLeft = Offset(4f, y - label.size.height / 2))
        }
        for (euros in 0..10 step 2) {
            val x = left + inset + (size.width - left - 2 * inset) * euros / 10f
            val label = measurer.measure(if (euros == 10) "10+ €/h" else "$euros", axisStyle)
            val at = (x - label.size.width / 2).coerceAtMost(size.width - label.size.width)
            drawText(label, topLeft = Offset(at, size.height - label.size.height))
        }
        games.sortedBy { it == picked }.forEach { game ->
            val center = place(game, size, left, bottom, inset)
            drawCircle(surface, 6.dp.toPx(), center)
            drawCircle(if (game == picked) highlight else point, (if (game == picked) 5 else 4).dp.toPx(), center)
        }
    }
    picked?.let { game ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "${game.name}: ${numberText(game.rating)} ★, ${perHour(game.costPerHourCents)}, ${hours(game.hours)}",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { openGame(game.itemId) }) { Text("Open") }
        }
    }
}
