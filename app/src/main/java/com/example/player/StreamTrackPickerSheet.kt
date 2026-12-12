package com.example.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary

enum class TrackPickerTab {
    QUALITY,
    AUDIO
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamTrackPickerSheet(
    initialTab: TrackPickerTab = TrackPickerTab.QUALITY,
    qualityOptions: List<VideoQualityOption>,
    selectedQualityId: String,
    activeResolution: String?,
    audioOptions: List<AudioTrackOption>,
    selectedAudioId: String,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onSelectAudio: (AudioTrackOption) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    val dismissSheet: () -> Unit = {
        sheetScope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onDismiss()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BroadcastSurface,
        contentColor = BroadcastTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .testTag("stream_track_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Quality & Audio",
                style = MaterialTheme.typography.titleLarge.copy(
                    color = BroadcastTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )

            // Segmented tab selector: Quality | Audio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrackTabChip(
                    label = if (activeResolution != null) "Quality · $activeResolution" else "Quality",
                    icon = Icons.Filled.HighQuality,
                    selected = activeTab == TrackPickerTab.QUALITY,
                    onClick = { activeTab = TrackPickerTab.QUALITY },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("track_tab_quality")
                )
                val audioCount = (audioOptions.size - 1).coerceAtLeast(0)
                TrackTabChip(
                    label = if (audioCount > 1) "Audio ($audioCount)" else "Audio",
                    icon = Icons.Filled.Audiotrack,
                    selected = activeTab == TrackPickerTab.AUDIO,
                    onClick = { activeTab = TrackPickerTab.AUDIO },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("track_tab_audio")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (activeTab) {
                    TrackPickerTab.QUALITY -> {
                        qualityOptions.forEach { option ->
                            val selected = option.id == selectedQualityId
                            val label = if (option.isAuto && activeResolution != null) {
                                "${option.label} · $activeResolution"
                            } else {
                                option.label
                            }
                            TrackOptionRow(
                                label = label,
                                subtitle = option.subtitle,
                                isMono = !option.isAuto && option.capPreset == null,
                                selected = selected,
                                testTag = "quality_option_${option.id}",
                                onClick = {
                                    onSelectQuality(option)
                                    dismissSheet()
                                }
                            )
                        }
                    }

                    TrackPickerTab.AUDIO -> {
                        audioOptions.forEach { option ->
                            val selected = option.id == selectedAudioId
                            TrackOptionRow(
                                label = option.label,
                                subtitle = null,
                                isMono = false,
                                selected = selected,
                                testTag = "audio_option_${option.id}",
                                onClick = {
                                    onSelectAudio(option)
                                    dismissSheet()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun TrackTabChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (selected) BroadcastDeepEmerald else BroadcastElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) BroadcastBrightEmerald else BroadcastTextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = if (selected) BroadcastBrightEmerald else BroadcastTextSecondary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    subtitle: String? = null,
    isMono: Boolean,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) BroadcastDeepEmerald else BroadcastElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (selected) BroadcastBrightEmerald else BroadcastTextPrimary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontFeatureSettings = if (isMono) "tnum" else null
                )
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextSecondary
                    )
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Selected",
                tint = BroadcastBrightEmerald,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
