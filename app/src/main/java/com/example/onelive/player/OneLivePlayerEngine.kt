package com.example.onelive.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import com.example.onelive.data.ChannelEntity
import com.example.onelive.safety.CrashShield
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale

enum class AspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    RATIO_16_9("16:9")
}

sealed interface PlayerUiState {
    data object Idle : PlayerUiState
    data object Buffering : PlayerUiState
    data class Playing(val isPaused: Boolean) : PlayerUiState
    data class Error(val message: String, val isWebFeed: Boolean = false) : PlayerUiState
}

@OptIn(UnstableApi::class)
class OneLivePlayerEngine(
    context: Context,
    private val httpClient: OkHttpClient,
    private val onChannelOffline: (String, Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CrashShield.safeCoroutineHandler)
    private val trackSelector = DefaultTrackSelector(appContext)

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(2_500, 15_000, 750, 1_500)
        .setBackBuffer(0, false)
        .build()

    private val renderersFactory = DefaultRenderersFactory(appContext)
        .setEnableDecoderFallback(true)

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _state = MutableStateFlow<PlayerUiState>(PlayerUiState.Idle)
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _aspectMode = MutableStateFlow(AspectMode.FIT)
    val aspectMode: StateFlow<AspectMode> = _aspectMode.asStateFlow()

    private val _activeChannel = MutableStateFlow<ChannelEntity?>(null)
    val activeChannel: StateFlow<ChannelEntity?> = _activeChannel.asStateFlow()

    private val _activeSubtitle = MutableStateFlow<String?>(null)
    val activeSubtitle: StateFlow<String?> = _activeSubtitle.asStateFlow()

    private var currentDataSaver: Boolean = false
    private var bufferingWatchdogJob: Job? = null

    private val exoListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _state.value = PlayerUiState.Buffering
                    startBufferingWatchdog()
                }
                Player.STATE_READY -> {
                    cancelBufferingWatchdog()
                    _state.value = PlayerUiState.Playing(isPaused = !exoPlayer.playWhenReady)
                    _activeChannel.value?.let { onChannelOffline(it.id, false) }
                }
                Player.STATE_ENDED -> {
                    cancelBufferingWatchdog()
                    _state.value = PlayerUiState.Error("Stream ended")
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (exoPlayer.playbackState == Player.STATE_READY) {
                cancelBufferingWatchdog()
                _state.value = PlayerUiState.Playing(isPaused = !exoPlayer.playWhenReady)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            cancelBufferingWatchdog()
            _activeChannel.value?.let { onChannelOffline(it.id, true) }
            _state.value = PlayerUiState.Error(error.localizedMessage ?: "Playback failed")
        }
    }

    init {
        exoPlayer.addListener(exoListener)
    }

    fun applyDataSaver(enabled: Boolean) {
        currentDataSaver = enabled
        runCatching {
            trackSelector.parameters = trackSelector.buildUponParameters()
                .apply {
                    if (enabled) {
                        setMaxVideoSize(854, 480)
                        setMaxVideoBitrate(1_200_000)
                    } else {
                        clearVideoSizeConstraints()
                        setMaxVideoBitrate(Int.MAX_VALUE)
                    }
                }
                .build()
        }
    }

    fun cycleAspectMode() {
        _aspectMode.value = when (_aspectMode.value) {
            AspectMode.FIT -> AspectMode.FILL
            AspectMode.FILL -> AspectMode.RATIO_16_9
            AspectMode.RATIO_16_9 -> AspectMode.FIT
        }
    }

    fun playChannel(
        channel: ChannelEntity,
        subtitle: String?,
        dataSaver: Boolean,
        forceRestart: Boolean = false
    ) {
        if (channel.isWebFeed) {
            cancelBufferingWatchdog()
            stopExoOnly()
            _activeChannel.value = channel
            _activeSubtitle.value = subtitle
            _state.value = PlayerUiState.Error(
                message = "This channel links to a web page (YouTube/Dailymotion).",
                isWebFeed = true
            )
            return
        }

        if (!forceRestart && _activeChannel.value?.id == channel.id && _state.value !is PlayerUiState.Error) {
            _activeSubtitle.value = subtitle
            applyDataSaver(dataSaver)
            return
        }

        _activeChannel.value = channel
        _activeSubtitle.value = subtitle
        currentDataSaver = dataSaver
        applyDataSaver(dataSaver)
        startExoStream(channel)
    }

    fun retry() {
        val ch = _activeChannel.value ?: return
        playChannel(
            channel = ch,
            subtitle = _activeSubtitle.value,
            dataSaver = currentDataSaver,
            forceRestart = true
        )
    }

    fun togglePlayPause() {
        runCatching {
            val nextPlay = !exoPlayer.playWhenReady
            exoPlayer.playWhenReady = nextPlay
            _state.value = PlayerUiState.Playing(isPaused = !nextPlay)
        }
    }

    fun pauseIfPlaying() {
        runCatching {
            if (exoPlayer.playWhenReady) {
                exoPlayer.playWhenReady = false
                if (_state.value is PlayerUiState.Playing) {
                    _state.value = PlayerUiState.Playing(isPaused = true)
                }
            }
        }
    }

    fun stopPlayback() {
        cancelBufferingWatchdog()
        _activeChannel.value = null
        _activeSubtitle.value = null
        stopExoOnly()
        _state.value = PlayerUiState.Idle
    }

    fun release() {
        stopPlayback()
        scope.cancel()
        runCatching {
            exoPlayer.removeListener(exoListener)
            exoPlayer.release()
        }
    }

    private fun startBufferingWatchdog() {
        cancelBufferingWatchdog()
        bufferingWatchdogJob = scope.launch {
            delay(14_000L)
            if (_state.value !is PlayerUiState.Buffering) return@launch
            val ch = _activeChannel.value ?: return@launch
            stopExoOnly()
            onChannelOffline(ch.id, true)
            _state.value = PlayerUiState.Error("Stream timed out — tap Retry or switch channel")
        }
    }

    private fun cancelBufferingWatchdog() {
        bufferingWatchdogJob?.cancel()
        bufferingWatchdogJob = null
    }

    private fun stopExoOnly() {
        runCatching {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
    }

    private fun startExoStream(channel: ChannelEntity) {
        _state.value = PlayerUiState.Buffering
        startBufferingWatchdog()

        runCatching {
            val headers = LinkedHashMap<String, String>(channel.decodeHeaders())
            headers.putIfAbsent("User-Agent", "OneLive/1.0 (Android; ExoPlayer)")

            val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
                .setDefaultRequestProperties(headers)
            val extractorsFactory = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)

            val lowerUrl = channel.streamUrl.lowercase(Locale.US)
            val itemBuilder = MediaItem.Builder().setUri(Uri.parse(channel.streamUrl))
            when {
                lowerUrl.contains(".m3u8") || lowerUrl.contains("/hls/") ->
                    itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                lowerUrl.contains(".mpd") ->
                    itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            }

            exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(itemBuilder.build()))
            exoPlayer.playWhenReady = true
            exoPlayer.prepare()
        }.onFailure { err ->
            cancelBufferingWatchdog()
            _state.value = PlayerUiState.Error(err.localizedMessage ?: "Failed to open stream")
        }
    }
}
