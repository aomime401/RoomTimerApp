package com.roomtimer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roomtimer.app.model.OccupancyOption
import com.roomtimer.app.model.RoomId
import com.roomtimer.app.model.RoomState
import com.roomtimer.app.model.TimerAppState
import com.roomtimer.app.ui.theme.AlertRed
import com.roomtimer.app.ui.theme.AlertRedTint
import com.roomtimer.app.ui.theme.MutedGray
import com.roomtimer.app.ui.theme.PureBlack
import com.roomtimer.app.ui.theme.PureWhite
import com.roomtimer.app.ui.theme.SoftSurface

@Composable
fun RoomTimerScreen(
    appState: TimerAppState,
    nowMillis: Long,
    isPreviewPlaying: Boolean,
    hasNotificationPermission: Boolean,
    showPermissionGuideDialog: Boolean,
    onDismissPermissionGuide: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSelectOccupancy: (RoomId, OccupancyOption) -> Unit,
    onStartTimer: (RoomId, Long) -> Unit,
    onPauseTimer: (RoomId) -> Unit,
    onResumeTimer: (RoomId) -> Unit,
    onResetTimerOnly: (RoomId) -> Unit,
    onExpiredTimeClick: (RoomId) -> Unit,
    onToggleMute: () -> Unit,
    onTogglePreviewSound: () -> Unit
) {
    var occupancyDialogRoom by remember { mutableStateOf<RoomId?>(null) }
    var timerDialogRoom by remember { mutableStateOf<RoomId?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureWhite)
            .systemBarsPadding()
    ) {
        TopToolbar(
            isMuted = appState.isMuted,
            isPreviewPlaying = isPreviewPlaying,
            onToggleMute = onToggleMute,
            onTogglePreviewSound = onTogglePreviewSound
        )

        if (!hasNotificationPermission) {
            NotificationPermissionStrip(
                onClick = onOpenNotificationSettings
            )
        }

        // Single-page non-scrolling layout filling remaining viewport cleanly
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // UPPER HALF: Strict 2x2 Square Grid
            // Row 1: Top-Left 101, Top-Right 105
            // Row 2: Bottom-Left 102, Bottom-Right 106
            Column(
                modifier = Modifier
                    .weight(1.22f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RoomId.upperTopRow.forEach { roomId ->
                        RoomBlock(
                            room = appState.room(roomId),
                            nowMillis = nowMillis,
                            isSquareBox = true,
                            onTimeClick = { room ->
                                if (room.isExpired) {
                                    onExpiredTimeClick(room.roomId)
                                } else {
                                    timerDialogRoom = room.roomId
                                }
                            },
                            onBoxClick = { room ->
                                occupancyDialogRoom = room.roomId
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RoomId.upperBottomRow.forEach { roomId ->
                        RoomBlock(
                            room = appState.room(roomId),
                            nowMillis = nowMillis,
                            isSquareBox = true,
                            onTimeClick = { room ->
                                if (room.isExpired) {
                                    onExpiredTimeClick(room.roomId)
                                } else {
                                    timerDialogRoom = room.roomId
                                }
                            },
                            onBoxClick = { room ->
                                occupancyDialogRoom = room.roomId
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.5.dp, color = PureBlack.copy(alpha = 0.2f))

            // LOWER HALF: 3 Vertical Rectangles Side-by-Side (Left to Right: 2-1, 2-2, 2-3)
            Row(
                modifier = Modifier
                    .weight(0.78f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RoomId.lowerRow.forEach { roomId ->
                    RoomBlock(
                        room = appState.room(roomId),
                        nowMillis = nowMillis,
                        isSquareBox = false,
                        onTimeClick = { room ->
                            if (room.isExpired) {
                                onExpiredTimeClick(room.roomId)
                            } else {
                                timerDialogRoom = room.roomId
                            }
                        },
                        onBoxClick = { room ->
                            occupancyDialogRoom = room.roomId
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

    // Occupancy selection dialog
    occupancyDialogRoom?.let { targetRoomId ->
        val roomState = appState.room(targetRoomId)
        OccupancyPickerDialog(
            room = roomState,
            onDismiss = { occupancyDialogRoom = null },
            onSelect = { option ->
                onSelectOccupancy(targetRoomId, option)
                occupancyDialogRoom = null
            }
        )
    }

    // Timer configuration dialog (only for non-expired rooms)
    timerDialogRoom?.let { targetRoomId ->
        val roomState = appState.room(targetRoomId)
        if (roomState.isExpired) {
            timerDialogRoom = null
        } else {
            TimerSetupDialog(
                room = roomState,
                nowMillis = nowMillis,
                onDismiss = { timerDialogRoom = null },
                onStartDuration = { durationMs ->
                    onStartTimer(targetRoomId, durationMs)
                    timerDialogRoom = null
                },
                onPause = {
                    onPauseTimer(targetRoomId)
                    timerDialogRoom = null
                },
                onResume = {
                    onResumeTimer(targetRoomId)
                    timerDialogRoom = null
                },
                onReset = {
                    onResetTimerOnly(targetRoomId)
                    timerDialogRoom = null
                }
            )
        }
    }

    // First-launch notification permission guidance dialog
    if (showPermissionGuideDialog) {
        NotificationPermissionGuideDialog(
            onConfirm = onRequestNotificationPermission,
            onDismiss = onDismissPermissionGuide
        )
    }
}

@Composable
private fun TopToolbar(
    isMuted: Boolean,
    isPreviewPlaying: Boolean,
    onToggleMute: () -> Unit,
    onTogglePreviewSound: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "房間計時系統",
                color = PureBlack,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Test Alarm Sound button
                OutlinedButton(
                    onClick = onTogglePreviewSound,
                    border = BorderStroke(
                        width = 1.8.dp,
                        color = if (isPreviewPlaying) AlertRed else PureBlack
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isPreviewPlaying) AlertRedTint else PureWhite,
                        contentColor = if (isPreviewPlaying) AlertRed else PureBlack
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Default.Stop else Icons.Default.NotificationsActive,
                        contentDescription = "試聽提示音",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPreviewPlaying) "停止試聽" else "試聽提示音",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                // Mute Toggle button
                Button(
                    onClick = onToggleMute,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMuted) PureBlack else PureWhite,
                        contentColor = if (isMuted) PureWhite else PureBlack
                    ),
                    border = BorderStroke(1.8.dp, PureBlack),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(
                        imageVector = if (isMuted) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = "靜音切換",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isMuted) "已靜音" else "靜音切換",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        HorizontalDivider(thickness = 2.dp, color = PureBlack)
    }
}

@Composable
private fun NotificationPermissionStrip(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SoftSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "未開啟通知權限，背景倒數提醒可能無法顯示",
            color = AlertRed,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "前往設定",
            color = PureBlack,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
    HorizontalDivider(thickness = 1.dp, color = PureBlack.copy(alpha = 0.15f))
}

@Composable
private fun RoomBlock(
    room: RoomState,
    nowMillis: Long,
    isSquareBox: Boolean,
    onTimeClick: (RoomState) -> Unit,
    onBoxClick: (RoomState) -> Unit,
    modifier: Modifier = Modifier
) {
    val timeText = room.formattedTime(nowMillis)
    val isExpired = room.isExpired
    val timeColor = if (isExpired) AlertRed else PureBlack
    val borderColor = if (isExpired) AlertRed else PureBlack
    val borderWidth = if (isExpired) 4.dp else 2.5.dp
    val boxBackground = if (isExpired) AlertRedTint else PureWhite
    val timeFontSize = if (isSquareBox) 23.sp else 19.sp
    val occupancyFontSize = if (isSquareBox) 28.sp else 24.sp
    val roomLabelFontSize = if (isSquareBox) 18.sp else 17.sp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // TOP: Countdown Time (clickable: opens timer setup if normal; one-tap reset if red/expired)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onTimeClick(room) }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = timeText,
                style = TextStyle(
                    color = timeColor,
                    fontSize = timeFontSize,
                    fontWeight = FontWeight.Black,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false
            )
            if (room.isPaused) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "暫停",
                    color = MutedGray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // CENTER: Occupancy Box (Square for upper 2x2, Vertical Rectangle for lower 3)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val boxModifier = if (isSquareBox) {
                val side = minOf(maxWidth, maxHeight)
                Modifier.size(side)
            } else {
                Modifier.fillMaxSize()
            }

            Box(
                modifier = boxModifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(boxBackground)
                    .border(
                        width = borderWidth,
                        color = borderColor,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onBoxClick(room) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = room.occupancy.displayText,
                    color = if (room.occupancy == OccupancyOption.EMPTY) {
                        if (isExpired) AlertRed else MutedGray
                    } else {
                        if (isExpired) AlertRed else PureBlack
                    },
                    fontSize = occupancyFontSize,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // BOTTOM: Room Number
        Text(
            text = room.roomId.label,
            color = if (isExpired) AlertRed else PureBlack,
            fontSize = roomLabelFontSize,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun OccupancyPickerDialog(
    room: RoomState,
    onDismiss: () -> Unit,
    onSelect: (OccupancyOption) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Text(
                text = "房間 ${room.roomId.label} － 選擇人數",
                color = PureBlack,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OccupancyOption.entries.forEach { option ->
                    val selected = room.occupancy == option
                    Button(
                        onClick = { onSelect(option) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) PureBlack else PureWhite,
                            contentColor = if (selected) PureWhite else PureBlack
                        ),
                        border = BorderStroke(2.dp, PureBlack)
                    ) {
                        Text(
                            text = option.displayText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = PureBlack, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun TimerSetupDialog(
    room: RoomState,
    nowMillis: Long,
    onDismiss: () -> Unit,
    onStartDuration: (Long) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReset: () -> Unit
) {
    var hoursText by remember { mutableStateOf("0") }
    var minutesText by remember { mutableStateOf("60") }
    var secondsText by remember { mutableStateOf("0") }

    val parsedHours = hoursText.toLongOrNull()?.coerceIn(0L, 99L) ?: 0L
    val parsedMinutes = minutesText.toLongOrNull()?.coerceIn(0L, 599L) ?: 0L
    val parsedSeconds = secondsText.toLongOrNull()?.coerceIn(0L, 59L) ?: 0L
    val customTotalMillis = ((parsedHours * 3600L) + (parsedMinutes * 60L) + parsedSeconds) * 1000L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "房間 ${room.roomId.label} 計時設定",
                    color = PureBlack,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp
                )
                Text(
                    text = room.formattedTime(nowMillis),
                    style = TextStyle(
                        color = PureBlack,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Quick Presets (including 5s test, 30m, 60m, 90m, 120m)
                Text(
                    text = "常用倒數快捷",
                    color = PureBlack,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                val presetsRow1 = listOf(
                    "5秒測試" to 5_000L,
                    "30分" to 30 * 60_000L,
                    "60分" to 60 * 60_000L
                )
                val presetsRow2 = listOf(
                    "90分" to 90 * 60_000L,
                    "120分" to 120 * 60_000L
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presetsRow1.forEach { (label, durationMs) ->
                            PresetButton(
                                label = label,
                                onClick = { onStartDuration(durationMs) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presetsRow2.forEach { (label, durationMs) ->
                            PresetButton(
                                label = label,
                                onClick = { onStartDuration(durationMs) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = PureBlack.copy(alpha = 0.2f))

                // Custom Hour / Minute / Second inputs
                Text(
                    text = "自訂倒數（時 / 分 / 秒）",
                    color = PureBlack,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeUnitInput(
                        label = "時",
                        value = hoursText,
                        onValueChange = { hoursText = it.filter(Char::isDigit).take(2) },
                        modifier = Modifier.weight(1f)
                    )
                    TimeUnitInput(
                        label = "分",
                        value = minutesText,
                        onValueChange = { minutesText = it.filter(Char::isDigit).take(3) },
                        modifier = Modifier.weight(1f)
                    )
                    TimeUnitInput(
                        label = "秒",
                        value = secondsText,
                        onValueChange = { secondsText = it.filter(Char::isDigit).take(2) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = { onStartDuration(customTotalMillis) },
                    enabled = customTotalMillis > 0L,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PureBlack,
                        contentColor = PureWhite
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("開始自訂計時", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                // Pause / Resume and Reset Time controls
                HorizontalDivider(thickness = 1.dp, color = PureBlack.copy(alpha = 0.2f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (room.isRunning) {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.8.dp, PureBlack),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureBlack)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("暫停", fontWeight = FontWeight.Bold)
                        }
                    } else if (room.isPaused) {
                        Button(
                            onClick = onResume,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PureBlack,
                                contentColor = PureWhite
                            )
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("繼續", fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = onReset,
                        enabled = room.isRunning || room.isPaused,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.8.dp,
                            if (room.isRunning || room.isPaused) AlertRed else MutedGray
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AlertRed,
                            disabledContentColor = MutedGray
                        )
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("重設時間", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉", color = PureBlack, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun PresetButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(42.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.8.dp, PureBlack),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = PureWhite,
            contentColor = PureBlack
        ),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun TimeUnitInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = TextStyle(
            color = PureBlack,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            fontFeatureSettings = "tnum"
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PureBlack,
            unfocusedBorderColor = PureBlack,
            focusedLabelColor = PureBlack,
            unfocusedLabelColor = MutedGray,
            cursorColor = PureBlack
        ),
        modifier = modifier
    )
}

@Composable
private fun NotificationPermissionGuideDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        title = {
            Text(
                text = "開啟背景倒數通知權限",
                color = PureBlack,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp
            )
        },
        text = {
            Text(
                text = "為了讓房間倒數在背景或鎖定螢幕時持續顯示狀態列通知，並於時間歸零時準時喚醒響鈴，請允許本 App 傳送通知。",
                color = PureBlack,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureBlack,
                    contentColor = PureWhite
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("允許通知", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("稍後設定", color = MutedGray, fontWeight = FontWeight.Bold)
            }
        }
    )
}
