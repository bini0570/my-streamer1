package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.sports.TvGuideDiffSummary
import com.example.data.sports.TvGuideUpdateUiState
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary

/**
 * Compact banner shown ONLY when LiveSoccerTV has changes compared to the locally saved
 * TV guide. Applying the update merges additions, updates, and expired removals incrementally
 * without clearing existing integrated TV channels.
 */
@Composable
fun TvGuideUpdateBanner(
    state: TvGuideUpdateUiState,
    onUpdateClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val diff = state.diff ?: return
    Surface(
        color = BroadcastSurface,
        border = BorderStroke(0.75.dp, BroadcastHairline),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("tv_guide_update_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(BroadcastDeepEmerald, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LiveTv,
                    contentDescription = null,
                    tint = BroadcastEmerald,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.tv_guide_update_banner_title),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatTvGuideDiffSummary(diff),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = onUpdateClick,
                color = BroadcastEmerald,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .testTag("tv_guide_banner_update_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.tv_guide_update_action),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = BroadcastOnAccent,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = onDismissClick,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("tv_guide_banner_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = BroadcastTextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

internal fun formatTvGuideDiffSummary(diff: TvGuideDiffSummary): String {
    val parts = ArrayList<String>(3)
    if (diff.addedMatches > 0) parts += "+${diff.addedMatches} new"
    if (diff.updatedMatches > 0) parts += "~${diff.updatedMatches} updated"
    if (diff.removedMatches > 0) parts += "-${diff.removedMatches} old"
    if (parts.isEmpty()) {
        if (diff.addedChannels > 0) parts += "+${diff.addedChannels} channels"
        if (diff.removedChannels > 0) parts += "-${diff.removedChannels} channels"
    }
    return parts.joinToString(" · ").ifEmpty { "Changes found on LiveSoccerTV" }
}
