package com.roomtimer.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.roomtimer.app.RoomTimerApplication
import com.roomtimer.app.model.OccupancyOption
import com.roomtimer.app.model.RoomId
import com.roomtimer.app.model.TimerAppState
import com.roomtimer.app.service.TimerForegroundService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RoomTimerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RoomTimerApplication
    private val repository = app.repository
    private val alarmScheduler = app.alarmScheduler
    private val soundPlayer = app.soundPlayer

    val appState: StateFlow<TimerAppState> = repository.state
    val isAlarmPlaying: StateFlow<Boolean> = soundPlayer.isAlarmPlaying
    val isPreviewPlaying: StateFlow<Boolean> = soundPlayer.isPreviewPlaying

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    init {
        reconcileAndSyncOnStart()
        startUiTicker()
    }

    private fun reconcileAndSyncOnStart() {
        val now = System.currentTimeMillis()
        _nowMillis.value = now
        val newlyExpired = repository.reconcileExpiredRooms(now)
        val state = repository.currentState
        alarmScheduler.syncAllAlarms(state, now)

        if (newlyExpired.isNotEmpty()) {
            TimerForegroundService.startForAlarmExpired(app, newlyExpired.first())
        } else if (state.hasRunningRooms || state.hasExpiredRooms) {
            TimerForegroundService.syncService(app)
        }
    }

    private fun startUiTicker() {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowMillis.value = now

                val state = repository.currentState
                if (state.hasRunningRooms) {
                    val newlyExpired = repository.reconcileExpiredRooms(now)
                    if (newlyExpired.isNotEmpty()) {
                        newlyExpired.forEach { alarmScheduler.cancelRoomAlarm(it) }
                        TimerForegroundService.startForAlarmExpired(app, newlyExpired.first())
                    }
                    delay(250L)
                } else {
                    delay(500L)
                }
            }
        }
    }

    fun onForegroundResumed() {
        val now = System.currentTimeMillis()
        _nowMillis.value = now
        val newlyExpired = repository.reconcileExpiredRooms(now)
        if (newlyExpired.isNotEmpty()) {
            newlyExpired.forEach { alarmScheduler.cancelRoomAlarm(it) }
            TimerForegroundService.startForAlarmExpired(app, newlyExpired.first())
        }
    }

    fun setOccupancy(roomId: RoomId, occupancy: OccupancyOption) {
        repository.setOccupancy(roomId, occupancy)
    }

    fun startTimer(roomId: RoomId, durationMillis: Long) {
        if (durationMillis <= 0L) return
        val now = System.currentTimeMillis()
        _nowMillis.value = now
        val updated = repository.startTimer(roomId, durationMillis, now)
        alarmScheduler.scheduleRoomAlarm(roomId, updated.endTimeMillis)
        TimerForegroundService.syncService(app)
    }

    fun pauseTimer(roomId: RoomId) {
        val now = System.currentTimeMillis()
        _nowMillis.value = now
        repository.pauseTimer(roomId, now)
        alarmScheduler.cancelRoomAlarm(roomId)
        TimerForegroundService.syncService(app)
    }

    fun resumeTimer(roomId: RoomId) {
        val now = System.currentTimeMillis()
        _nowMillis.value = now
        val updated = repository.resumeTimer(roomId, now)
        if (updated.isRunning) {
            alarmScheduler.scheduleRoomAlarm(roomId, updated.endTimeMillis)
        }
        TimerForegroundService.syncService(app)
    }

    fun resetTimerOnly(roomId: RoomId) {
        repository.resetTimerOnly(roomId)
        alarmScheduler.cancelRoomAlarm(roomId)
        val state = repository.currentState
        if (!state.hasExpiredRooms) {
            soundPlayer.stopAlarm()
        }
        TimerForegroundService.notifyRoomAcknowledged(app)
    }

    /**
     * One-tap reset when tapping a RED expired time:
     * - Time turns from red back to black 00:00
     * - Occupancy resets to "空"
     * - Immediately stops ringing if no other expired rooms remain
     */
    fun onExpiredTimeClicked(roomId: RoomId) {
        alarmScheduler.cancelRoomAlarm(roomId)
        val newState = repository.acknowledgeAndResetExpiredRoom(roomId)
        if (!newState.hasExpiredRooms) {
            soundPlayer.stopAlarm()
        }
        TimerForegroundService.notifyRoomAcknowledged(app)
    }

    fun toggleMute() {
        val nowMuted = repository.toggleMute()
        if (nowMuted) {
            soundPlayer.stopAll()
        }
    }

    fun togglePreviewSound() {
        soundPlayer.togglePreview()
    }

    fun shouldShowFirstLaunchPermissionGuide(): Boolean =
        !repository.hasPromptedNotificationPermission

    fun markNotificationPermissionPrompted() {
        repository.hasPromptedNotificationPermission = true
    }

    fun canScheduleExactAlarms(): Boolean = alarmScheduler.canScheduleExactAlarms()
}
