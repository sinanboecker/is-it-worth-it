package com.isitworthit.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.isitworthit.app.data.PlayTimer

private const val CHANNEL = "timer"
private const val ID = 1

/** Shows the running timer, counting up by itself, or takes it away when there is none. */
fun updateTimerNotification(context: Context, timer: PlayTimer?) {
    val manager = NotificationManagerCompat.from(context)
    if (timer == null) {
        manager.cancel(ID)
        return
    }
    val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    if (android.os.Build.VERSION.SDK_INT >= 33 && !allowed) return
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "Play timer", NotificationManager.IMPORTANCE_LOW))
    manager.notify(
        ID,
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(timer.name)
            .setContentText("Playing")
            .setWhen(timer.startedAt)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setContentIntent(AppRequest.OpenGame(timer.itemId).pending(context))
            .addAction(0, "Stop and log", AppRequest.StopTimer.pending(context))
            .build(),
    )
}
