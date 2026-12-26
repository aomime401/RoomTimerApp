package com.roomtimer.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.roomtimer.app.ui.RoomTimerScreen
import com.roomtimer.app.ui.RoomTimerViewModel
import com.roomtimer.app.ui.theme.RoomTimerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RoomTimerViewModel by viewModels()

    private var hasNotificationPermission by mutableStateOf(true)
    private var showPermissionGuideDialog by mutableStateOf(false)

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasNotificationPermission = granted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
            showPermissionGuideDialog = false
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.WHITE,
                android.graphics.Color.WHITE
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.WHITE,
                android.graphics.Color.WHITE
            )
        )

        refreshNotificationPermissionState()
        if (!hasNotificationPermission && viewModel.shouldShowFirstLaunchPermissionGuide()) {
            showPermissionGuideDialog = true
        }

        setContent {
            RoomTimerTheme {
                val appState by viewModel.appState.collectAsState()
                val nowMillis by viewModel.nowMillis.collectAsState()
                val isPreviewPlaying by viewModel.isPreviewPlaying.collectAsState()

                RoomTimerScreen(
                    appState = appState,
                    nowMillis = nowMillis,
                    isPreviewPlaying = isPreviewPlaying,
                    hasNotificationPermission = hasNotificationPermission,
                    showPermissionGuideDialog = showPermissionGuideDialog,
                    onDismissPermissionGuide = {
                        viewModel.markNotificationPermissionPrompted()
                        showPermissionGuideDialog = false
                    },
                    onRequestNotificationPermission = {
                        viewModel.markNotificationPermissionPrompted()
                        showPermissionGuideDialog = false
                        requestNotificationPermissionIfNeeded()
                    },
                    onOpenNotificationSettings = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                        ) {
                            requestNotificationPermissionIfNeeded()
                        } else {
                            openAppNotificationSettings()
                        }
                    },
                    onSelectOccupancy = viewModel::setOccupancy,
                    onStartTimer = viewModel::startTimer,
                    onPauseTimer = viewModel::pauseTimer,
                    onResumeTimer = viewModel::resumeTimer,
                    onResetTimerOnly = viewModel::resetTimerOnly,
                    onExpiredTimeClick = viewModel::onExpiredTimeClicked,
                    onToggleMute = viewModel::toggleMute,
                    onTogglePreviewSound = viewModel::togglePreviewSound
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshNotificationPermissionState()
        viewModel.onForegroundResumed()
    }

    private fun refreshNotificationPermissionState() {
        hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        startActivity(intent)
    }
}
