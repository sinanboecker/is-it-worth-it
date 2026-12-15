package com.isitworthit.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

private const val ACTION = "com.isitworthit.app.action"
private const val ITEM = "com.isitworthit.app.item"

/** Something outside the app's pages, the timer's notification or the widget, asking for a page or dialog. */
sealed interface AppRequest {
    data class LogHours(val itemId: Int) : AppRequest
    data class OpenGame(val itemId: Int) : AppRequest
    data object StopTimer : AppRequest

    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .setAction("$ACTION.${javaClass.simpleName}.${itemIdOrNull()}") // a distinct action keeps pending intents apart
        .putExtra(ACTION, javaClass.simpleName)
        .putExtra(ITEM, itemIdOrNull() ?: 0)

    fun pending(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 0, intent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun itemIdOrNull(): Int? = when (this) {
        is LogHours -> itemId
        is OpenGame -> itemId
        StopTimer -> null
    }

    companion object {
        fun from(intent: Intent?): AppRequest? {
            val item = intent?.getIntExtra(ITEM, 0) ?: 0
            return when (intent?.getStringExtra(ACTION)) {
                LogHours::class.java.simpleName -> LogHours(item)
                OpenGame::class.java.simpleName -> OpenGame(item)
                StopTimer.javaClass.simpleName -> StopTimer
                else -> null
            }
        }
    }
}
