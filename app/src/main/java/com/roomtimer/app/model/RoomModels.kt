package com.roomtimer.app.model

enum class RoomId(
    val label: String,
    val requestCode: Int,
    val isUpperGrid: Boolean
) {
    ROOM_101("101", 1001, true),
    ROOM_105("105", 1002, true),
    ROOM_102("102", 1003, true),
    ROOM_106("106", 1004, true),
    ROOM_2_1("2-1", 1005, false),
    ROOM_2_2("2-2", 1006, false),
    ROOM_2_3("2-3", 1007, false);

    companion object {
        // Strict upper 2x2 order: Top-Left 101, Top-Right 105, Bottom-Left 102, Bottom-Right 106
        val upperTopRow = listOf(ROOM_101, ROOM_105)
        val upperBottomRow = listOf(ROOM_102, ROOM_106)

        // Strict lower 3 vertical rectangles left-to-right: 2-1, 2-2, 2-3
        val lowerRow = listOf(ROOM_2_1, ROOM_2_2, ROOM_2_3)

        fun fromNameOrNull(name: String?): RoomId? = entries.firstOrNull { it.name == name }
    }
}

enum class OccupancyOption(val displayText: String) {
    EMPTY("空"),
    ONE("1人"),
    TWO("2人"),
    THREE("3人"),
    FOUR("4人");

    companion object {
        fun fromNameOrDefault(name: String?): OccupancyOption =
            entries.firstOrNull { it.name == name } ?: EMPTY
    }
}

enum class RoomTimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    EXPIRED;

    companion object {
        fun fromNameOrDefault(name: String?): RoomTimerStatus =
            entries.firstOrNull { it.name == name } ?: IDLE
    }
}

data class RoomState(
    val roomId: RoomId,
    val occupancy: OccupancyOption = OccupancyOption.EMPTY,
    val status: RoomTimerStatus = RoomTimerStatus.IDLE,
    val endTimeMillis: Long = 0L,
    val pausedRemainingMillis: Long = 0L
) {
    val isExpired: Boolean
        get() = status == RoomTimerStatus.EXPIRED

    val isRunning: Boolean
        get() = status == RoomTimerStatus.RUNNING

    val isPaused: Boolean
        get() = status == RoomTimerStatus.PAUSED

    fun remainingMillis(nowMillis: Long): Long = when (status) {
        RoomTimerStatus.RUNNING -> (endTimeMillis - nowMillis).coerceAtLeast(0L)
        RoomTimerStatus.PAUSED -> pausedRemainingMillis.coerceAtLeast(0L)
        RoomTimerStatus.IDLE, RoomTimerStatus.EXPIRED -> 0L
    }

    fun formattedTime(nowMillis: Long): String {
        val remMs = remainingMillis(nowMillis)
        if (remMs <= 0L) return "00:00"
        val totalSeconds = (remMs + 999L) / 1000L
        return formatSeconds(totalSeconds)
    }
}

data class TimerAppState(
    val rooms: Map<RoomId, RoomState> = RoomId.entries.associateWith { RoomState(it) },
    val isMuted: Boolean = false
) {
    fun room(id: RoomId): RoomState = rooms[id] ?: RoomState(id)

    val hasRunningRooms: Boolean
        get() = rooms.values.any { it.isRunning }

    val hasExpiredRooms: Boolean
        get() = rooms.values.any { it.isExpired }

    val expiredRoomLabels: List<String>
        get() = RoomId.entries.mapNotNull { id ->
            rooms[id]?.takeIf { it.isExpired }?.roomId?.label
        }

    val runningRooms: List<RoomState>
        get() = RoomId.entries.mapNotNull { id ->
            rooms[id]?.takeIf { it.isRunning }
        }
}

fun formatSeconds(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "00:00"
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
