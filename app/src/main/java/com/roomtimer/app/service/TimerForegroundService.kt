package com.roomtimer.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.roomtimer.app.MainActivity
import com.roomtimer.app.R
import com.roomtimer.app.RoomTimerApplication
import com.roomtimer.app.audio.AlarmSoundPlayer
import com.roomtimer.app.model.RoomId
import com.roomtimer.app.model.TimerAppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground Service maintaining an ongoing countdown notification while any room is running or expired,
 * and holding a partial WakeLock while playing the 6s+ USAGE_ALARM dual-tone alert in background/screen-off mode.
 */
class TimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null
    private var alarmWakeLock: PowerManager.WakeLock? = null

    private val app: RoomTimerApplication
        get() = application as RoomTimerApplication

    private val notificationManager: NotificationManager
        get() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SYNC

        // Immediately enter foreground mode to satisfy Android 14/15 foreground service rules
        val initialState = app.repository.currentState
        enterForeground(buildNotification(initialState, System.currentTimeMillis()))

        when (action) {
            ACTION_ALARM_EXPIRED -> {
                val roomId = RoomId.fromNameOrNull(intent?.getStringExtra(EXTRA_ROOM_ID))
                if (roomId != null) {
                    app.repository.markRoomExpired(roomId)
                }
                app.repository.reconcileExpiredRooms()
                triggerAlarmPlaybackIfAllowed()
                ensureTickerRunning()
            }

            ACTION_STOP_ALARM_CHECK -> {
                val state = app.repository.currentState
                if (!state.hasExpiredRooms) {
                    app.soundPlayer.stopAlarm()
                    releaseAlarmWakeLock()
                }
                refreshOrStopIfIdle()
            }

            else -> {
                val newlyExpired = app.repository.reconcileExpiredRooms()
                if (newlyExpired.isNotEmpty()) {
                    triggerAlarmPlaybackIfAllowed()
                }
                refreshOrStopIfIdle()
            }
        }

        return START_STICKY
    }

    private fun enterForeground(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun triggerAlarmPlaybackIfAllowed() {
        val state = app.repository.currentState
        if (!state.hasExpiredRooms) return
        if (state.isMuted) {
            app.soundPlayer.stopAlarm()
            releaseAlarmWakeLock()
            return
        }

        acquireAlarmWakeLock()
        app.soundPlayer.startAlarm(
            durationMillis = AlarmSoundPlayer.DEFAULT_ALARM_DURATION_MS,
            onFinished = {
                releaseAlarmWakeLock()
            }
        )
    }

    private fun ensureTickerRunning() {
        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val newlyExpired = app.repository.reconcileExpiredRooms(now)
                if (newlyExpired.isNotEmpty()) {
                    triggerAlarmPlaybackIfAllowed()
                }

                val state = app.repository.currentState
                if (!state.hasRunningRooms && !state.hasExpiredRooms && !app.soundPlayer.isAlarmPlaying.value) {
                    stopSelfGracefully()
                    break
                }

                notificationManager.notify(NOTIFICATION_ID, buildNotification(state, now))
                delay(1_000L)
            }
        }
    }

    private fun refreshOrStopIfIdle() {
        val now = System.currentTimeMillis()
        val state = app.repository.currentState
        if (!state.hasRunningRooms && !state.hasExpiredRooms && !app.soundPlayer.isAlarmPlaying.value) {
            stopSelfGracefully()
        } else {
            notificationManager.notify(NOTIFICATION_ID, buildNotification(state, now))
            ensureTickerRunning()
        }
    }

    private fun stopSelfGracefully() {
        tickerJob?.cancel()
        tickerJob = null
        releaseAlarmWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(state: TimerAppState, nowMillis: Long): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val expiredLabels = state.expiredRoomLabels
        val runningRooms = state.runningRooms.sortedBy { it.endTimeMillis }

        val channelId = if (expiredLabels.isNotEmpty()) {
            RoomTimerApplication.CHANNEL_ALARM_ALERT
        } else {
            RoomTimerApplication.CHANNEL_COUNTDOWN
        }

        val title: String
        val contentText: String
        if (expiredLabels.isNotEmpty()) {
            title = "房間計時到期：${expiredLabels.joinToString("、")}"
            contentText = if (runningRooms.isNotEmpty()) {
                val next = runningRooms.first()
                "請點擊開啟重置｜尚有 ${runningRooms.size} 間倒數中（最近 ${next.roomId.label}: ${next.formattedTime(nowMillis)}）"
            } else {
                "時間已歸零，請點擊開啟並點選紅字時間重置"
            }
        } else if (runningRooms.isNotEmpty()) {
            val summary = runningRooms.joinToString(" ｜ ") { room ->
                "${room.roomId.label} ${room.formattedTime(nowMillis)}"
            }
            title = "房間倒數中（${runningRooms.size} 間）"
            contentText = summary
        } else {
            title = "房間計時系統"
            contentText = "背景計時服務運作中"
        }

        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setOnlyAlertOnce(expiredLabels.isEmpty())
            .setCategory(
                if (expiredLabels.isNotEmpty()) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_PROGRESS
            )
            .setPriority(
                if (expiredLabels.isNotEmpty()) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_LOW
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPendingIntent)
            .build()
    }

    private fun acquireAlarmWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = alarmWakeLock ?: pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "RoomTimerApp:AlarmPlaybackWakeLock"
        ).also {
            it.setReferenceCounted(false)
            alarmWakeLock = it
        }
        // Hold up to 35s max (released early as soon as alarm stops)
        wl.acquire(35_000L)
    }

    private fun releaseAlarmWakeLock() {
        try {
            alarmWakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        serviceScope.cancel()
        releaseAlarmWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 2001
        private const val ACTION_SYNC = "com.roomtimer.app.service.SYNC"
        private const val ACTION_ALARM_EXPIRED = "com.roomtimer.app.service.ALARM_EXPIRED"
        private const val ACTION_STOP_ALARM_CHECK = "com.roomtimer.app.service.STOP_ALARM_CHECK"
        private const val EXTRA_ROOM_ID = "extra_room_id"

        fun syncService(context: Context) {
            val app = context.applicationContext as RoomTimerApplication
            val state = app.repository.currentState
            if (!state.hasRunningRooms && !state.hasExpiredRooms && !app.soundPlayer.isAlarmPlaying.value) {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, TimerForegroundService::class.java)
                )
                return
            }
            val intent = Intent(context.applicationContext, TimerForegroundService::class.java).apply {
                action = ACTION_SYNC
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun startForAlarmExpired(context: Context, roomId: RoomId?) {
            val intent = Intent(context.applicationContext, TimerForegroundService::class.java).apply {
                action = ACTION_ALARM_EXPIRED
                if (roomId != null) putExtra(EXTRA_ROOM_ID, roomId.name)
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun notifyRoomAcknowledged(context: Context) {
            val app = context.applicationContext as RoomTimerApplication
            val state = app.repository.currentState
            if (!state.hasRunningRooms && !state.hasExpiredRooms) {
                app.soundPlayer.stopAlarm()
                context.applicationContext.stopService(
                    Intent(context.applicationContext, TimerForegroundService::class.java)
                )
                return
            }
            val intent = Intent(context.applicationContext, TimerForegroundService::class.java).apply {
                action = ACTION_STOP_ALARM_CHECK
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }
    }
}
