package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.BehindLiveWindowException

enum class PlaybackErrorKind {
    GEO_BLOCKED,
    SERVER_OFFLINE,
    CONNECTION,
    OTHER
}

sealed interface PlaybackUiState {
    data object Idle : PlaybackUiState
    data object Loading : PlaybackUiState
    data object Buffering : PlaybackUiState
    data class Playing(val isPaused: Boolean = false) : PlaybackUiState
    data class Error(
        val headline: String,
        val kind: PlaybackErrorKind = PlaybackErrorKind.OTHER,
        val errorCodeName: String = "",
        val occurrenceId: Long = System.nanoTime()
    ) : PlaybackUiState
}

enum class QualityCapPreset(
    val id: String,
    val label: String,
    val shortChipLabel: String,
    val subtitle: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxBitrateBps: Int
) {
    CAP_360P(
        id = "cap_360p",
        label = "360p · Low Data",
        shortChipLabel = "360p",
        subtitle = "~600 kbps · Saves mobile data",
        maxWidth = 640,
        maxHeight = 360,
        maxBitrateBps = 600_000
    ),
    CAP_480P(
        id = "cap_480p",
        label = "480p · Data Saver",
        shortChipLabel = "480p",
        subtitle = "~1.1 Mbps · Smooth on cellular",
        maxWidth = 854,
        maxHeight = 480,
        maxBitrateBps = 1_100_000
    ),
    CAP_720P(
        id = "cap_720p",
        label = "720p · HD",
        shortChipLabel = "720p",
        subtitle = "~2.8 Mbps · Balanced clarity",
        maxWidth = 1280,
        maxHeight = 720,
        maxBitrateBps = 2_800_000
    ),
    CAP_MAX(
        id = "cap_max",
        label = "Max · Best Available",
        shortChipLabel = "Max",
        subtitle = "No bitrate cap",
        maxWidth = Int.MAX_VALUE,
        maxHeight = Int.MAX_VALUE,
        maxBitrateBps = Int.MAX_VALUE
    )
}

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val bitrate: Int,
    val isAuto: Boolean = false,
    val trackGroup: TrackGroup? = null,
    val trackIndex: Int = -1,
    val capPreset: QualityCapPreset? = null,
    val subtitle: String? = null
)

data class AudioTrackOption(
    val id: String,
    val label: String,
    val language: String? = null,
    val channelCount: Int = -1,
    val bitrate: Int = -1,
    val isAuto: Boolean = false,
    val trackGroup: TrackGroup? = null,
    val trackIndex: Int = -1,
    val vlcTrackId: Int? = null
)

@OptIn(UnstableApi::class)
object PlaybackErrorMapper {
    fun isBehindLiveWindow(error: PlaybackException): Boolean =
        isBehindLiveWindow(error.errorCode, error.cause)

    fun isBehindLiveWindow(errorCode: Int, cause: Throwable?): Boolean {
        if (errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) return true
        return hasCause(cause, BehindLiveWindowException::class.java)
    }

    fun isHttpForbiddenOrUnauthorized(error: PlaybackException): Boolean {
        val httpError = findCause(error.cause, HttpDataSource.InvalidResponseCodeException::class.java)
            ?: return false
        return httpError.responseCode == 401 || httpError.responseCode == 403
    }

    fun isManifestOrContainerParsingError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
    }

    private fun <T : Throwable> hasCause(throwable: Throwable?, target: Class<T>): Boolean =
        findCause(throwable, target) != null

    private fun <T : Throwable> findCause(throwable: Throwable?, target: Class<T>): T? {
        var current = throwable
        var depth = 0
        while (current != null && depth < 12) {
            if (target.isInstance(current)) {
                @Suppress("UNCHECKED_CAST")
                return current as T
            }
            current = current.cause
            depth++
        }
        return null
    }

    fun map(error: PlaybackException): PlaybackUiState.Error =
        mapError(
            errorCode = error.errorCode,
            errorCodeName = error.errorCodeName,
            cause = error.cause
        )

    fun mapHttpStatusCode(responseCode: Int, errorCodeName: String = "HTTP_$responseCode"): PlaybackUiState.Error {
        val (headline, kind) = when (responseCode) {
            401, 403 -> "Geo-blocked" to PlaybackErrorKind.GEO_BLOCKED
            404, 410 -> "Server Offline" to PlaybackErrorKind.SERVER_OFFLINE
            in 500..599 -> "Server Offline" to PlaybackErrorKind.SERVER_OFFLINE
            else -> "HTTP $responseCode" to PlaybackErrorKind.SERVER_OFFLINE
        }
        return PlaybackUiState.Error(
            headline = headline,
            kind = kind,
            errorCodeName = errorCodeName
        )
    }

    fun mapError(
        errorCode: Int,
        errorCodeName: String = "",
        cause: Throwable? = null
    ): PlaybackUiState.Error {
        val invalidResponse = findCause(cause, HttpDataSource.InvalidResponseCodeException::class.java)
        if (invalidResponse != null) {
            return mapHttpStatusCode(invalidResponse.responseCode, errorCodeName)
        }
        val httpException = findCause(cause, HttpDataSource.HttpDataSourceException::class.java)
        val (headline, kind) = when {
            isBehindLiveWindow(errorCode, cause) -> {
                "Reconnecting to Live" to PlaybackErrorKind.CONNECTION
            }
            httpException != null -> {
                "Connection Error" to PlaybackErrorKind.CONNECTION
            }
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> {
                "Connection Error" to PlaybackErrorKind.CONNECTION
            }
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> {
                "Connection Timeout" to PlaybackErrorKind.CONNECTION
            }
            errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> {
                "Unsupported Stream" to PlaybackErrorKind.SERVER_OFFLINE
            }
            errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED -> {
                "Decoder Error" to PlaybackErrorKind.SERVER_OFFLINE
            }
            else -> {
                "Stream Unavailable" to PlaybackErrorKind.OTHER
            }
        }

        return PlaybackUiState.Error(
            headline = headline,
            kind = kind,
            errorCodeName = errorCodeName
        )
    }
}

