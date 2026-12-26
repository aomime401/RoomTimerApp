package com.roomtimer.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.roomtimer.app.model.RoomId
import com.roomtimer.app.model.TimerAppState

/**
 * Schedules and cancels exact wakeup alarms using AlarmManager.setExactAndAllowWhileIdle
 * so timers fire accurately even when the app is backgrounded or the device screen is off (Doze mode).
 */
class TimerAlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager =
        context.applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleRoomAlarm(roomId: RoomId, endTimeMillis: Long) {
        val pendingIntent = buildAlarmPendingIntent(roomId)
        val triggerAt = endTimeMillis.coerceAtLeast(System.currentTimeMillis() + 500L)

        try {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        }
    }

    fun cancelRoomAlarm(roomId: RoomId) {
        val pendingIntent = buildAlarmPendingIntent(roomId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun syncAllAlarms(state: TimerAppState, nowMillis: Long = System.currentTimeMillis()) {
        for (roomId in RoomId.entries) {
            val room = state.room(roomId)
            if (room.isRunning && room.endTimeMillis > nowMillis) {
                scheduleRoomAlarm(roomId, room.endTimeMillis)
            } else {
                cancelRoomAlarm(roomId)
            }
        }
    }

    private fun buildAlarmPendingIntent(roomId: RoomId): PendingIntent {
        val intent = Intent(context.applicationContext, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ROOM_ALARM_FIRED
            putExtra(AlarmReceiver.EXTRA_ROOM_ID, roomId.name)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            roomId.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
