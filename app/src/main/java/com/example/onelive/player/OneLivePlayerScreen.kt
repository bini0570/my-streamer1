package com.example.onelive.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.onelive.data.ChannelEntity
import com.example.onelive.data.PreferredEngine
import com.example.onelive.ui.components.ChannelLogo
import com.example.onelive.ui.components.LivePulseDot
import com.example.onelive.ui.theme.CobaltPrimary
import com.example.onelive.ui.theme.DeckBackground
import com.example.onelive.ui.theme.DeckBorder
import com.example.onelive.ui.theme.DeckElevated
import com.example.onelive.ui.theme.DeckSurface
import com.example.onelive.ui.theme.LiveCrimson
import com.example.onelive.ui.theme.SignalEmerald
import com.example.onelive.ui.theme.StarAmber
import com.example.onelive.ui.theme.TextPrimary
import com.example.onelive.ui.theme.TextSecondary
import com.example.onelive.ui.theme.deckBorder
import kotlinx.coroutines.delay
import org.videolan.libvlc.util.VLCVideoLayout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneLivePlayerScreen(
    initialChannelId: String,
    matchTitleSubtitle: String?,
    matchId: String?,
    channels: List<ChannelEntity>,
    preferredEngine: PreferredEngine,
    dataSaverEnabled: Boolean,
    isInPipMode: Boolean,
    playerEngine: OneLivePlayerEngine,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onSessionUpdated: (MiniPlayerSession?) -> Unit,
    onEnterPip: () -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var currentChannelId by remember(initialChannelId) { mutableStateOf(initialChannelId) }
    val channel = remember(currentChannelId, channels) {
        channels.firstOrNull { it.id == currentChannelId } ?: channels.firstOrNull()
    }
    val channelIndex = remember(channel, channels) {
        if (channel == null) -1 else channels.indexOfFirst { it.id == channel.id }
    }

    val playerState by playerEngine.state.collectAsState()
    val activeEngine by playerEngine.activeEngine.collectAsState()
    val aspectMode by playerEngine.aspectMode.collectAsState()

    var showControls by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showChannelDrawer by remember { mutableStateOf(false) }

    LaunchedEffect(channel?.id, preferredEngine, dataSaverEnabled) {
        val ch = channel ?: return@LaunchedEffect
        playerEngine.playChannel(
            channel = ch,
            preferredEngine = preferredEngine,
            dataSaver = dataSaverEnabled
        )
        onSessionUpdated(
            MiniPlayerSession(
                channelId = ch.id,
                matchId = matchId,
                title = ch.name,
                subtitle = matchTitleSubtitle ?: ch.groupTitle,
                logoUrl = ch.logoUrl,
                isLive = true
            )
        )
    }

    LaunchedEffect(showControls, playerState) {
        if (showControls && playerState is PlayerUiState.Playing && !showChannelDrawer) {
            delay(4_000L)
            showControls = false
        }
    }

    DisposableEffect(isFullscreen) {
        onFullscreenChanged(isFullscreen)
        if (activity != null) {
            activity.requestedOrientation = if (isFullscreen) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.let { controller ->
                    if (isFullscreen) {
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    } else {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
        }
        onDispose {
            if (isFullscreen) {
                onFullscreenChanged(false)
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!isInPipMode) showControls = !showControls
            }
            .testTag("onelive_player_screen")
    ) {
        // ExoPlayer Video Surface
        AndroidView(
            factory = { ctx ->
                val view = LayoutInflater.from(ctx).inflate(R.layout.view_exo_surface, null, false) as PlayerView
                view.player = playerEngine.exoPlayer
                view
            },
            update = { view ->
                view.visibility = if (activeEngine == VideoEngine.EXO) View.VISIBLE else View.GONE
                view.resizeMode = when (aspectMode) {
                    AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    AspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
                if (view.player !== playerEngine.exoPlayer) {
                    view.player = playerEngine.exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // LibVLC Video Surface
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).also { layout ->
                    playerEngine.attachVlcLayout(layout)
                }
            },
            update = { layout ->
                playerEngine.attachVlcLayout(layout)
                layout.visibility = if (activeEngine == VideoEngine.VLC) View.VISIBLE else View.GONE
            },
            modifier = Modifier.fillMaxSize()
        )

        // Buffering / Error State Overlay
        when (val st = playerState) {
            is PlayerUiState.Buffering -> {
                CircularProgressIndicator(
                    color = SignalEmerald,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .align(Alignment.Center)
                )
            }
            is PlayerUiState.Error -> {
                Surface(
                    color = DeckSurface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    border = deckBorder(LiveCrimson),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Text(
                            text = st.message,
                            style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { playerEngine.retry() },
                                colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                            Button(
                                onClick = { playerEngine.switchEngine() },
                                colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = Color(0xFF041A0E))
                            ) {
                                Text(if (activeEngine == VideoEngine.EXO) "Switch to VLC" else "Switch to EXO")
                            }
                        }
                    }
                }
            }
            else -> Unit
        }

        // Studio Player HUD Controls
        AnimatedVisibility(
            visible = showControls && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.80f)
                            )
                        )
                    )
            ) {
                // Top Telemetry Control Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("player_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    if (channel != null) {
                        ChannelLogo(
                            logoUrl = channel.logoUrl,
                            name = channel.name,
                            size = 34.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LivePulseDot(size = 6.dp, color = LiveCrimson)
                                Text(
                                    text = channel.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = matchTitleSubtitle ?: channel.groupTitle,
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // 1-Tap Engine Switcher Pill
                        Surface(
                            onClick = { playerEngine.switchEngine() },
                            color = if (activeEngine == VideoEngine.VLC) SignalEmerald else CobaltPrimary,
                            shape = CircleShape,
                            modifier = Modifier.testTag("player_engine_toggle")
                        ) {
                            Text(
                                text = if (activeEngine == VideoEngine.VLC) "VLC" else "EXO",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (activeEngine == VideoEngine.VLC) Color(0xFF041A0E) else Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }

                        IconButton(onClick = { onToggleFavorite(channel) }) {
                            Icon(
                                imageVector = if (channel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = "Favorite",
                                tint = if (channel.isFavorite) StarAmber else Color.White
                            )
                        }
                        IconButton(onClick = onEnterPip) {
                            Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                        }
                    }
                }

                // Bottom Zapping & Playback Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .align(Alignment.BottomCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            enabled = channelIndex > 0,
                            onClick = {
                                if (channelIndex > 0) currentChannelId = channels[channelIndex - 1].id
                            }
                        ) {
                            Icon(
                                Icons.Filled.SkipPrevious,
                                contentDescription = "Previous channel",
                                tint = if (channelIndex > 0) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                        Surface(
                            onClick = { playerEngine.togglePlayPause() },
                            color = SignalEmerald,
                            shape = CircleShape,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val paused = (playerState as? PlayerUiState.Playing)?.isPaused == true
                                Icon(
                                    imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = "Play/Pause",
                                    tint = Color(0xFF041A0E),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        IconButton(
                            enabled = channelIndex in 0 until channels.lastIndex,
                            onClick = {
                                if (channelIndex in 0 until channels.lastIndex) {
                                    currentChannelId = channels[channelIndex + 1].id
                                }
                            }
                        ) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = "Next channel",
                                tint = if (channelIndex in 0 until channels.lastIndex) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { playerEngine.cycleAspectMode() },
                            color = DeckElevated.copy(alpha = 0.85f),
                            shape = CircleShape,
                            border = BorderStroke(0.75.dp, DeckBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Text(
                                    text = aspectMode.label,
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        Surface(
                            onClick = { showChannelDrawer = true },
                            color = DeckElevated.copy(alpha = 0.85f),
                            shape = CircleShape,
                            border = BorderStroke(0.75.dp, DeckBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = SignalEmerald, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Channels",
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        IconButton(onClick = { isFullscreen = !isFullscreen }) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = "Fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Quick Channel Switcher Sheet inside Player
        if (showChannelDrawer) {
            ModalBottomSheet(
                onDismissRequest = { showChannelDrawer = false },
                containerColor = DeckSurface,
                contentColor = TextPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Switch Channel (${channels.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        IconButton(onClick = { showChannelDrawer = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(channels.take(120), key = { it.id }) { ch ->
                            val selected = ch.id == channel?.id
                            Surface(
                                onClick = {
                                    currentChannelId = ch.id
                                    showChannelDrawer = false
                                },
                                color = if (selected) CobaltPrimary.copy(alpha = 0.22f) else DeckElevated,
                                shape = RoundedCornerShape(14.dp),
                                border = deckBorder(if (selected) CobaltPrimary else null)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ChannelLogo(logoUrl = ch.logoUrl, name = ch.name, size = 34.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ch.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ch.groupTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1
                                        )
                                    }
                                    if (selected) {
                                        Text(
                                            text = "PLAYING",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = SignalEmerald,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
