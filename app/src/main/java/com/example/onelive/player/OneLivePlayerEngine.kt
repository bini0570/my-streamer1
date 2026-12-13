package com.example.onelive.player

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.onelive.data.ChannelEntity
import com.example.onelive.data.PreferredEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer as VlcMediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

enum class VideoEngine { EXO, VLC }

enum class AspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    RATIO_16_9("16:9")
}

sealed interface PlayerUiState {
    data object Idle : PlayerUiState
    data object Buffering : PlayerUiState
    data class Playing(val isPaused: Boolean) : PlayerUiState
    data class Error(val message: String) : PlayerUiState
}

data class MiniPlayerSession(
    val channelId: String,
    val matchId: String? = null,
    val title: String,
    val subtitle: String,
    val logoUrl: String? = null,
    val isLive: Boolean = true
)

@OptIn(UnstableApi::class)
class OneLivePlayerEngine(
    context: Context,
    private val httpClient: OkHttpClient,
    private val onChannelOffline: (String, Boolean) -> Unit
) {
    private val appContext = context.applicationContext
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

    private val _activeEngine = MutableStateFlow(VideoEngine.EXO)
    val activeEngine: StateFlow<VideoEngine> = _activeEngine.asStateFlow()

    private val _aspectMode = MutableStateFlow(AspectMode.FIT)
    val aspectMode: StateFlow<AspectMode> = _aspectMode.asStateFlow()

    private var libVlc: LibVLC? = null
    private var vlcPlayer: VlcMediaPlayer? = null
    private var vlcLayoutRef: VLCVideoLayout? = null
    private var currentChannel: ChannelEntity? = null
    private var currentDataSaver: Boolean = false
    private var triedFallbackForCurrent: Boolean = false
    private var isPausedState: Boolean = false

    private val exoListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (_activeEngine.value != VideoEngine.EXO) return
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.value = PlayerUiState.Buffering
                Player.STATE_READY -> {
                    _state.value = PlayerUiState.Playing(isPaused = !exoPlayer.playWhenReady)
                    currentChannel?.let { onChannelOffline(it.id, false) }
                }
                Player.STATE_ENDED -> _state.value = PlayerUiState.Error("Stream ended")
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (_activeEngine.value != VideoEngine.EXO) return
            if (exoPlayer.playbackState == Player.STATE_READY) {
                isPausedState = !exoPlayer.playWhenReady
                _state.value = PlayerUiState.Playing(isPaused = isPausedState)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (_activeEngine.value != VideoEngine.EXO) return
            val ch = currentChannel
            if (ch != null && !triedFallbackForCurrent) {
                triedFallbackForCurrent = true
                playWithVlc(ch)
            } else {
                ch?.let { onChannelOffline(it.id, true) }
                _state.value = PlayerUiState.Error(error.localizedMessage ?: "Playback failed")
            }
        }
    }

    init {
        exoPlayer.addListener(exoListener)
    }

    fun hasActiveSession(): Boolean {
        return currentChannel != null && _state.value !is PlayerUiState.Idle && _state.value !is PlayerUiState.Error
    }

    fun attachVlcLayout(layout: VLCVideoLayout?) {
        vlcLayoutRef = layout
        val vp = vlcPlayer ?: return
        if (layout != null && _activeEngine.value == VideoEngine.VLC) {
            runCatching {
                vp.detachViews()
                vp.attachViews(layout, null, false, false)
            }
            layout.visibility = View.VISIBLE
        }
    }

    fun applyDataSaver(enabled: Boolean) {
        currentDataSaver = enabled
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

    fun cycleAspectMode() {
        val next = when (_aspectMode.value) {
            AspectMode.FIT -> AspectMode.FILL
            AspectMode.FILL -> AspectMode.RATIO_16_9
            AspectMode.RATIO_16_9 -> AspectMode.FIT
        }
        _aspectMode.value = next
    }

    fun playChannel(
        channel: ChannelEntity,
        preferredEngine: PreferredEngine,
        dataSaver: Boolean,
        forceRestart: Boolean = false
    ) {
        if (!forceRestart && currentChannel?.id == channel.id && hasActiveSession()) {
            applyDataSaver(dataSaver)
            return
        }
        currentChannel = channel
        currentDataSaver = dataSaver
        triedFallbackForCurrent = false
        isPausedState = false
        applyDataSaver(dataSaver)

        val useVlc = when (preferredEngine) {
            PreferredEngine.VLC -> true
            PreferredEngine.EXO -> false
            PreferredEngine.AUTO -> channel.streamUrl.startsWith("rtmp://", ignoreCase = true) ||
                channel.streamUrl.startsWith("rtsp://", ignoreCase = true)
        }
        if (useVlc) {
            playWithVlc(channel)
        } else {
            playWithExo(channel)
        }
    }

    fun switchEngine() {
        val ch = currentChannel ?: return
        triedFallbackForCurrent = true
        if (_activeEngine.value == VideoEngine.EXO) {
            playWithVlc(ch)
        } else {
            playWithExo(ch)
        }
    }

    fun retry() {
        val ch = currentChannel ?: return
        playChannel(
            channel = ch,
            preferredEngine = if (_activeEngine.value == VideoEngine.VLC) PreferredEngine.VLC else PreferredEngine.EXO,
            dataSaver = currentDataSaver,
            forceRestart = true
        )
    }

    fun togglePlayPause() {
        if (_activeEngine.value == VideoEngine.EXO) {
            val nextPlay = !exoPlayer.playWhenReady
            exoPlayer.playWhenReady = nextPlay
            isPausedState = !nextPlay
            _state.value = PlayerUiState.Playing(isPaused = isPausedState)
        } else {
            val vp = vlcPlayer ?: return
            if (vp.isPlaying) {
                vp.pause()
                isPausedState = true
                _state.value = PlayerUiState.Playing(isPaused = true)
            } else {
                vp.play()
                isPausedState = false
                _state.value = PlayerUiState.Playing(isPaused = false)
            }
        }
    }

    fun stopPlayback() {
        currentChannel = null
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        vlcPlayer?.stop()
        vlcLayoutRef?.visibility = View.GONE
        _state.value = PlayerUiState.Idle
    }

    fun release() {
        stopPlayback()
        exoPlayer.removeListener(exoListener)
        exoPlayer.release()
        runCatching { vlcPlayer?.detachViews() }
        runCatching { vlcPlayer?.release() }
        runCatching { libVlc?.release() }
        vlcPlayer = null
        libVlc = null
    }

    private fun playWithExo(channel: ChannelEntity) {
        stopVlcOnly()
        _activeEngine.value = VideoEngine.EXO
        _state.value = PlayerUiState.Buffering

        val headers = LinkedHashMap<String, String>(channel.decodeHeaders())
        headers.putIfAbsent("User-Agent", "OneLive/1.0 (Android; ExoPlayer)")

        val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
            .setDefaultRequestProperties(headers)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        exoPlayer.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(channel.streamUrl))))
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
    }

    private fun playWithVlc(channel: ChannelEntity) {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _activeEngine.value = VideoEngine.VLC
        _state.value = PlayerUiState.Buffering

        val vlc = libVlc ?: LibVLC(
            appContext,
            arrayListOf(
                "--network-caching=1400",
                "--live-caching=1400",
                "--http-reconnect",
                "--avcodec-hw=any"
            )
        ).also { libVlc = it }

        val vp = vlcPlayer ?: VlcMediaPlayer(vlc).also { player ->
            player.setEventListener { event ->
                if (_activeEngine.value != VideoEngine.VLC) return@setEventListener
                when (event.type) {
                    VlcMediaPlayer.Event.Opening,
                    VlcMediaPlayer.Event.Buffering -> _state.value = PlayerUiState.Buffering
                    VlcMediaPlayer.Event.Playing -> {
                        isPausedState = false
                        _state.value = PlayerUiState.Playing(isPaused = false)
                        currentChannel?.let { onChannelOffline(it.id, false) }
                    }
                    VlcMediaPlayer.Event.Paused -> {
                        isPausedState = true
                        _state.value = PlayerUiState.Playing(isPaused = true)
                    }
                    VlcMediaPlayer.Event.EncounteredError -> {
                        val ch = currentChannel
                        if (ch != null && !triedFallbackForCurrent) {
                            triedFallbackForCurrent = true
                            playWithExo(ch)
                        } else {
                            ch?.let { onChannelOffline(it.id, true) }
                            _state.value = PlayerUiState.Error("Unable to decode stream")
                        }
                    }
                }
            }
            vlcPlayer = player
        }

        val layout = vlcLayoutRef
        if (layout != null) {
            runCatching {
                vp.detachViews()
                vp.attachViews(layout, null, false, false)
            }
            layout.visibility = View.VISIBLE
        }

        val media = Media(vlc, Uri.parse(channel.streamUrl)).apply {
            setHWDecoderEnabled(true, false)
            addOption(":network-caching=1400")
            val headers = channel.decodeHeaders()
            headers["User-Agent"]?.let { addOption(":http-user-agent=$it") }
            headers["Referer"]?.let { addOption(":http-referrer=$it") }
        }
        vp.media = media
        media.release()
        vp.play()
    }

    private fun stopVlcOnly() {
        runCatching { vlcPlayer?.stop() }
        vlcLayoutRef?.visibility = View.GONE
    }
}
