package com.roomtimer.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RoomModelsTest {

    @Test
    fun upperAndLowerRoomLayoutOrderIsStrict() {
        assertEquals(listOf("101", "105"), RoomId.upperTopRow.map { it.label })
        assertEquals(listOf("102", "106"), RoomId.upperBottomRow.map { it.label })
        assertEquals(listOf("2-1", "2-2", "2-3"), RoomId.lowerRow.map { it.label })
    }

    @Test
    fun formatSecondsFormatsDefaultMinutesAndHoursCleanly() {
        assertEquals("00:00", formatSeconds(0L))
        assertEquals("00:05", formatSeconds(5L))
        assertEquals("30:00", formatSeconds(30 * 60L))
        assertEquals("59:59", formatSeconds(59 * 60L + 59L))
        assertEquals("1:00:00", formatSeconds(60 * 60L))
        assertEquals("1:30:00", formatSeconds(90 * 60L))
        assertEquals("2:00:00", formatSeconds(120 * 60L))
    }

    @Test
    fun roomStateDefaultValuesMatchSpecification() {
        val room = RoomState(RoomId.ROOM_101)
        assertEquals("空", room.occupancy.displayText)
        assertEquals("00:00", room.formattedTime(1_000L))
        assertEquals(false, room.isExpired)
    }
}
