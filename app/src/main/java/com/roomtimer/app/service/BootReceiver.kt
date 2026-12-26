package com.roomtimer.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.roomtimer.app.RoomTimerApplication

/**
 * Restores scheduled exact alarms and foreground service after device reboot or app update.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val app = context.applicationContext as RoomTimerApplication
        val newlyExpired = app.repository.reconcileExpiredRooms()
        val state = app.repository.currentState
        app.alarmScheduler.syncAllAlarms(state)

        when {
            newlyExpired.isNotEmpty() -> TimerForegroundService.startForAlarmExpired(context, newlyExpired.first())
            state.hasRunningRooms || state.hasExpiredRooms -> TimerForegroundService.syncService(context)
        }
    }
}
