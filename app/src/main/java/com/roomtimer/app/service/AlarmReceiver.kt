package com.roomtimer.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.roomtimer.app.RoomTimerApplication
import com.roomtimer.app.model.RoomId

/**
 * Receives exact alarm broadcasts from AlarmManager, acquires a brief WakeLock,
 * marks the room expired in persistent storage, and wakes TimerForegroundService to ring 6s+.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ROOM_ALARM_FIRED) return

        val powerManager =
            context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "RoomTimerApp:AlarmReceiverWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(15_000L)
        }

        try {
            val app = context.applicationContext as RoomTimerApplication
            val roomId = RoomId.fromNameOrNull(intent.getStringExtra(EXTRA_ROOM_ID))

            var triggered = false
            if (roomId != null) {
                triggered = app.repository.markRoomExpired(roomId)
            }
            val alsoExpired = app.repository.reconcileExpiredRooms()
            if (alsoExpired.isNotEmpty()) {
                triggered = true
            }

            if (triggered || app.repository.currentState.hasExpiredRooms) {
                TimerForegroundService.startForAlarmExpired(context, roomId)
            } else {
                TimerForegroundService.syncService(context)
            }
        } finally {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }

    companion object {
        const val ACTION_ROOM_ALARM_FIRED = "com.roomtimer.app.action.ROOM_ALARM_FIRED"
        const val EXTRA_ROOM_ID = "extra_room_id"
    }
}
