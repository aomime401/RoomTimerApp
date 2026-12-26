package com.roomtimer.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.roomtimer.app.audio.AlarmSoundPlayer
import com.roomtimer.app.data.RoomTimerRepository
import com.roomtimer.app.service.TimerAlarmScheduler

class RoomTimerApplication : Application() {

    lateinit var repository: RoomTimerRepository
        private set

    lateinit var soundPlayer: AlarmSoundPlayer
        private set

    lateinit var alarmScheduler: TimerAlarmScheduler
        private set

    override fun onCreate() {
        super.onCreate()
        repository = RoomTimerRepository(this)
        soundPlayer = AlarmSoundPlayer(this)
        alarmScheduler = TimerAlarmScheduler(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val countdownChannel = NotificationChannel(
            CHANNEL_COUNTDOWN,
            "背景倒數計時",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "顯示進行中的房間倒數計時"
            setShowBadge(false)
            setSound(null, null)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALARM_ALERT,
            "房間到期提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "房間計時歸零時的緊急通知提醒（提示音由鬧鐘音軌直接播放）"
            enableVibration(true)
            setSound(null, null) // Sound is synthesized directly on USAGE_ALARM by AlarmSoundPlayer
        }

        manager.createNotificationChannel(countdownChannel)
        manager.createNotificationChannel(alertChannel)
    }

    companion object {
        const val CHANNEL_COUNTDOWN = "room_timer_countdown"
        const val CHANNEL_ALARM_ALERT = "room_timer_alarm_alert"
    }
}
