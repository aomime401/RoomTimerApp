package com.roomtimer.app.data

import android.content.Context
import android.content.SharedPreferences
import com.roomtimer.app.model.OccupancyOption
import com.roomtimer.app.model.RoomId
import com.roomtimer.app.model.RoomState
import com.roomtimer.app.model.RoomTimerStatus
import com.roomtimer.app.model.TimerAppState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Thread-safe SharedPreferences-backed repository for all 7 rooms and mute settings.
 * Shared across UI, ForegroundService, and AlarmReceiver within the app process.
 */
class RoomTimerRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _state = MutableStateFlow(loadFromPrefs())
    val state: StateFlow<TimerAppState> = _state.asStateFlow()

    val currentState: TimerAppState
        get() = _state.value

    var hasPromptedNotificationPermission: Boolean
        get() = prefs.getBoolean(KEY_PROMPTED_NOTIF_PERM, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PROMPTED_NOTIF_PERM, value).apply()
        }

    private fun loadFromPrefs(): TimerAppState {
        val rooms = RoomId.entries.associateWith { roomId ->
            val prefix = "room_${roomId.name}_"
            val occupancy = OccupancyOption.fromNameOrDefault(
                prefs.getString("${prefix}occupancy", OccupancyOption.EMPTY.name)
            )
            val status = RoomTimerStatus.fromNameOrDefault(
                prefs.getString("${prefix}status", RoomTimerStatus.IDLE.name)
            )
            val endTimeMillis = prefs.getLong("${prefix}end_time", 0L)
            val pausedRemainingMillis = prefs.getLong("${prefix}paused_remaining", 0L)
            RoomState(
                roomId = roomId,
                occupancy = occupancy,
                status = status,
                endTimeMillis = endTimeMillis,
                pausedRemainingMillis = pausedRemainingMillis
            )
        }
        val isMuted = prefs.getBoolean(KEY_IS_MUTED, false)
        return TimerAppState(rooms = rooms, isMuted = isMuted)
    }

    private fun persistRoom(room: RoomState, immediate: Boolean = false) {
        val prefix = "room_${room.roomId.name}_"
        val editor = prefs.edit()
            .putString("${prefix}occupancy", room.occupancy.name)
            .putString("${prefix}status", room.status.name)
            .putLong("${prefix}end_time", room.endTimeMillis)
            .putLong("${prefix}paused_remaining", room.pausedRemainingMillis)
        if (immediate) editor.commit() else editor.apply()
    }

    private fun updateRoom(
        roomId: RoomId,
        immediate: Boolean = false,
        transform: (RoomState) -> RoomState
    ): RoomState = synchronized(lock) {
        val current = _state.value
        val existing = current.room(roomId)
        val updated = transform(existing)
        persistRoom(updated, immediate = immediate)
        val newRooms = current.rooms.toMutableMap().apply { put(roomId, updated) }
        _state.value = current.copy(rooms = newRooms)
        updated
    }

    fun setOccupancy(roomId: RoomId, occupancy: OccupancyOption): RoomState {
        return updateRoom(roomId) { it.copy(occupancy = occupancy) }
    }

    fun startTimer(roomId: RoomId, durationMillis: Long, nowMillis: Long = System.currentTimeMillis()): RoomState {
        val safeDuration = durationMillis.coerceAtLeast(1_000L)
        val endTime = nowMillis + safeDuration
        return updateRoom(roomId, immediate = true) {
            it.copy(
                status = RoomTimerStatus.RUNNING,
                endTimeMillis = endTime,
                pausedRemainingMillis = 0L
            )
        }
    }

    fun pauseTimer(roomId: RoomId, nowMillis: Long = System.currentTimeMillis()): RoomState {
        return updateRoom(roomId, immediate = true) { room ->
            if (room.status != RoomTimerStatus.RUNNING) return@updateRoom room
            val remaining = (room.endTimeMillis - nowMillis).coerceAtLeast(1_000L)
            room.copy(
                status = RoomTimerStatus.PAUSED,
                endTimeMillis = 0L,
                pausedRemainingMillis = remaining
            )
        }
    }

    fun resumeTimer(roomId: RoomId, nowMillis: Long = System.currentTimeMillis()): RoomState {
        return updateRoom(roomId, immediate = true) { room ->
            if (room.status != RoomTimerStatus.PAUSED) return@updateRoom room
            val remaining = room.pausedRemainingMillis.coerceAtLeast(1_000L)
            room.copy(
                status = RoomTimerStatus.RUNNING,
                endTimeMillis = nowMillis + remaining,
                pausedRemainingMillis = 0L
            )
        }
    }

    /**
     * Resets countdown to 00:00 (IDLE) without changing occupancy (used from Timer Setup dialog).
     */
    fun resetTimerOnly(roomId: RoomId): RoomState {
        return updateRoom(roomId, immediate = true) { room ->
            room.copy(
                status = RoomTimerStatus.IDLE,
                endTimeMillis = 0L,
                pausedRemainingMillis = 0L
            )
        }
    }

    /**
     * Marks a room as EXPIRED if it was running (or explicitly fired by AlarmReceiver).
     * Returns true if the room transitioned into EXPIRED now.
     */
    fun markRoomExpired(roomId: RoomId): Boolean = synchronized(lock) {
        val current = _state.value
        val existing = current.room(roomId)
        if (existing.status == RoomTimerStatus.EXPIRED) return false
        if (existing.status != RoomTimerStatus.RUNNING) return false
        val updated = existing.copy(
            status = RoomTimerStatus.EXPIRED,
            endTimeMillis = 0L,
            pausedRemainingMillis = 0L
        )
        persistRoom(updated, immediate = true)
        val newRooms = current.rooms.toMutableMap().apply { put(roomId, updated) }
        _state.value = current.copy(rooms = newRooms)
        true
    }

    /**
     * One-tap reset on a red expired room:
     * - Resets time back to 00:00 (IDLE / black)
     * - Clears occupancy back to EMPTY ("空")
     * Returns the updated TimerAppState so caller can check if any other expired rooms remain.
     */
    fun acknowledgeAndResetExpiredRoom(roomId: RoomId): TimerAppState = synchronized(lock) {
        val current = _state.value
        val existing = current.room(roomId)
        val updated = existing.copy(
            occupancy = OccupancyOption.EMPTY,
            status = RoomTimerStatus.IDLE,
            endTimeMillis = 0L,
            pausedRemainingMillis = 0L
        )
        persistRoom(updated, immediate = true)
        val newRooms = current.rooms.toMutableMap().apply { put(roomId, updated) }
        val newState = current.copy(rooms = newRooms)
        _state.value = newState
        newState
    }

    /**
     * Checks all RUNNING rooms whose target endTimeMillis has elapsed.
     * Transitions them to EXPIRED and returns the list of rooms that newly expired.
     */
    fun reconcileExpiredRooms(nowMillis: Long = System.currentTimeMillis()): List<RoomId> =
        synchronized(lock) {
            val current = _state.value
            val newlyExpired = mutableListOf<RoomId>()
            val newRooms = current.rooms.toMutableMap()

            for (roomId in RoomId.entries) {
                val room = current.room(roomId)
                if (room.status == RoomTimerStatus.RUNNING && room.endTimeMillis <= nowMillis) {
                    val expiredRoom = room.copy(
                        status = RoomTimerStatus.EXPIRED,
                        endTimeMillis = 0L,
                        pausedRemainingMillis = 0L
                    )
                    persistRoom(expiredRoom, immediate = true)
                    newRooms[roomId] = expiredRoom
                    newlyExpired.add(roomId)
                }
            }

            if (newlyExpired.isNotEmpty()) {
                _state.value = current.copy(rooms = newRooms)
            }
            newlyExpired
        }

    fun toggleMute(): Boolean = synchronized(lock) {
        val current = _state.value
        val newMuted = !current.isMuted
        prefs.edit().putBoolean(KEY_IS_MUTED, newMuted).apply()
        _state.value = current.copy(isMuted = newMuted)
        newMuted
    }

    companion object {
        private const val PREFS_NAME = "room_timer_prefs"
        private const val KEY_IS_MUTED = "is_muted"
        private const val KEY_PROMPTED_NOTIF_PERM = "prompted_notification_permission"
    }
}
