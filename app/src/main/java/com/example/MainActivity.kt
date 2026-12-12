package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.configureAppCheck
import com.example.navigation.SportSkyApp
import com.example.notifications.SportSkyNotificationManager
import com.example.player.LocalEnterPipAction
import com.example.player.LocalIsInPipMode
import com.example.player.LocalSetPipPlaybackActive
import com.example.ui.theme.SportSkyTheme
import com.example.viewmodel.SportSkyViewModel

class MainActivity : ComponentActivity() {

    private var isInPipModeState by mutableStateOf(false)
    private var isPlaybackActiveForPip: Boolean = false
    private var pendingLaunchEventId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase AI calls
        configureAppCheck(this, intent)
        extractNotificationEventId(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        val container = (application as SportSkyApplication).container
        container.notificationManager.ensureChannels()

        setContent {
            LaunchedEffect(Unit) {
                val barStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                window.decorView.setBackgroundColor(0xFFE2E5D3.toInt())
            }

            SportSkyTheme {
                CompositionLocalProvider(
                    LocalIsInPipMode provides isInPipModeState,
                    LocalEnterPipAction provides (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        { enterBroadcastPip() }
                    } else null),
                    LocalSetPipPlaybackActive provides { active ->
                        isPlaybackActiveForPip = active
                    }
                ) {
                    val vm: SportSkyViewModel = viewModel(
                        factory = SportSkyViewModel.Factory(container)
                    )
                    SportSkyApp(
                        viewModel = vm,
                        httpClient = container.httpClient,
                        pendingLaunchEventId = pendingLaunchEventId,
                        onConsumePendingLaunchEvent = { pendingLaunchEventId = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationEventId(intent)
    }

    private fun extractNotificationEventId(intent: Intent?) {
        val eventId = intent?.getStringExtra(SportSkyNotificationManager.EXTRA_EVENT_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        pendingLaunchEventId = eventId
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isPlaybackActiveForPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            enterBroadcastPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun enterBroadcastPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }
}
