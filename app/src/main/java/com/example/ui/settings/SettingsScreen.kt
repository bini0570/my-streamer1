package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.entities.PlaylistEntity
import com.example.data.playlist.CustomPlaylistLoadUiState
import com.example.data.preferences.AppPreferences
import com.example.data.sports.TvGuideUpdateStatus
import com.example.data.sports.TvGuideUpdateUiState
import com.example.ui.components.formatTvGuideDiffSummary
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastNavBar
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.RussoOneFamily
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.UpdateSuccessGreen
import com.example.ui.theme.glassSpecularBorder

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    onOpenNotifications: () -> Unit,
    onOpenSound: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleDataSaver: (Boolean) -> Unit = {},
    customPlaylists: List<PlaylistEntity> = emptyList(),
    customPlaylistLoadState: CustomPlaylistLoadUiState = CustomPlaylistLoadUiState(),
    onLoadCustomPlaylistUrl: ((String) -> Unit)? = null,
    onRemoveCustomPlaylist: ((String) -> Unit)? = null,
    tvGuideUpdateState: TvGuideUpdateUiState = TvGuideUpdateUiState(),
    onCheckTvGuideUpdates: (() -> Unit)? = null,
    onApplyTvGuideUpdate: (() -> Unit)? = null
) {

    val activeNotifCategories = listOf(
        preferences.notifyMatchStarting,
        preferences.notifyGoalAlerts,
        preferences.notifyMatchResults,
        preferences.notifyFavoriteTeams,
        preferences.notifyFavoriteLeagues
    ).count { it }
    val notificationsDesc = if (preferences.notificationsEnabled) {
        stringResource(R.string.settings_notifications_active_desc, activeNotifCategories)
    } else {
        stringResource(R.string.settings_notifications_paused_desc)
    }

    val soundDesc = when {
        preferences.soundEnabled && preferences.notificationVibrationEnabled ->
            stringResource(R.string.settings_sound_both_desc)
        preferences.soundEnabled ->
            stringResource(R.string.settings_sound_only_desc)
        preferences.notificationVibrationEnabled ->
            stringResource(R.string.settings_vibration_only_desc)
        else ->
            stringResource(R.string.settings_sound_muted_desc)
    }

    val aboutDesc = stringResource(R.string.settings_app_version_format, BuildConfig.VERSION_NAME)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_main_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("settings_lazy_column")
        ) {
            item(key = "settings_header") {
                PremiumGlassCard(
                    accentColor = BroadcastCyan,
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(BroadcastEmerald, BroadcastCyan)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsSoccer,
                                contentDescription = null,
                                tint = BroadcastOnAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_title).uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.2.sp,
                                    color = BroadcastCyanText
                                )
                            )
                            Text(
                                text = "BINI STREAM STUDIO",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = RussoOneFamily,
                                    fontWeight = FontWeight.Normal,
                                    letterSpacing = 0.5.sp,
                                    color = BroadcastTextPrimary
                                )
                            )
                            Text(
                                text = "Dual-Engine ExoPlayer + LibVLC · v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastTextSecondary,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item(key = "settings_alerts_audio_tiles") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioSectionHeader(
                        title = "Bento Quick Controls",
                        accentColor = BroadcastCyan,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    // 2x2 Bento Grid Row 1: Data Saver Toggle Tile + Alerts Tile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DataSaverBentoTile(
                            enabled = preferences.dataSaverEnabled,
                            onToggle = onToggleDataSaver,
                            modifier = Modifier.weight(1f)
                        )
                        SettingsStudioFeatureTile(
                            icon = Icons.Filled.Notifications,
                            title = stringResource(R.string.settings_notifications_title),
                            description = notificationsDesc,
                            accent = if (preferences.notificationsEnabled) BroadcastCyan else BroadcastTextTertiary,
                            onClick = onOpenNotifications,
                            testTag = "settings_option_notifications",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    // 2x2 Bento Grid Row 2: Sound Tile + About & Dual Engine Tile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsStudioFeatureTile(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            title = stringResource(R.string.settings_sound_title),
                            description = soundDesc,
                            accent = if (preferences.soundEnabled) BroadcastEmerald else BroadcastTextTertiary,
                            onClick = onOpenSound,
                            testTag = "settings_option_sound",
                            modifier = Modifier.weight(1f)
                        )
                        SettingsStudioFeatureTile(
                            icon = Icons.Filled.Info,
                            title = stringResource(R.string.settings_about_title),
                            description = aboutDesc,
                            accent = BroadcastBrightEmerald,
                            onClick = onOpenAbout,
                            testTag = "settings_option_about",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (onLoadCustomPlaylistUrl != null || onCheckTvGuideUpdates != null) {
                item(key = "settings_sources_section_hdr") {
                    StudioSectionHeader(
                        title = "Media Sources & Guide",
                        accentColor = BroadcastEmerald,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }

            if (onLoadCustomPlaylistUrl != null) {
                item(key = "settings_custom_m3u_card") {
                    CustomM3uLinkSettingsCard(
                        customPlaylists = customPlaylists,
                        loadState = customPlaylistLoadState,
                        onLoadUrl = onLoadCustomPlaylistUrl,
                        onRemovePlaylist = onRemoveCustomPlaylist ?: {}
                    )
                }
            }

            if (onCheckTvGuideUpdates != null) {
                item(key = "settings_tv_guide_card") {
                    TvGuideSettingsCard(
                        state = tvGuideUpdateState,
                        onCheckClick = onCheckTvGuideUpdates,
                        onUpdateClick = onApplyTvGuideUpdate ?: {}
                    )
                }
            }
        }
    }
}

@Composable
private fun DataSaverBentoTile(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (enabled) UpdateSuccessGreen else BroadcastTextTertiary
    Surface(
        onClick = { onToggle(!enabled) },
        color = BroadcastSurface,
        shape = RoundedCornerShape(20.dp),
        border = glassSpecularBorder(accentColor = accent.copy(alpha = 0.75f), width = 0.85.dp),
        modifier = modifier.testTag("settings_data_saver_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), BroadcastSurface)
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BroadcastDeepEmerald),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.DataSaverOn,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = UpdateSuccessGreen,
                        uncheckedThumbColor = BroadcastTextSecondary,
                        uncheckedTrackColor = BroadcastElevated,
                        uncheckedBorderColor = BroadcastHairline
                    ),
                    modifier = Modifier.testTag("settings_data_saver_switch")
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.settings_data_saver_title),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (enabled) "480p Cap Active" else "Full HD Unlocked",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (enabled) UpdateSuccessGreen else BroadcastTextSecondary,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DataSaverSettingsCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    PremiumGlassCard(
        modifier = Modifier.testTag("settings_data_saver_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle(!enabled) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = BroadcastDeepEmerald,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.4f)),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.DataSaverOn,
                        contentDescription = null,
                        tint = BroadcastBrightEmerald,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_data_saver_title),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.settings_data_saver_desc),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = BroadcastEmerald,
                    uncheckedThumbColor = BroadcastTextSecondary,
                    uncheckedTrackColor = BroadcastElevated,
                    uncheckedBorderColor = BroadcastHairline
                ),
                modifier = Modifier.testTag("settings_data_saver_switch")
            )
        }
    }
}

@Composable
private fun CustomM3uLinkSettingsCard(
    customPlaylists: List<PlaylistEntity>,
    loadState: CustomPlaylistLoadUiState,
    onLoadUrl: (String) -> Unit,
    onRemovePlaylist: (String) -> Unit
) {
    var linkInput by rememberSaveable { mutableStateOf("") }
    val canLoad = linkInput.trim().isNotEmpty() && !loadState.isLoading

    PremiumGlassCard(
        modifier = Modifier.testTag("settings_custom_m3u_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = BroadcastDeepEmerald,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.4f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = BroadcastBrightEmerald,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_custom_m3u_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.settings_custom_m3u_desc),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = BroadcastTextSecondary
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = linkInput,
                    onValueChange = { linkInput = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.settings_custom_m3u_hint),
                            color = BroadcastTextTertiary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = if (linkInput.isNotEmpty() && !loadState.isLoading) {
                        {
                            IconButton(
                                onClick = { linkInput = "" },
                                modifier = Modifier.testTag("settings_custom_m3u_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = BroadcastTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BroadcastElevated,
                        unfocusedContainerColor = BroadcastElevated,
                        focusedBorderColor = BroadcastEmerald,
                        unfocusedBorderColor = BroadcastHairline,
                        focusedTextColor = BroadcastTextPrimary,
                        unfocusedTextColor = BroadcastTextPrimary,
                        cursorColor = BroadcastBrightEmerald
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_custom_m3u_input")
                )

                Button(
                    onClick = {
                        val clean = linkInput.trim()
                        if (clean.isNotEmpty()) {
                            onLoadUrl(clean)
                        }
                    },
                    enabled = canLoad,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BroadcastEmerald,
                        contentColor = BroadcastOnAccent,
                        disabledContainerColor = BroadcastTextTertiary.copy(alpha = 0.24f),
                        disabledContentColor = BroadcastTextTertiary
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_custom_m3u_load_button")
                ) {
                    if (loadState.isLoading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = BroadcastOnAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.settings_custom_m3u_load),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            if (!loadState.successMessage.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_custom_m3u_success")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = UpdateSuccessGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = loadState.successMessage,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = BroadcastTextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            if (!loadState.errorMessage.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_custom_m3u_error")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = BroadcastCoral,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = loadState.errorMessage,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = BroadcastCoral
                        )
                    )
                }
            }

            if (customPlaylists.isNotEmpty()) {
                HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)
                Text(
                    text = stringResource(R.string.settings_custom_m3u_saved_title),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = BroadcastTextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                customPlaylists.forEach { playlist ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_saved_m3u_${playlist.id}")
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "${playlist.name} (${playlist.channelCount})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = BroadcastTextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playlist.sourceLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastTextTertiary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onRemovePlaylist(playlist.id) },
                            modifier = Modifier.testTag("settings_remove_m3u_${playlist.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.settings_custom_m3u_remove_cd),
                                tint = BroadcastTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvGuideSettingsCard(
    state: TvGuideUpdateUiState,
    onCheckClick: () -> Unit,
    onUpdateClick: () -> Unit
) {
    val isBusy = state.status == TvGuideUpdateStatus.CHECKING ||
        state.status == TvGuideUpdateStatus.UPDATING
    val hasUpdate = state.status == TvGuideUpdateStatus.UPDATE_AVAILABLE &&
        state.diff?.hasChanges == true

    PremiumGlassCard(
        modifier = Modifier.testTag("settings_tv_guide_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = BroadcastDeepEmerald,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.4f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.LiveTv,
                            contentDescription = null,
                            tint = BroadcastBrightEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_tv_guide_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.savedMatchCount > 0) {
                            stringResource(
                                R.string.settings_tv_guide_saved_desc,
                                state.savedMatchCount,
                                state.savedChannelCount
                            )
                        } else {
                            stringResource(R.string.settings_tv_guide_empty_desc)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = BroadcastTextSecondary
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = if (hasUpdate) onUpdateClick else onCheckClick,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BroadcastEmerald,
                        contentColor = BroadcastOnAccent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag(
                        if (hasUpdate) "settings_tv_guide_update_button"
                        else "settings_tv_guide_check_button"
                    )
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = BroadcastOnAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = if (hasUpdate) {
                                stringResource(R.string.tv_guide_update_action)
                            } else {
                                stringResource(R.string.settings_tv_guide_check)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            when {
                hasUpdate && state.diff != null -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_tv_guide_diff_row")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${stringResource(R.string.tv_guide_update_banner_title)} · ${formatTvGuideDiffSummary(state.diff)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = BroadcastBrightEmerald,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = stringResource(R.string.settings_tv_guide_keeps_existing),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastTextSecondary
                                )
                            )
                        }
                    }
                }
                state.status == TvGuideUpdateStatus.UP_TO_DATE -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_tv_guide_up_to_date")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = UpdateSuccessGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_tv_guide_up_to_date),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = BroadcastTextSecondary,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
                state.status == TvGuideUpdateStatus.FAILED && !state.errorMessage.isNullOrBlank() -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_tv_guide_error")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = BroadcastCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = BroadcastCoral
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = BroadcastDeepEmerald,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.4f)),
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BroadcastBrightEmerald,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = BroadcastTextSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = BroadcastTextTertiary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun SettingsStudioFeatureTile(
    icon: ImageVector,
    title: String,
    description: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = BroadcastSurface,
        shape = RoundedCornerShape(20.dp),
        border = glassSpecularBorder(accentColor = accent.copy(alpha = 0.7f), width = 0.85.dp),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), BroadcastSurface)
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BroadcastDeepEmerald),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = BroadcastTextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
