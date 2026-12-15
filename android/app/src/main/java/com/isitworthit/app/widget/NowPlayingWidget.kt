package com.isitworthit.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.isitworthit.app.App
import com.isitworthit.app.AppRequest
import com.isitworthit.app.MainActivity
import com.isitworthit.app.R
import com.isitworthit.app.data.NowPlayingCard
import com.isitworthit.app.data.Repository
import com.isitworthit.app.data.errorMessage
import com.isitworthit.app.ui.hours
import kotlinx.coroutines.flow.MutableStateFlow

/** What the widget shows: the games being played, or why there are none. */
class WidgetGames(val games: List<NowPlayingCard>, val message: String?) {
    companion object {
        // shared by all placed widgets; Glance keeps a widget's content running, so it has to be observed
        val current = MutableStateFlow(WidgetGames(emptyList(), null))

        suspend fun load(repository: Repository) {
            current.value = try {
                val games = repository.nowPlaying().playing
                WidgetGames(games, if (games.isEmpty()) "Nothing in progress." else null)
            } catch (e: Exception) {
                WidgetGames(emptyList(), errorMessage(e))
            }
        }
    }
}

/** The games being played on the home screen: tap one to open it, or its plus to log hours. */
class NowPlayingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetGames.load((context.applicationContext as App).repository)
        provideContent { GlanceTheme { Content() } }
    }

    @Composable
    private fun Content() {
        val shown by WidgetGames.current.collectAsState()
        val context = LocalContext.current
        Column(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(12.dp)) {
            Text(
                context.getString(R.string.widget_name),
                GlanceModifier.fillMaxWidth().padding(bottom = 4.dp).clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
                TextStyle(GlanceTheme.colors.onSurfaceVariant, 12.sp, FontWeight.Medium),
            )
            shown.message?.let { Text(it, style = TextStyle(GlanceTheme.colors.onSurface, 14.sp)) }
            LazyColumn {
                items(shown.games, itemId = { it.item.id.toLong() }) { GameRow(it) }
            }
        }
    }

    @Composable
    private fun GameRow(card: NowPlayingCard) {
        val context = LocalContext.current
        val left = card.breakEven?.hoursLeft ?: 0.0
        Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                GlanceModifier.defaultWeight().clickable(actionStartActivity(AppRequest.OpenGame(card.item.id).intent(context))),
            ) {
                Text(card.item.name, maxLines = 1, style = TextStyle(GlanceTheme.colors.onSurface, 14.sp, FontWeight.Medium))
                Text(
                    "${hours(card.item.value?.hours)} · " + if (left <= 0) "worth it" else "${hours(left)} to break even",
                    maxLines = 1,
                    style = TextStyle(GlanceTheme.colors.onSurfaceVariant, 12.sp),
                )
            }
            Box(
                GlanceModifier
                    .size(40.dp)
                    .background(GlanceTheme.colors.primaryContainer)
                    .cornerRadius(20.dp)
                    .clickable(actionStartActivity(AppRequest.LogHours(card.item.id).intent(context))),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    ImageProvider(R.drawable.ic_add), "Log hours for ${card.item.name}",
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                )
            }
        }
    }
}

class NowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = NowPlayingWidget()
}
