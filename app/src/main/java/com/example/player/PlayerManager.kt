package com.example.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import com.example.data.local.entities.ChannelEntity
import com.example.data.network.isDeviceOnline
import com.example.data.playlist.M3UParser
import com.example.data.preferences.AspectRatioMode
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer as VlcMediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class PlayerManager(
    context: Context,
    private val httpClient: OkHttpClient,
    private val onStreamReady: (channelId: String) -> Unit,
    private val onStreamFailed: (channelId: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val trackSelector = DefaultTrackSelector(appContext)

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ MIN_BUFFER_MS,
            /* maxBufferMs = */ MAX_BUFFER_MS,
            /* bufferForPlaybackMs = */ BUFFER_FOR_PLAYBACK_MS,
            /* bufferForPlaybackAfterRebufferMs = */ BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
        )
        .setBackBuffer(
            /* backBufferDurationMs = */ 0,
            /* retainBackBufferFromKeyframe = */ false
        )
        .setTargetBufferBytes(TARGET_BUFFER_BYTES)
        .build()

    private val renderersFactory = DefaultRenderersFactory(appContext)
        .setEnableDecoderFallback(true)
        .forceEnableMediaCodecAsynchronousQueueing()
        .setEnableAudioTrackPlaybackParams(true)

    private val bandwidthMeter = DefaultBandwidthMeter.Builder(appContext)
        .setInitialBitrateEstimate(INITIAL_BITRATE_ESTIMATE_BPS)
        .build()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext, renderersFactory)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .setBandwidthMeter(bandwidthMeter)
        .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _playbackState = MutableStateFlow<PlaybackUiState>(PlaybackUiState.Idle)
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _activeEngine = MutableStateFlow(PlaybackEngine.EXO_PLAYER)
    val activeEngine: StateFlow<PlaybackEngine> = _activeEngine.asStateFlow()

    private val _qualityOptions = MutableStateFlow(
        buildDefaultQualityOptions(currentDataSaverEnabled = true)
    )
    val qualityOptions: StateFlow<List<VideoQualityOption>> = _qualityOptions.asStateFlow()

    private val _selectedQualityId = MutableStateFlow(AUTO_QUALITY_ID)
    val selectedQualityId: StateFlow<String> = _selectedQualityId.asStateFlow()

    private val _audioOptions = MutableStateFlow<List<AudioTrackOption>>(
        listOf(autoAudioOption())
    )
    val audioOptions: StateFlow<List<AudioTrackOption>> = _audioOptions.asStateFlow()

    private val _selectedAudioId = MutableStateFlow(AUTO_AUDIO_ID)
    val selectedAudioId: StateFlow<String> = _selectedAudioId.asStateFlow()

    private val _activeResolution = MutableStateFlow<String?>(null)
    val activeResolution: StateFlow<String?> = _activeResolution.asStateFlow()

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadingWatchdogJob: Job? = null

    private val streamCookieJar = InMemoryStreamCookieJar()
    private val playerHttpClient: OkHttpClient = httpClient.newBuilder()
        .cookieJar(streamCookieJar)
        .build()

    private val prewarmCache = ConcurrentHashMap<String, CachedStreamProbe>()

    private var currentChannel: ChannelEntity? = null
    private var activePlaybackUrl: String? = null
    private var currentDataSaverEnabled: Boolean = true
    private var stoppedForBackground: Boolean = false
    private var hasReportedReady = false
    private var currentHeaderProfileIndex = 0
    private var activeProfileOrder: List<StreamHeaderProfile> = StreamHeaderProfile.entries
    private var forceDefaultMediaSource = false
    private var currentPlaybackEngine = PlaybackEngine.EXO_PLAYER
    private var engineFailoverAttempted = false
    private var currentVolumeFraction = 1f
    private var currentAspectRatioMode = AspectRatioMode.FIT
    private var libVlc: LibVLC? = null
    private var vlcMediaPlayer: VlcMediaPlayer? = null
    private var currentVlcLayout: VLCVideoLayout? = null
    private var vlcViewsAttached = false
    private val behindLiveRecoveryTimestamps = ArrayDeque<Long>()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (currentPlaybackEngine != PlaybackEngine.EXO_PLAYER) return
            val ch = currentChannel
            when (state) {
                Player.STATE_IDLE -> {
                    loadingWatchdogJob?.cancel()
                    if (_playbackState.value !is PlaybackUiState.Error) {
                        _playbackState.value = PlaybackUiState.Idle
                    }
                }
                Player.STATE_BUFFERING -> {
                    _playbackState.value = if (hasReportedReady) {
                        ch?.let { startBufferingWatchdog(it) }
                        PlaybackUiState.Buffering
                    } else {
                        PlaybackUiState.Loading
                    }
                }
                Player.STATE_READY -> {
                    loadingWatchdogJob?.cancel()
                    if (!hasReportedReady && ch != null) {
                        hasReportedReady = true
                        onStreamReady(ch.id)
                    }
                    _playbackState.value = PlaybackUiState.Playing(isPaused = !exoPlayer.playWhenReady)
                }
                Player.STATE_ENDED -> {
                    loadingWatchdogJob?.cancel()
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                    _playbackState.value = PlaybackUiState.Error(
                        headline = "TV Offline",
                        kind = PlaybackErrorKind.CONNECTION,
                        errorCodeName = "STATE_ENDED"
                    )
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (currentPlaybackEngine != PlaybackEngine.EXO_PLAYER) return
            if (exoPlayer.playbackState == Player.STATE_READY) {
                _playbackState.value = PlaybackUiState.Playing(isPaused = !playWhenReady)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (currentPlaybackEngine != PlaybackEngine.EXO_PLAYER) return
            val online = isDeviceOnline(appContext)
            if (online && PlaybackErrorMapper.isBehindLiveWindow(error)) {
                val now = System.currentTimeMillis()
                while (behindLiveRecoveryTimestamps.isNotEmpty() &&
                    now - behindLiveRecoveryTimestamps.first() > BEHIND_LIVE_RECOVERY_WINDOW_MS
                ) {
                    behindLiveRecoveryTimestamps.removeFirst()
                }
                if (behindLiveRecoveryTimestamps.size < MAX_BEHIND_LIVE_RECOVERIES_IN_WINDOW) {
                    behindLiveRecoveryTimestamps.addLast(now)
                    _playbackState.value = if (hasReportedReady) {
                        PlaybackUiState.Buffering
                    } else {
                        PlaybackUiState.Loading
                    }
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.playWhenReady = true
                    exoPlayer.prepare()
                    return
                }
            }

            val ch = currentChannel
            if (online && ch != null) {
                prewarmCache.remove(ch.streamUrl)

                // If playback failed before first frame on a cached redirect target, retry once on original URL
                if (!hasReportedReady && activePlaybackUrl != null && activePlaybackUrl != ch.streamUrl) {
                    _playbackState.value = PlaybackUiState.Loading
                    prepareMediaSourceForChannel(
                        channel = ch,
                        dataSaverEnabled = currentDataSaverEnabled,
                        profile = StreamHeaderProfile.entries.getOrElse(currentHeaderProfileIndex) {
                            StreamHeaderProfile.DEFAULT
                        },
                        resolvedUrlOverride = null
                    )
                    return
                }

                val profiles = activeProfileOrder
                if (PlaybackErrorMapper.isHttpForbiddenOrUnauthorized(error) &&
                    currentHeaderProfileIndex + 1 < profiles.size
                ) {
                    currentHeaderProfileIndex++
                    _playbackState.value = PlaybackUiState.Loading
                    prepareMediaSourceForChannel(
                        channel = ch,
                        dataSaverEnabled = currentDataSaverEnabled,
                        profile = profiles[currentHeaderProfileIndex]
                    )
                    return
                }

                if (!forceDefaultMediaSource &&
                    isLikelyHlsUrl(ch.streamUrl) &&
                    PlaybackErrorMapper.isManifestOrContainerParsingError(error)
                ) {
                    forceDefaultMediaSource = true
                    _playbackState.value = PlaybackUiState.Loading
                    prepareMediaSourceForChannel(
                        channel = ch,
                        dataSaverEnabled = currentDataSaverEnabled,
                        profile = profiles[currentHeaderProfileIndex]
                    )
                    return
                }

                // Automatic cross-engine failover: if ExoPlayer cannot open or decode the IPTV feed,
                // seamlessly retry once using LibVLC before surfacing an error or switching backups.
                if (!engineFailoverAttempted && isLibVlcFailoverEligible(ch.streamUrl)) {
                    val profile = profiles.getOrElse(currentHeaderProfileIndex) {
                        StreamHeaderProfile.DEFAULT
                    }
                    launchLibVlcFallback(
                        channel = ch,
                        dataSaverEnabled = currentDataSaverEnabled,
                        profile = profile
                    )
                    return
                }

                onStreamFailed(ch.id)
            }
            loadingWatchdogJob?.cancel()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            _playbackState.value = if (!online) {
                PlaybackUiState.Error(
                    headline = "TV Offline",
                    kind = PlaybackErrorKind.CONNECTION,
                    errorCodeName = "OFFLINE"
                )
            } else {
                PlaybackErrorMapper.map(error)
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (currentPlaybackEngine != PlaybackEngine.EXO_PLAYER) return
            updateAvailableQualities(tracks)
            updateAvailableAudioTracks(tracks)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (currentPlaybackEngine != PlaybackEngine.EXO_PLAYER) return
            if (videoSize.height > 0 && videoSize.width > 0) {
                _activeResolution.value = "${videoSize.height}p"
            }
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    /**
     * Retained for API compatibility; intentionally no-ops so we never open extra background
     * connections or consume mobile data before the user plays a channel.
     */
    @Suppress("UNUSED_PARAMETER")
    fun prewarmChannels(channels: List<ChannelEntity>, maxToPrewarm: Int = DEFAULT_PREWARM_LIMIT) = Unit

    fun pickFastestChannelId(channels: List<ChannelEntity>, currentChannelId: String?): String? {
        return selectPreferredChannelId(
            channels = channels,
            currentChannelId = currentChannelId,
            probeLookup = { url -> getFreshCachedProbe(url) }
        )
    }

    fun pickNextBackupChannel(
        channels: List<ChannelEntity>,
        triedChannelIds: Collection<String>
    ): ChannelEntity? {
        return selectNextBackupChannel(
            channels = channels,
            triedChannelIds = triedChannelIds,
            probeLookup = { url -> getFreshCachedProbe(url) }
        )
    }

    private fun getFreshCachedProbe(streamUrl: String, nowMs: Long = System.currentTimeMillis()): StreamProbeResult? {
        val cached = prewarmCache[streamUrl] ?: return null
        val fresh = resolveFreshProbe(cached, nowMs)
        if (fresh == null) {
            prewarmCache.remove(streamUrl, cached)
        }
        return fresh
    }

    fun hasActiveSession(): Boolean {
        val state = _playbackState.value
        return currentChannel != null &&
            (state is PlaybackUiState.Playing ||
                state is PlaybackUiState.Loading ||
                state is PlaybackUiState.Buffering)
    }

    fun switchEngine(dataSaverEnabled: Boolean) {
        val ch = currentChannel ?: return
        loadingWatchdogJob?.cancel()
        stoppedForBackground = false
        hasReportedReady = false
        engineFailoverAttempted = true
        currentDataSaverEnabled = dataSaverEnabled
        val target = if (currentPlaybackEngine == PlaybackEngine.EXO_PLAYER) {
            PlaybackEngine.LIB_VLC
        } else {
            PlaybackEngine.EXO_PLAYER
        }
        val profile = activeProfileOrder.getOrElse(currentHeaderProfileIndex) {
            StreamHeaderProfile.DEFAULT
        }
        stopActiveEnginesInternal()
        _playbackState.value = PlaybackUiState.Loading
        setActiveEngine(target)
        startLoadingWatchdog(ch)
        if (target == PlaybackEngine.LIB_VLC) {
            prepareVlcForChannel(
                channel = ch,
                dataSaverEnabled = dataSaverEnabled,
                profile = profile
            )
        } else {
            prepareMediaSourceForChannel(
                channel = ch,
                dataSaverEnabled = dataSaverEnabled,
                profile = profile
            )
        }
    }

    fun playChannel(
        channel: ChannelEntity,
        dataSaverEnabled: Boolean,
        bypassProbeCache: Boolean = false
    ) {
        if (!bypassProbeCache &&
            currentChannel?.id == channel.id &&
            !stoppedForBackground &&
            hasActiveSession()
        ) {
            if (currentPlaybackEngine == PlaybackEngine.LIB_VLC) {
                ensureVlcAttached()
            }
            return
        }
        loadingWatchdogJob?.cancel()
        currentChannel = channel
        activePlaybackUrl = null
        currentDataSaverEnabled = dataSaverEnabled
        stoppedForBackground = false
        hasReportedReady = false
        val customHeaders = M3UParser.decodeHeaders(channel.headersJson)
        activeProfileOrder = resolveInitialProfileOrder(customHeaders)
        currentHeaderProfileIndex = 0
        forceDefaultMediaSource = false
        engineFailoverAttempted = false
        behindLiveRecoveryTimestamps.clear()
        _activeResolution.value = null
        _qualityOptions.value = buildDefaultQualityOptions(dataSaverEnabled)
        _selectedQualityId.value = AUTO_QUALITY_ID
        _audioOptions.value = listOf(autoAudioOption())
        _selectedAudioId.value = AUTO_AUDIO_ID

        stopActiveEnginesInternal()

        if (isExternalWebPageUrl(channel.streamUrl)) {
            onStreamFailed(channel.id)
            _playbackState.value = PlaybackUiState.Error(
                headline = "Web Page Link (Not Stream)",
                kind = PlaybackErrorKind.SERVER_OFFLINE,
                errorCodeName = ERROR_CODE_WEB_PAGE_URL
            )
            return
        }

        if (!isDeviceOnline(appContext)) {
            _playbackState.value = PlaybackUiState.Error(
                headline = "TV Offline",
                kind = PlaybackErrorKind.CONNECTION,
                errorCodeName = "OFFLINE"
            )
            return
        }

        _playbackState.value = PlaybackUiState.Loading

        if (bypassProbeCache) {
            streamCookieJar.clear()
        }

        // Route raw MPEG-TS / RTMP / extensionless IPTV endpoints to LibVLC upfront, and keep
        // HLS / DASH / RTSP on ExoPlayer with automatic cross-engine failover if needed.
        val preferLibVlc = shouldPreferLibVlcInitially(channel.streamUrl)
        setActiveEngine(if (preferLibVlc) PlaybackEngine.LIB_VLC else PlaybackEngine.EXO_PLAYER)
        startLoadingWatchdog(channel)
        if (preferLibVlc) {
            prepareVlcForChannel(
                channel = channel,
                dataSaverEnabled = dataSaverEnabled,
                profile = activeProfileOrder.first()
            )
        } else {
            prepareMediaSourceForChannel(
                channel = channel,
                dataSaverEnabled = dataSaverEnabled,
                profile = activeProfileOrder.first()
            )
        }
    }

    private fun startLoadingWatchdog(channel: ChannelEntity) {
        loadingWatchdogJob?.cancel()
        loadingWatchdogJob = managerScope.launch {
            delay(LOADING_STALL_TIMEOUT_MS)
            if (!isActive || hasReportedReady || stoppedForBackground || currentChannel?.id != channel.id) {
                return@launch
            }
            if (_playbackState.value !is PlaybackUiState.Loading) {
                return@launch
            }
            if (!isDeviceOnline(appContext)) {
                stopForOffline()
                return@launch
            }
            if (currentPlaybackEngine == PlaybackEngine.EXO_PLAYER &&
                !engineFailoverAttempted &&
                isLibVlcFailoverEligible(channel.streamUrl)
            ) {
                val profile = activeProfileOrder.getOrElse(currentHeaderProfileIndex) {
                    StreamHeaderProfile.DEFAULT
                }
                launchLibVlcFallback(
                    channel = channel,
                    dataSaverEnabled = currentDataSaverEnabled,
                    profile = profile
                )
                return@launch
            }
            prewarmCache.remove(channel.streamUrl)
            onStreamFailed(channel.id)
            stopActiveEnginesInternal()
            _playbackState.value = PlaybackUiState.Error(
                headline = "Connection Timeout",
                kind = PlaybackErrorKind.CONNECTION,
                errorCodeName = ERROR_CODE_LOAD_TIMEOUT
            )
        }
    }

    private fun startBufferingWatchdog(channel: ChannelEntity) {
        loadingWatchdogJob?.cancel()
        loadingWatchdogJob = managerScope.launch {
            delay(REBUFFER_STALL_TIMEOUT_MS)
            if (!isActive || stoppedForBackground || currentChannel?.id != channel.id) {
                return@launch
            }
            if (_playbackState.value !is PlaybackUiState.Buffering) {
                return@launch
            }
            if (!isDeviceOnline(appContext)) {
                stopForOffline()
                return@launch
            }
            prewarmCache.remove(channel.streamUrl)
            onStreamFailed(channel.id)
            stopActiveEnginesInternal()
            _playbackState.value = PlaybackUiState.Error(
                headline = "Connection Timeout",
                kind = PlaybackErrorKind.CONNECTION,
                errorCodeName = ERROR_CODE_LOAD_TIMEOUT
            )
        }
    }

    private fun prepareMediaSourceForChannel(
        channel: ChannelEntity,
        dataSaverEnabled: Boolean,
        profile: StreamHeaderProfile,
        forceHlsHint: Boolean = false,
        resolvedUrlOverride: String? = null
    ) {
        val effectiveUrl = resolveEffectivePlaybackUrl(channel.streamUrl, resolvedUrlOverride)
        activePlaybackUrl = effectiveUrl
        val customHeaders = M3UParser.decodeHeaders(channel.headersJson)
        val (userAgent, requestHeaders) = buildStreamRequestHeaders(
            streamUrl = effectiveUrl,
            customHeaders = customHeaders,
            profile = profile
        )

        val dataSourceFactory = OkHttpDataSource.Factory(playerHttpClient)
            .setUserAgent(userAgent)
            .apply {
                if (requestHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(requestHeaders)
                }
            }

        // Apply Data Saver resolution & bitrate cap (prefer <= 480p / ~1.1 Mbps when enabled,
        // while allowing single-variant streams to play and letting users pick higher quality manually)
        trackSelector.parameters = applyDataSaverConstraints(
            builder = trackSelector.buildUponParameters()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO),
            dataSaverEnabled = dataSaverEnabled
        ).build()

        val uri = Uri.parse(effectiveUrl)
        val isRtsp = !forceDefaultMediaSource && isRtspUrl(effectiveUrl)
        val useDash = !forceDefaultMediaSource && !isRtsp &&
            (isLikelyDashUrl(effectiveUrl) || isLikelyDashUrl(channel.streamUrl))
        val useHls = !forceDefaultMediaSource && !isRtsp && !useDash &&
            (forceHlsHint || isLikelyHlsUrl(effectiveUrl) || isLikelyHlsUrl(channel.streamUrl))

        val mediaItemBuilder = MediaItem.Builder().setUri(uri)
        when {
            useDash -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            useHls -> mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        val mediaItem = mediaItemBuilder.build()

        val resilientExtractors = DefaultExtractorsFactory()
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
        val resilientLoadPolicy = DefaultLoadErrorHandlingPolicy(5)

        val mediaSource = when {
            isRtsp -> RtspMediaSource.Factory().createMediaSource(mediaItem)
            useDash -> DashMediaSource.Factory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(resilientLoadPolicy)
                .createMediaSource(mediaItem)
            useHls -> HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .setLoadErrorHandlingPolicy(resilientLoadPolicy)
                .createMediaSource(mediaItem)
            else -> DefaultMediaSourceFactory(dataSourceFactory, resilientExtractors)
                .setLoadErrorHandlingPolicy(resilientLoadPolicy)
                .createMediaSource(mediaItem)
        }

        runCatching { vlcMediaPlayer?.stop() }
        detachVlcSurfaceOnly()
        setActiveEngine(PlaybackEngine.EXO_PLAYER)
        exoPlayer.stop()
        exoPlayer.volume = currentVolumeFraction
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
    }

    fun stopForOffline() {
        loadingWatchdogJob?.cancel()
        stopActiveEnginesInternal()
        val existing = _playbackState.value as? PlaybackUiState.Error
        if (existing?.errorCodeName != "OFFLINE") {
            _playbackState.value = PlaybackUiState.Error(
                headline = "TV Offline",
                kind = PlaybackErrorKind.CONNECTION,
                errorCodeName = "OFFLINE"
            )
        }
    }

    fun togglePlayPause() {
        if (currentPlaybackEngine == PlaybackEngine.LIB_VLC) {
            val vlc = vlcMediaPlayer ?: return
            if (vlc.isPlaying) {
                vlc.pause()
                _playbackState.value = PlaybackUiState.Playing(isPaused = true)
            } else {
                vlc.play()
                _playbackState.value = PlaybackUiState.Playing(isPaused = false)
            }
            return
        }
        if (exoPlayer.playWhenReady) {
            exoPlayer.pause()
        } else {
            if (exoPlayer.isCurrentMediaItemLive) {
                exoPlayer.seekToDefaultPosition()
            }
            exoPlayer.play()
        }
    }

    fun pause() {
        if (currentPlaybackEngine == PlaybackEngine.LIB_VLC) {
            vlcMediaPlayer?.pause()
            if (_playbackState.value is PlaybackUiState.Playing) {
                _playbackState.value = PlaybackUiState.Playing(isPaused = true)
            }
        } else {
            exoPlayer.pause()
        }
    }

    fun stopForBackground() {
        loadingWatchdogJob?.cancel()
        if (currentChannel != null) {
            stoppedForBackground = true
            stopActiveEnginesInternal()
        }
    }

    fun stopPlayback() {
        loadingWatchdogJob?.cancel()
        currentChannel = null
        activePlaybackUrl = null
        stopActiveEnginesInternal()
        _playbackState.value = PlaybackUiState.Idle
    }

    fun setVolume(volumeFraction: Float) {
        val clamped = volumeFraction.coerceIn(0f, 1f)
        currentVolumeFraction = clamped
        exoPlayer.volume = clamped
        vlcMediaPlayer?.volume = (clamped * 100f).roundToInt()
    }

    fun setAspectRatioMode(mode: AspectRatioMode) {
        currentAspectRatioMode = mode
        vlcMediaPlayer?.videoScale = mapAspectRatioToVlcScale(mode)
    }

    fun attachVideoViews(vlcLayout: VLCVideoLayout) {
        if (currentVlcLayout !== vlcLayout) {
            detachVlcViews()
            currentVlcLayout = vlcLayout
        }
        if (currentPlaybackEngine == PlaybackEngine.LIB_VLC) {
            ensureVlcAttached()
        }
    }

    fun detachVlcViews() {
        detachVlcSurfaceOnly()
        currentVlcLayout = null
    }

    private fun detachVlcSurfaceOnly() {
        if (vlcViewsAttached) {
            runCatching { vlcMediaPlayer?.detachViews() }
            vlcViewsAttached = false
        }
    }

    fun resumeFromBackground(dataSaverEnabled: Boolean) {
        val ch = currentChannel ?: return
        if (stoppedForBackground) {
            stoppedForBackground = false
            playChannel(ch, dataSaverEnabled)
        }
    }

    fun selectQuality(option: VideoQualityOption) {
        _selectedQualityId.value = option.id
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        when {
            option.isAuto -> {
                applyDataSaverConstraints(builder, currentDataSaverEnabled)
            }
            option.capPreset != null -> {
                val cap = option.capPreset
                if (cap == QualityCapPreset.CAP_MAX) {
                    builder
                        .clearVideoSizeConstraints()
                        .setMaxVideoBitrate(Int.MAX_VALUE)
                        .setMaxAudioBitrate(Int.MAX_VALUE)
                } else {
                    builder
                        .setMaxVideoSize(cap.maxWidth, cap.maxHeight)
                        .setMaxVideoBitrate(cap.maxBitrateBps)
                        .setMaxAudioBitrate(DATA_SAVER_MAX_AUDIO_BITRATE)
                        .setExceedVideoConstraintsIfNecessary(true)
                        .setExceedAudioConstraintsIfNecessary(true)
                }
            }
            else -> {
                builder
                    .clearVideoSizeConstraints()
                    .setMaxVideoBitrate(Int.MAX_VALUE)
                if (option.trackGroup != null && option.trackIndex >= 0) {
                    builder.addOverride(
                        TrackSelectionOverride(option.trackGroup, listOf(option.trackIndex))
                    )
                }
            }
        }
        trackSelector.parameters = builder.build()
    }

    private fun applyDataSaverConstraints(
        builder: DefaultTrackSelector.Parameters.Builder,
        dataSaverEnabled: Boolean
    ): DefaultTrackSelector.Parameters.Builder {
        return if (dataSaverEnabled) {
            builder
                .setMaxVideoSize(DATA_SAVER_MAX_WIDTH, DATA_SAVER_MAX_HEIGHT)
                .setMaxVideoBitrate(DATA_SAVER_MAX_VIDEO_BITRATE)
                .setMaxAudioBitrate(DATA_SAVER_MAX_AUDIO_BITRATE)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedAudioConstraintsIfNecessary(true)
        } else {
            builder
                .clearVideoSizeConstraints()
                .setMaxVideoBitrate(Int.MAX_VALUE)
                .setMaxAudioBitrate(Int.MAX_VALUE)
        }
    }

    fun selectAudioTrack(option: AudioTrackOption) {
        _selectedAudioId.value = option.id
        if (currentPlaybackEngine == PlaybackEngine.LIB_VLC) {
            val targetTrackId = option.vlcTrackId
                ?: _audioOptions.value.firstOrNull { it.vlcTrackId != null }?.vlcTrackId
            if (targetTrackId != null) {
                runCatching { vlcMediaPlayer?.audioTrack = targetTrackId }
            }
            return
        }
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        if (!option.isAuto && option.trackGroup != null && option.trackIndex >= 0) {
            builder.addOverride(
                TrackSelectionOverride(option.trackGroup, listOf(option.trackIndex))
            )
        }
        trackSelector.parameters = builder.build()
    }

    fun release() {
        loadingWatchdogJob?.cancel()
        prewarmCache.clear()
        managerScope.cancel()
        detachVlcViews()
        runCatching {
            vlcMediaPlayer?.setEventListener(null)
            vlcMediaPlayer?.stop()
            vlcMediaPlayer?.release()
        }
        vlcMediaPlayer = null
        runCatching { libVlc?.release() }
        libVlc = null
        exoPlayer.removeListener(listener)
        exoPlayer.release()
    }

    private fun setActiveEngine(engine: PlaybackEngine) {
        currentPlaybackEngine = engine
        _activeEngine.value = engine
    }

    private fun stopActiveEnginesInternal() {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        runCatching { vlcMediaPlayer?.stop() }
    }

    fun retry(dataSaverEnabled: Boolean) {
        val ch = currentChannel ?: return
        prewarmCache.remove(ch.streamUrl)
        playChannel(ch, dataSaverEnabled, bypassProbeCache = true)
    }

    private fun launchLibVlcFallback(
        channel: ChannelEntity,
        dataSaverEnabled: Boolean,
        profile: StreamHeaderProfile
    ) {
        engineFailoverAttempted = true
        setActiveEngine(PlaybackEngine.LIB_VLC)
        _playbackState.value = PlaybackUiState.Loading
        startLoadingWatchdog(channel)
        prepareVlcForChannel(
            channel = channel,
            dataSaverEnabled = dataSaverEnabled,
            profile = profile
        )
    }

    private fun ensureLibVlcPlayer(): VlcMediaPlayer {
        val existingVlc = libVlc ?: LibVLC(
            appContext,
            arrayListOf(
                "--http-reconnect",
                "--no-drop-late-frames",
                "--no-skip-frames",
                "--rtsp-tcp",
                "--avcodec-fast"
            )
        ).also { libVlc = it }

        val existingPlayer = vlcMediaPlayer ?: VlcMediaPlayer(existingVlc).apply {
            setEventListener { event ->
                managerScope.launch(Dispatchers.Main.immediate) {
                    handleVlcEvent(event)
                }
            }
        }.also { vlcMediaPlayer = it }

        return existingPlayer
    }

    private fun ensureVlcAttached() {
        val layout = currentVlcLayout ?: return
        val player = vlcMediaPlayer ?: return
        if (layout.visibility != android.view.View.VISIBLE) {
            layout.visibility = android.view.View.VISIBLE
        }
        if (!vlcViewsAttached) {
            runCatching {
                player.attachViews(layout, null, true, false)
                player.videoScale = mapAspectRatioToVlcScale(currentAspectRatioMode)
                vlcViewsAttached = true
            }
        }
    }

    private fun prepareVlcForChannel(
        channel: ChannelEntity,
        dataSaverEnabled: Boolean,
        profile: StreamHeaderProfile
    ) {
        val effectiveUrl = resolveEffectivePlaybackUrl(channel.streamUrl, null)
        activePlaybackUrl = effectiveUrl
        val customHeaders = M3UParser.decodeHeaders(channel.headersJson)
        val (userAgent, requestHeaders) = buildStreamRequestHeaders(
            streamUrl = effectiveUrl,
            customHeaders = customHeaders,
            profile = profile
        )

        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        setActiveEngine(PlaybackEngine.LIB_VLC)

        val vlcPlayer = ensureLibVlcPlayer()
        val vlcInstance = libVlc ?: return
        ensureVlcAttached()
        vlcPlayer.videoScale = mapAspectRatioToVlcScale(currentAspectRatioMode)
        vlcPlayer.volume = (currentVolumeFraction * 100f).roundToInt()

        val media = Media(vlcInstance, Uri.parse(effectiveUrl)).apply {
            setHWDecoderEnabled(true, false)
            addOption(":http-user-agent=$userAgent")
            requestHeaders.entries
                .firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                ?.value
                ?.takeIf { it.isNotBlank() }
                ?.let { referer -> addOption(":http-referrer=$referer") }
            addOption(":network-caching=${if (dataSaverEnabled) 1800 else 2500}")
            addOption(":live-caching=${if (dataSaverEnabled) 1500 else 2200}")
        }

        vlcPlayer.media = media
        media.release()
        vlcPlayer.play()
    }

    private fun handleVlcEvent(event: VlcMediaPlayer.Event) {
        if (currentPlaybackEngine != PlaybackEngine.LIB_VLC) return
        val ch = currentChannel ?: return
        when (event.type) {
            VlcMediaPlayer.Event.Opening -> {
                if (!hasReportedReady) {
                    _playbackState.value = PlaybackUiState.Loading
                }
            }
            VlcMediaPlayer.Event.Buffering -> {
                if (event.buffering >= 100f && hasReportedReady) {
                    loadingWatchdogJob?.cancel()
                    _playbackState.value = PlaybackUiState.Playing(isPaused = false)
                } else if (hasReportedReady && event.buffering < 100f) {
                    startBufferingWatchdog(ch)
                    _playbackState.value = PlaybackUiState.Buffering
                }
            }
            VlcMediaPlayer.Event.Playing,
            VlcMediaPlayer.Event.Vout -> {
                loadingWatchdogJob?.cancel()
                if (!hasReportedReady) {
                    hasReportedReady = true
                    onStreamReady(ch.id)
                }
                updateVlcTracksAndVideo()
                _playbackState.value = PlaybackUiState.Playing(isPaused = false)
            }
            VlcMediaPlayer.Event.Paused -> {
                _playbackState.value = PlaybackUiState.Playing(isPaused = true)
            }
            VlcMediaPlayer.Event.EndReached -> {
                loadingWatchdogJob?.cancel()
                vlcMediaPlayer?.stop()
                onStreamFailed(ch.id)
                _playbackState.value = PlaybackUiState.Error(
                    headline = "TV Offline",
                    kind = PlaybackErrorKind.CONNECTION,
                    errorCodeName = "VLC_ENDED"
                )
            }
            VlcMediaPlayer.Event.EncounteredError -> {
                if (!isDeviceOnline(appContext)) {
                    stopForOffline()
                    return
                }
                if (!engineFailoverAttempted && !hasReportedReady) {
                    engineFailoverAttempted = true
                    setActiveEngine(PlaybackEngine.EXO_PLAYER)
                    startLoadingWatchdog(ch)
                    val profile = activeProfileOrder.getOrElse(currentHeaderProfileIndex) {
                        StreamHeaderProfile.DEFAULT
                    }
                    prepareMediaSourceForChannel(
                        channel = ch,
                        dataSaverEnabled = currentDataSaverEnabled,
                        profile = profile
                    )
                    return
                }
                loadingWatchdogJob?.cancel()
                vlcMediaPlayer?.stop()
                onStreamFailed(ch.id)
                _playbackState.value = PlaybackUiState.Error(
                    headline = "Stream Unavailable",
                    kind = PlaybackErrorKind.SERVER_OFFLINE,
                    errorCodeName = "VLC_ERROR"
                )
            }
        }
    }

    private fun updateVlcTracksAndVideo() {
        val vlc = vlcMediaPlayer ?: return
        val height = vlc.currentVideoTrack?.height ?: 0
        if (height > 0) {
            _activeResolution.value = "${height}p"
        }
        val tracks = vlc.audioTracks?.filter { it.id >= 0 }.orEmpty()
        val options = ArrayList<AudioTrackOption>(tracks.size + 1)
        options.add(autoAudioOption())
        val activeTrackId = vlc.audioTrack
        tracks.forEachIndexed { idx, desc ->
            val label = desc.name?.takeIf { it.isNotBlank() } ?: "Audio ${idx + 1}"
            options.add(
                AudioTrackOption(
                    id = "vlc_audio_${desc.id}",
                    label = label,
                    languageCode = null,
                    trackGroup = null,
                    trackIndex = idx,
                    vlcTrackId = desc.id,
                    isAuto = false
                )
            )
        }
        _audioOptions.value = options
        if (activeTrackId >= 0 && options.any { it.vlcTrackId == activeTrackId }) {
            _selectedAudioId.value = "vlc_audio_$activeTrackId"
        }
    }

    private fun mapAspectRatioToVlcScale(mode: AspectRatioMode): VlcMediaPlayer.ScaleType {
        return when (mode) {
            AspectRatioMode.FIT -> VlcMediaPlayer.ScaleType.SURFACE_BEST_FIT
            AspectRatioMode.FILL -> VlcMediaPlayer.ScaleType.SURFACE_FILL
            AspectRatioMode.ZOOM -> VlcMediaPlayer.ScaleType.SURFACE_FIT_SCREEN
        }
    }

    private fun updateAvailableQualities(tracks: Tracks) {
        val found = ArrayList<VideoQualityOption>()
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            val mediaGroup = group.mediaTrackGroup
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = mediaGroup.getFormat(i)
                val height = format.height
                val bitrate = format.bitrate
                if (height <= 0) continue
                val bitrateLabel = if (bitrate > 0) " · ${bitrate / 1000} kbps" else ""
                val id = "${height}_${bitrate}_$i"
                found.add(
                    VideoQualityOption(
                        id = id,
                        label = "${height}p$bitrateLabel",
                        height = height,
                        bitrate = bitrate,
                        trackGroup = mediaGroup,
                        trackIndex = i
                    )
                )
            }
        }
        val deduplicated = found
            .sortedWith(compareByDescending<VideoQualityOption> { it.height }.thenByDescending { it.bitrate })
            .distinctBy { "${it.height}_${it.bitrate / 200_000}" }

        _qualityOptions.value = if (deduplicated.size > 1) {
            listOf(autoQualityOption(currentDataSaverEnabled)) + deduplicated
        } else {
            buildDefaultQualityOptions(currentDataSaverEnabled)
        }
    }

    private fun updateAvailableAudioTracks(tracks: Tracks) {
        val found = ArrayList<AudioTrackOption>()
        var trackNumber = 1
        for ((groupIndex, group) in tracks.groups.withIndex()) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            val mediaGroup = group.mediaTrackGroup
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = mediaGroup.getFormat(i)
                val langCode = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val langName = langCode?.let {
                    runCatching {
                        Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH)
                            .replaceFirstChar { c -> c.titlecase(Locale.ENGLISH) }
                    }.getOrNull()?.takeIf { name -> name.isNotBlank() } ?: it.uppercase(Locale.US)
                }
                val baseLabel = format.label?.takeIf { it.isNotBlank() }
                    ?: langName
                    ?: "Audio Track $trackNumber"
                val channelLabel = when (format.channelCount) {
                    1 -> "Mono"
                    2 -> "Stereo"
                    6 -> "5.1"
                    8 -> "7.1"
                    else -> if (format.channelCount > 0) "${format.channelCount}ch" else null
                }
                val bitrateLabel = if (format.bitrate > 0) "${format.bitrate / 1000} kbps" else null
                val meta = listOfNotNull(channelLabel, bitrateLabel).joinToString(" · ")
                val fullLabel = if (meta.isNotEmpty()) "$baseLabel · $meta" else baseLabel
                found.add(
                    AudioTrackOption(
                        id = "audio_${groupIndex}_$i",
                        label = fullLabel,
                        language = langCode,
                        channelCount = format.channelCount,
                        bitrate = format.bitrate,
                        trackGroup = mediaGroup,
                        trackIndex = i
                    )
                )
                trackNumber++
            }
        }
        _audioOptions.value = listOf(autoAudioOption()) + found
    }

    private fun autoAudioOption() = AudioTrackOption(
        id = AUTO_AUDIO_ID,
        label = "Auto (Default)",
        isAuto = true
    )

    companion object {
        const val AUTO_QUALITY_ID = "auto"
        const val AUTO_AUDIO_ID = "auto_audio"
        const val ERROR_CODE_LOAD_TIMEOUT = "LOAD_TIMEOUT"
        const val ERROR_CODE_WEB_PAGE_URL = "WEB_PAGE_URL"

        internal const val MIN_BUFFER_MS = 6_000
        internal const val MAX_BUFFER_MS = 12_000
        internal const val BUFFER_FOR_PLAYBACK_MS = 2_200
        internal const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 3_000
        internal const val TARGET_BUFFER_BYTES = 3 * 1024 * 1024
        internal const val INITIAL_BITRATE_ESTIMATE_BPS = 650_000L

        internal const val PREWARM_READY_TTL_MS = 180_000L
        internal const val PREWARM_FAILURE_TTL_MS = 25_000L
        internal const val LOADING_STALL_TIMEOUT_MS = 12_000L
        internal const val REBUFFER_STALL_TIMEOUT_MS = 16_000L
        private const val DEFAULT_PREWARM_LIMIT = 3

        private const val DATA_SAVER_MAX_WIDTH = 854
        private const val DATA_SAVER_MAX_HEIGHT = 480
        private const val DATA_SAVER_MAX_VIDEO_BITRATE = 950_000
        private const val DATA_SAVER_MAX_AUDIO_BITRATE = 96_000
        private const val BEHIND_LIVE_RECOVERY_WINDOW_MS = 20_000L
        private const val MAX_BEHIND_LIVE_RECOVERIES_IN_WINDOW = 3
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val VLC_USER_AGENT = "VLC/3.0.21 LibVLC/3.0.21"
        const val LAVF_USER_AGENT = "Lavf/60.16.100"

        internal fun resolveInitialProfileOrder(customHeaders: Map<String, String>): List<StreamHeaderProfile> {
            val hasCustomUa = customHeaders.keys.any { it.equals("User-Agent", ignoreCase = true) }
            val hasCustomRefererOrOrigin = customHeaders.keys.any {
                it.equals("Referer", ignoreCase = true) || it.equals("Origin", ignoreCase = true)
            }
            return if (hasCustomUa || hasCustomRefererOrOrigin) {
                listOf(
                    StreamHeaderProfile.DEFAULT,
                    StreamHeaderProfile.VLC,
                    StreamHeaderProfile.SAME_ORIGIN_BROWSER,
                    StreamHeaderProfile.LAVF
                )
            } else {
                listOf(
                    StreamHeaderProfile.VLC,
                    StreamHeaderProfile.DEFAULT,
                    StreamHeaderProfile.SAME_ORIGIN_BROWSER,
                    StreamHeaderProfile.LAVF
                )
            }
        }

        internal fun isLikelyDashUrl(url: String): Boolean {
            return url.contains(".mpd", ignoreCase = true) ||
                url.contains("format=mpd", ignoreCase = true) ||
                url.contains("/dash/", ignoreCase = true)
        }

        internal fun isExternalWebPageUrl(url: String): Boolean {
            val host = runCatching { java.net.URI(url).host?.lowercase(Locale.US) }.getOrNull()
                ?: return false
            return host == "youtu.be" ||
                host.endsWith(".youtu.be") ||
                host.contains("youtube.com") ||
                host.contains("dailymotion.com") ||
                host.contains("twitch.tv")
        }

        internal fun shouldPreferLibVlcInitially(url: String): Boolean {
            if (isExternalWebPageUrl(url)) return false
            val lower = url.lowercase(Locale.US)
            if (lower.startsWith("rtmp://") ||
                lower.startsWith("rtmps://") ||
                lower.startsWith("mmsh://") ||
                lower.startsWith("mms://")
            ) {
                return true
            }
            if (isLikelyHlsUrl(url) || isLikelyDashUrl(url) || isRtspUrl(url)) {
                return false
            }
            val path = lower.substringBefore('?')
            return path.endsWith(".ts") ||
                path.endsWith(".mpegts") ||
                path.contains("/mpegts") ||
                path.contains("/play/") ||
                path.contains("stream.php") ||
                path.contains("relinkerservlet") ||
                lower.contains("output=ts") ||
                lower.contains("type=ts") ||
                !path.substringAfterLast('/').contains('.')
        }

        internal fun isLibVlcFailoverEligible(url: String): Boolean {
            return !isExternalWebPageUrl(url)
        }

        internal fun extractQueryUserAgent(url: String): String? {
            val query = url.substringAfter('?', "")
            if (query.isEmpty()) return null
            for (part in query.split('&')) {
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val key = part.substring(0, eq).trim().lowercase(Locale.US)
                if (key == "forceuseragent" || key == "user-agent" || key == "ua") {
                    val rawVal = part.substring(eq + 1).trim()
                    if (rawVal.isEmpty()) continue
                    return runCatching {
                        URLDecoder.decode(rawVal, "UTF-8").trim()
                    }.getOrNull()?.takeIf { it.isNotEmpty() }
                }
            }
            return null
        }

        internal fun isRtspUrl(url: String): Boolean {
            return url.startsWith("rtsp://", ignoreCase = true) ||
                url.startsWith("rtsps://", ignoreCase = true)
        }

        internal fun isLikelyHlsUrl(url: String): Boolean {
            return url.contains(".m3u8", ignoreCase = true) ||
                url.contains("format=hls", ignoreCase = true) ||
                url.contains("/hls/", ignoreCase = true)
        }

        internal fun resolveFreshProbe(
            cached: CachedStreamProbe?,
            nowMs: Long
        ): StreamProbeResult? {
            if (cached == null) return null
            val ageMs = nowMs - cached.cachedAtMs
            if (ageMs < 0L) return cached.result
            val ttl = when (cached.result) {
                is StreamProbeResult.Ready -> PREWARM_READY_TTL_MS
                is StreamProbeResult.HttpFailure -> PREWARM_FAILURE_TTL_MS
                StreamProbeResult.BypassToPlayer -> 0L
            }
            return if (ageMs <= ttl) cached.result else null
        }

        internal fun resolveEffectivePlaybackUrl(
            originalUrl: String,
            resolvedUrlOverride: String?
        ): String {
            val candidate = resolvedUrlOverride?.trim().orEmpty()
            return if (candidate.startsWith("http://", ignoreCase = true) ||
                candidate.startsWith("https://", ignoreCase = true)
            ) {
                candidate
            } else {
                originalUrl
            }
        }

        internal fun selectPreferredChannelId(
            channels: List<ChannelEntity>,
            currentChannelId: String?,
            probeLookup: (streamUrl: String) -> StreamProbeResult?
        ): String? {
            if (channels.isEmpty()) return currentChannelId
            val current = currentChannelId?.let { id -> channels.firstOrNull { it.id == id } }
            val currentProbe = current?.let { probeLookup(it.streamUrl) }
            if (current != null && currentProbe !is StreamProbeResult.HttpFailure) {
                return current.id
            }
            val readyCandidate = channels.firstOrNull { probeLookup(it.streamUrl) is StreamProbeResult.Ready }
            if (readyCandidate != null) return readyCandidate.id

            val nonFailedCandidate = channels.firstOrNull { probeLookup(it.streamUrl) !is StreamProbeResult.HttpFailure }
            return nonFailedCandidate?.id ?: current?.id ?: channels.first().id
        }

        internal fun selectNextBackupChannel(
            channels: List<ChannelEntity>,
            triedChannelIds: Collection<String>,
            probeLookup: (streamUrl: String) -> StreamProbeResult?
        ): ChannelEntity? {
            val untried = channels.filter { it.id !in triedChannelIds }
            if (untried.isEmpty()) return null
            untried.firstOrNull { probeLookup(it.streamUrl) is StreamProbeResult.Ready }?.let { return it }
            untried.firstOrNull { probeLookup(it.streamUrl) !is StreamProbeResult.HttpFailure }?.let { return it }
            return untried.first()
        }

        internal fun probeWorkingStreamConfig(
            probeClient: OkHttpClient,
            streamUrl: String,
            customHeaders: Map<String, String>
        ): StreamProbeResult {
            var lastAuthOrForbiddenCode: Int? = null
            for (profile in StreamHeaderProfile.entries) {
                val (userAgent, headers) = buildStreamRequestHeaders(
                    streamUrl = streamUrl,
                    customHeaders = customHeaders,
                    profile = profile
                )
                val reqBuilder = Request.Builder()
                    .url(streamUrl)
                    .header("User-Agent", userAgent)
                    .header("Connection", "close")
                    .get()
                if (headers.keys.none { it.equals("Range", ignoreCase = true) }) {
                    reqBuilder.header("Range", "bytes=0-1023")
                }
                for ((k, v) in headers) {
                    reqBuilder.header(k, v)
                }

                val result = runCatching {
                    probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                        val code = resp.code
                        when {
                            resp.isSuccessful -> {
                                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                                val finalUrl = resp.request.url.toString()
                                val isHls = contentType.contains("mpegurl") ||
                                    contentType.contains("m3u8") ||
                                    isLikelyHlsUrl(finalUrl)
                                val resolved = finalUrl.takeIf { it != streamUrl }
                                StreamProbeResult.Ready(
                                    profile = profile,
                                    contentTypeIsHls = isHls,
                                    resolvedUrl = resolved
                                )
                            }
                            code == 401 || code == 403 -> {
                                lastAuthOrForbiddenCode = code
                                null
                            }
                            code == 404 || code == 410 || code in 500..599 -> {
                                StreamProbeResult.HttpFailure(code)
                            }
                            else -> StreamProbeResult.BypassToPlayer
                        }
                    }
                }.getOrElse {
                    return StreamProbeResult.BypassToPlayer
                }

                if (result != null) {
                    return result
                }
            }
            return lastAuthOrForbiddenCode?.let { StreamProbeResult.HttpFailure(it) }
                ?: StreamProbeResult.BypassToPlayer
        }

        internal fun buildStreamRequestHeaders(
            streamUrl: String,
            customHeaders: Map<String, String>,
            profile: StreamHeaderProfile
        ): Pair<String, Map<String, String>> {
            val cleanedCustom = linkedMapOf<String, String>()
            for ((k, v) in customHeaders) {
                val trimKey = k.trim()
                val trimVal = v.trim()
                if (trimKey.isNotEmpty() && trimVal.isNotEmpty()) {
                    cleanedCustom[trimKey] = trimVal
                }
            }
            if (cleanedCustom.keys.none { it.equals("Authorization", ignoreCase = true) }) {
                extractBasicAuthHeader(streamUrl)?.let { auth ->
                    cleanedCustom["Authorization"] = auth
                }
            }
            val customUserAgent = cleanedCustom.entries
                .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
                ?.value
                ?: extractQueryUserAgent(streamUrl)
            val withoutUa = cleanedCustom.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

            return when (profile) {
                StreamHeaderProfile.DEFAULT -> {
                    val ua = customUserAgent ?: DEFAULT_USER_AGENT
                    val headers = LinkedHashMap<String, String>(withoutUa.size + 1)
                    headers.putAll(withoutUa)
                    headers.putIfAbsent("Accept", "*/*")
                    ua to headers
                }
                StreamHeaderProfile.VLC -> {
                    val headers = LinkedHashMap<String, String>()
                    withoutUa.forEach { (k, v) ->
                        if (!k.equals("Referer", ignoreCase = true) &&
                            !k.equals("Origin", ignoreCase = true)
                        ) {
                            headers[k] = v
                        }
                    }
                    headers["Accept"] = "*/*"
                    VLC_USER_AGENT to headers
                }
                StreamHeaderProfile.SAME_ORIGIN_BROWSER -> {
                    val headers = LinkedHashMap<String, String>(withoutUa)
                    headers["Accept"] = "*/*"
                    val origin = extractOrigin(streamUrl)
                    if (origin != null) {
                        headers["Origin"] = origin
                        headers["Referer"] = "$origin/"
                    }
                    DEFAULT_USER_AGENT to headers
                }
                StreamHeaderProfile.LAVF -> {
                    val headers = LinkedHashMap<String, String>()
                    withoutUa.forEach { (k, v) ->
                        if (!k.equals("Referer", ignoreCase = true) &&
                            !k.equals("Origin", ignoreCase = true)
                        ) {
                            headers[k] = v
                        }
                    }
                    headers["Accept"] = "*/*"
                    LAVF_USER_AGENT to headers
                }
            }
        }

        private fun extractBasicAuthHeader(url: String): String? {
            return runCatching {
                val rawUserInfo = java.net.URI(url).rawUserInfo?.takeIf { it.isNotBlank() }
                    ?: return@runCatching null
                val decoded = runCatching {
                    URLDecoder.decode(rawUserInfo.replace("+", "%2B"), "UTF-8")
                }.getOrDefault(rawUserInfo)
                val token = Base64.getEncoder().encodeToString(decoded.toByteArray(Charsets.UTF_8))
                "Basic $token"
            }.getOrNull()
        }

        private fun extractOrigin(url: String): String? {
            return runCatching {
                val uri = java.net.URI(url)
                val scheme = uri.scheme?.takeIf { it.equals("http", true) || it.equals("https", true) }
                    ?: return@runCatching null
                val host = uri.host?.takeIf { it.isNotBlank() } ?: return@runCatching null
                if (uri.port > 0) "$scheme://$host:${uri.port}" else "$scheme://$host"
            }.getOrNull()
        }

        fun autoQualityOption(dataSaverEnabled: Boolean) = VideoQualityOption(
            id = AUTO_QUALITY_ID,
            label = if (dataSaverEnabled) "Auto (Data Saver)" else "Auto (Adaptive)",
            height = Int.MAX_VALUE,
            bitrate = Int.MAX_VALUE,
            isAuto = true,
            subtitle = if (dataSaverEnabled) "Caps around 480p · 950 kbps" else "Matches network speed"
        )

        fun buildPresetQualityOptions(): List<VideoQualityOption> = listOf(
            QualityCapPreset.CAP_MAX,
            QualityCapPreset.CAP_720P,
            QualityCapPreset.CAP_480P,
            QualityCapPreset.CAP_360P
        ).map { preset ->
            VideoQualityOption(
                id = preset.id,
                label = preset.label,
                height = if (preset.maxHeight == Int.MAX_VALUE) 1080 else preset.maxHeight,
                bitrate = preset.maxBitrateBps,
                capPreset = preset,
                subtitle = preset.subtitle
            )
        }

        fun buildDefaultQualityOptions(currentDataSaverEnabled: Boolean): List<VideoQualityOption> =
            listOf(autoQualityOption(currentDataSaverEnabled)) + buildPresetQualityOptions()
    }
}

internal enum class StreamHeaderProfile {
    DEFAULT,
    VLC,
    SAME_ORIGIN_BROWSER,
    LAVF
}

internal data class CachedStreamProbe(
    val result: StreamProbeResult,
    val cachedAtMs: Long
)

internal sealed interface StreamProbeResult {
    data class Ready(
        val profile: StreamHeaderProfile,
        val contentTypeIsHls: Boolean = false,
        val resolvedUrl: String? = null
    ) : StreamProbeResult

    data class HttpFailure(val responseCode: Int) : StreamProbeResult
    data object BypassToPlayer : StreamProbeResult
}

private class InMemoryStreamCookieJar : CookieJar {
    private val cookiesByHost = ConcurrentHashMap<String, List<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val host = url.host.lowercase(Locale.US)
        val merged = LinkedHashMap<String, Cookie>()
        cookiesByHost[host].orEmpty().forEach { c ->
            merged["${c.name}|${c.path}"] = c
        }
        cookies.forEach { c ->
            merged["${c.name}|${c.path}"] = c
        }
        cookiesByHost[host] = merged.values.toList()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val matching = ArrayList<Cookie>()
        for (list in cookiesByHost.values) {
            for (c in list) {
                if (c.expiresAt >= now && c.matches(url)) {
                    matching.add(c)
                }
            }
        }
        return matching
    }

    fun clear() {
        cookiesByHost.clear()
    }
}

enum class PlaybackEngine {
    EXO_PLAYER,
    LIB_VLC
}
