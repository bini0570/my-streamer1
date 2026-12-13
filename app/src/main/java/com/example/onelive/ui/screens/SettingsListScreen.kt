package com.example.onelive.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.onelive.data.OneLivePreferences
import com.example.onelive.data.PlaylistEntity
import com.example.onelive.tvguide.TvGuideSource
import com.example.onelive.tvguide.TvGuideUiState
import com.example.onelive.ui.theme.AppThemeMode
import com.example.onelive.ui.theme.EmeraldLive
import com.example.onelive.ui.theme.HairlineGray
import com.example.onelive.ui.theme.InkMuted
import com.example.onelive.ui.theme.InkPrimary
import com.example.onelive.ui.theme.InkSecondary
import com.example.onelive.ui.theme.PaperWhite
import com.example.onelive.ui.theme.PearlCanvas
import com.example.onelive.ui.theme.SoftSlateRail
import com.example.onelive.ui.theme.VermilionRed
import com.example.onelive.viewmodel.PlaylistImportUiState

@Composable
fun SettingsListScreen(
    preferences: OneLivePreferences,
    playlists: List<PlaylistEntity>,
    importState: PlaylistImportUiState,
    tvGuideUiState: TvGuideUiState = TvGuideUiState(),
    onSelectTheme: ((AppThemeMode) -> Unit)? = null,
    onToggleDataSaver: (Boolean) -> Unit,
    onToggleShowBuiltIn: (Boolean) -> Unit,
    onToggleHideWebFeeds: (Boolean) -> Unit,
    onImportPlaylistUrl: (String) -> Unit,
    onRemovePlaylist: (String) -> Unit,
    onCheckGuideUpdates: (() -> Unit)? = null,
    onApplyGuideUpdate: (() -> Unit)? = null,
    onClearCaches: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var urlInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 32.dp),
        modifier = modifier
            .fillMaxSize()
            .background(PearlCanvas)
            .testTag("settings_list_screen")
    ) {
        item("hdr_playback") {
            SectionCaption("APPEARANCE & PLAYBACK")
        }

        if (onSelectTheme != null) {
            item("row_theme_mode") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PaperWhite)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "App Theme",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SoftSlateRail, RoundedCornerShape(8.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            val active = preferences.themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        color = if (active) PaperWhite else Color.Transparent,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectTheme(mode) }
                                    .padding(vertical = 8.dp)
                                    .testTag("settings_theme_${mode.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (active) VermilionRed else InkSecondary,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
            }
        }

        item("row_data_saver") {
            EditorialToggleRow(
                title = "Data Saver (480p Limit)",
                subtitle = "Caps stream bitrate and resolution on mobile networks",
                checked = preferences.dataSaverEnabled,
                onCheckedChange = onToggleDataSaver,
                tag = "settings_data_saver_switch"
            )
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        item("row_hide_web") {
            EditorialToggleRow(
                title = "Direct Streams Only",
                subtitle = "Hide YouTube / Dailymotion HTML links from live TV list",
                checked = preferences.hideWebFeeds,
                onCheckedChange = onToggleHideWebFeeds,
                tag = "settings_hide_web_switch"
            )
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        item("row_builtin") {
            EditorialToggleRow(
                title = "Built-in Sports.m3u",
                subtitle = "Include pre-bundled global channels",
                checked = preferences.showBuiltInPlaylist,
                onCheckedChange = onToggleShowBuiltIn,
                tag = "settings_builtin_switch"
            )
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        item("hdr_guide") {
            SectionCaption("WORLDWIDE TV GUIDE (6 SITES)")
        }

        item("row_guide_sync") {
            val hasPending = tvGuideUiState.pendingDiff?.hasChanges == true
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaperWhite)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = TvGuideSource.entries.joinToString(" · ") { it.displayName },
                    style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary, fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = if (tvGuideUiState.savedMatchCount > 0) {
                        "${tvGuideUiState.savedMatchCount} matches & ${tvGuideUiState.savedChannelCount} broadcast entries saved locally"
                    } else {
                        "Fetches worldwide football channels once per day and saves offline"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = {
                        if (hasPending) onApplyGuideUpdate?.invoke() else onCheckGuideUpdates?.invoke()
                    },
                    enabled = !tvGuideUiState.isSyncing && (onCheckGuideUpdates != null || hasPending),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasPending) EmeraldLive else InkPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_sync_tv_guide_btn")
                ) {
                    if (tvGuideUiState.isSyncing) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text(
                            text = if (hasPending) {
                                "Apply Incremental Update (+${tvGuideUiState.pendingDiff?.addedMatches ?: 0})"
                            } else {
                                "Check 6-Site TV Guide Updates"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                tvGuideUiState.statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall.copy(color = EmeraldLive, fontWeight = FontWeight.SemiBold)
                    )
                }
            }
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        item("hdr_m3u") {
            SectionCaption("M3U & M3U8 PLAYLISTS")
        }

        item("row_m3u_import") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaperWhite)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    placeholder = {
                        Text(stringResource(R.string.settings_custom_m3u_hint), color = InkMuted)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = PearlCanvas,
                        unfocusedContainerColor = PearlCanvas,
                        focusedBorderColor = VermilionRed,
                        unfocusedBorderColor = HairlineGray,
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_m3u_input")
                )

                val loading = importState is PlaylistImportUiState.Loading
                Button(
                    onClick = {
                        val clean = urlInput.trim()
                        if (clean.isNotEmpty()) {
                            onImportPlaylistUrl(clean)
                            urlInput = ""
                        }
                    },
                    enabled = urlInput.trim().isNotEmpty() && !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = VermilionRed),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_m3u_add_btn")
                ) {
                    if (loading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text(stringResource(R.string.settings_custom_m3u_load), fontWeight = FontWeight.Bold)
                    }
                }

                when (importState) {
                    is PlaylistImportUiState.Success -> {
                        Text(
                            text = importState.message,
                            style = MaterialTheme.typography.bodySmall.copy(color = EmeraldLive, fontWeight = FontWeight.SemiBold)
                        )
                    }
                    is PlaylistImportUiState.Error -> {
                        Text(
                            text = importState.message,
                            style = MaterialTheme.typography.bodySmall.copy(color = VermilionRed)
                        )
                    }
                    else -> Unit
                }
            }
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        playlists.forEach { pl ->
            item("pl_${pl.id}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PaperWhite)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${pl.channelCount} channels · ${if (pl.isBuiltIn) "Built-in" else "Saved Link"}",
                            style = MaterialTheme.typography.labelSmall.copy(color = InkMuted)
                        )
                    }
                    if (!pl.isBuiltIn) {
                        IconButton(onClick = { onRemovePlaylist(pl.id) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = VermilionRed)
                        }
                    }
                }
                HorizontalDivider(color = HairlineGray, thickness = 0.5.dp)
            }
        }

        item("hdr_safety") {
            SectionCaption("STABILITY & CRASH SHIELD")
        }

        item("row_safety") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaperWhite)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Crash Protection & Freeze Watchdog: Active",
                    style = MaterialTheme.typography.bodyMedium.copy(color = EmeraldLive, fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "14s stream timeout recovery and instant crash protection keep OneLive smooth and lightweight.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (onClearCaches != null) {
                    OutlinedButton(
                        onClick = onClearCaches,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_caches_btn")
                    ) {
                        Text("Clear Image & Guide Cache", color = InkPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        item("footer") {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "OneLive v${BuildConfig.VERSION_NAME} · Media3 ExoPlayer",
                style = MaterialTheme.typography.labelSmall.copy(color = InkMuted),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun SectionCaption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            color = InkSecondary,
            letterSpacing = 0.9.sp,
            fontWeight = FontWeight.Bold
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
    )
}

@Composable
private fun EditorialToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(PaperWhite)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = VermilionRed,
                uncheckedThumbColor = InkSecondary,
                uncheckedTrackColor = SoftSlateRail
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
