package com.example.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary

const val MAX_AUTO_RETRIES = 2
const val MAX_AUTO_RETRIES_WITH_BACKUP = 1
const val MAX_AUTO_SKIPS = 8
const val AUTO_SKIP_DELAY_MS = 450L
const val AUTO_RETRY_BASE_DELAY_MS = 1_100L
const val AUTO_RETRY_STEP_DELAY_MS = 750L

sealed interface AutoRecoveryDecision {
    data class RetryCurrent(
        val delayMs: Long,
        val attemptNumber: Int,
        val maxAttempts: Int
    ) : AutoRecoveryDecision

    data class SwitchToBackup(val delayMs: Long) : AutoRecoveryDecision
    data object None : AutoRecoveryDecision
}

fun decideAutoRecovery(
    error: PlaybackUiState.Error,
    autoRetryCount: Int,
    triedCount: Int,
    hasNextBackup: Boolean
): AutoRecoveryDecision {
    if (error.errorCodeName.equals("OFFLINE", ignoreCase = true)) {
        return AutoRecoveryDecision.None
    }
    val canSwitchBackup = hasNextBackup && triedCount <= MAX_AUTO_SKIPS
    return when (error.kind) {
        PlaybackErrorKind.GEO_BLOCKED,
        PlaybackErrorKind.SERVER_OFFLINE,
        PlaybackErrorKind.OTHER -> {
            if (canSwitchBackup) AutoRecoveryDecision.SwitchToBackup(AUTO_SKIP_DELAY_MS)
            else AutoRecoveryDecision.None
        }
        PlaybackErrorKind.CONNECTION -> {
            val isStallOrEnded = error.errorCodeName == PlayerManager.ERROR_CODE_LOAD_TIMEOUT ||
                error.errorCodeName == "STATE_ENDED"
            if (isStallOrEnded && canSwitchBackup) {
                return AutoRecoveryDecision.SwitchToBackup(AUTO_SKIP_DELAY_MS)
            }
            val retryBudget = if (canSwitchBackup) MAX_AUTO_RETRIES_WITH_BACKUP else MAX_AUTO_RETRIES
            when {
                autoRetryCount < retryBudget -> AutoRecoveryDecision.RetryCurrent(
                    delayMs = AUTO_RETRY_BASE_DELAY_MS + autoRetryCount * AUTO_RETRY_STEP_DELAY_MS,
                    attemptNumber = autoRetryCount + 1,
                    maxAttempts = retryBudget
                )
                canSwitchBackup -> AutoRecoveryDecision.SwitchToBackup(AUTO_SKIP_DELAY_MS)
                else -> AutoRecoveryDecision.None
            }
        }
    }
}

@Composable
fun CompactPlayerLoadingPill(
    isBuffering: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface.copy(alpha = 0.90f),
        shape = RoundedCornerShape(100.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                color = BroadcastBrightEmerald,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isBuffering) "Buffering…" else "Connecting…",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun CompactPlayerErrorPill(
    headline: String,
    statusLabel: String?,
    isAutoRecovering: Boolean,
    canGoNext: Boolean,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    retryTestTag: String,
    nextTestTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(100.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isAutoRecovering) {
                CircularProgressIndicator(
                    color = BroadcastAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = BroadcastCoral,
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = headline,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (statusLabel != null) {
                Text(
                    text = "· $statusLabel",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onRetry,
                modifier = Modifier
                    .size(36.dp)
                    .testTag(retryTestTag)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Retry",
                    tint = BroadcastTextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (canGoNext) {
                IconButton(
                    onClick = onNext,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag(nextTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next channel",
                        tint = BroadcastTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
