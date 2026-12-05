package com.sauravultra.ultramx.player

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.UltraMxApp

class BackgroundAudioService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> {
                val p = PlayerHolder.player
                if (p != null) {
                    if (p.isPlaying) p.pause() else p.play()
                    updateNotification()
                }
            }
            ACTION_PREV -> {
                playAtOffset(-1)
            }
            ACTION_NEXT -> {
                playAtOffset(1)
            }
            ACTION_STOP -> {
                PlayerHolder.player?.pause()
                PlayerHolder.isBackgroundServiceActive = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                PlayerHolder.isBackgroundServiceActive = true
                startForegroundWithNotification()
            }
        }
        return START_STICKY
    }

    private fun playAtOffset(delta: Int) {
        val list = PlayerHolder.playlist
        if (list.isEmpty()) return
        val nextIdx = (PlayerHolder.currentIndex + delta).coerceIn(0, list.lastIndex)
        if (nextIdx == PlayerHolder.currentIndex) return
        PlayerHolder.currentIndex = nextIdx
        val item = list[nextIdx]
        PlayerHolder.currentTitle = item.title
        PlayerHolder.currentUriString = item.uriString
        val p = PlayerHolder.player ?: return
        p.setMediaItem(PlayerHolder.buildMediaItem(android.net.Uri.parse(item.uriString), item.path))
        p.prepare()
        p.play()
        updateNotification()
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): android.app.Notification {
        val isPlaying = PlayerHolder.player?.isPlaying == true
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, PlayerActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = servicePendingIntent(ACTION_PREV, 1)
        val toggleIntent = servicePendingIntent(ACTION_TOGGLE, 2)
        val nextIntent = servicePendingIntent(ACTION_NEXT, 3)
        val stopIntent = servicePendingIntent(ACTION_STOP, 4)

        return NotificationCompat.Builder(this, UltraMxApp.CHANNEL_PLAYBACK)
            .setSmallIcon(R.drawable.ic_headphones)
            .setContentTitle(PlayerHolder.currentTitle)
            .setContentText(if (isPlaying) "Playing in background • Tap to return" else "Paused in background")
            .setContentIntent(openIntent)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_skip_prev, "Prev", prevIntent)
            .addAction(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (isPlaying) "Pause" else "Play",
                toggleIntent
            )
            .addAction(R.drawable.ic_skip_next, "Next", nextIntent)
            .addAction(R.drawable.ic_close, "Stop", stopIntent)
            .build()
    }

    private fun servicePendingIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, BackgroundAudioService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onDestroy() {
        PlayerHolder.isBackgroundServiceActive = false
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 4107
        const val ACTION_TOGGLE = "com.sauravultra.ultramx.ACTION_BG_TOGGLE"
        const val ACTION_PREV = "com.sauravultra.ultramx.ACTION_BG_PREV"
        const val ACTION_NEXT = "com.sauravultra.ultramx.ACTION_BG_NEXT"
        const val ACTION_STOP = "com.sauravultra.ultramx.ACTION_BG_STOP"
    }
}
