package com.example.onelive.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import com.example.BuildConfig
import com.example.R
import com.example.onelive.data.OneLivePreferences
import com.example.onelive.data.PlaylistEntity
import com.example.onelive.data.PreferredEngine
import com.example.onelive.ui.theme.CobaltPrimary
import com.example.onelive.ui.theme.DeckBorder
import com.example.onelive.ui.theme.DeckElevated
import com.example.onelive.ui.theme.DeckSurface
import com.example.onelive.ui.theme.LiveCrimson
import com.example.onelive.ui.theme.SignalEmerald
import com.example.onelive.ui.theme.TextMuted
import com.example.onelive.ui.theme.TextPrimary
import com.example.onelive.ui.theme.TextSecondary
import com.example.onelive.ui.theme.deckBorder
import com.example.onelive.viewmodel.PlaylistImportUiState

@Composable
fun SettingsDeckScreen(
    preferences: OneLivePreferences,
    playlists: List<PlaylistEntity>,
    totalChannels: Int,
    liveMatchCount: Int,
    importState: PlaylistImportUiState,
    onSelectEngine: (PreferredEngine) -> Unit,
    onToggleDataSaver: (Boolean) -> Unit,
    onToggleShowBuiltIn: (Boolean) -> Unit,
    onImportPlaylistUrl: (String) -> Unit,
    onRemovePlaylist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var urlInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("settings_deck_screen")
    ) {
        item("hdr") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "OneLive Control Deck",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatBox("CHANNELS", "$totalChannels", SignalEmerald, Modifier.weight(1f))
                    StatBox("PLAYLISTS", "${playlists.size}", CobaltPrimary, Modifier.weight(1f))
                    StatBox("LIVE GAMES", "$liveMatchCount", LiveCrimson, Modifier.weight(1f))
                }
            }
        }

        // Video Engine Selector
        item("engine_card") {
            Surface(
                color = DeckSurface,
                shape = RoundedCornerShape(16.dp),
                border = deckBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Video Engine",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Choose ExoPlayer, LibVLC, or Auto failover",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PreferredEngine.entries.forEach { eng ->
                            val selected = preferences.preferredEngine == eng
                            Surface(
                                onClick = { onSelectEngine(eng) },
                                color = if (selected) CobaltPrimary else DeckElevated,
                                shape = CircleShape,
                                border = BorderStroke(0.85.dp, if (selected) CobaltPrimary else DeckBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("settings_engine_${eng.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = eng.name,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = if (selected) Color.White else TextSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Switches Card
        item("toggles_card") {
            Surface(
                color = DeckSurface,
                shape = RoundedCornerShape(16.dp),
                border = deckBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToggleRow(
                        title = "Data Saver (480p Cap)",
                        subtitle = "Reduces mobile data usage while streaming",
                        checked = preferences.dataSaverEnabled,
                        onCheckedChange = onToggleDataSaver,
                        tag = "settings_data_saver_switch"
                    )
                    ToggleRow(
                        title = "Built-in Sports.m3u",
                        subtitle = "Include pre-bundled live sports channels",
                        checked = preferences.showBuiltInPlaylist,
                        onCheckedChange = onToggleShowBuiltIn,
                        tag = "settings_builtin_switch"
                    )
                }
            }
        }

        // Custom M3U / M3U8 Playlists Card
        item("m3u_card") {
            Surface(
                color = DeckSurface,
                shape = RoundedCornerShape(16.dp),
                border = deckBorder(CobaltPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_m3u_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.AddLink, contentDescription = null, tint = SignalEmerald)
                        Column {
                            Text(
                                text = "M3U / M3U8 Playlists",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Added links are saved locally until uninstall",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        placeholder = {
                            Text(stringResource(R.string.settings_custom_m3u_hint), color = TextMuted)
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = DeckElevated,
                            unfocusedContainerColor = DeckElevated,
                            focusedBorderColor = CobaltPrimary,
                            unfocusedBorderColor = DeckBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_m3u_input")
                    )

                    val busy = importState is PlaylistImportUiState.Loading
                    Button(
                        onClick = {
                            val clean = urlInput.trim()
                            if (clean.isNotEmpty()) {
                                onImportPlaylistUrl(clean)
                                urlInput = ""
                            }
                        },
                        enabled = urlInput.trim().isNotEmpty() && !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = Color(0xFF041A0E)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_m3u_add_btn")
                    ) {
                        if (busy) {
                            CircularProgressIndicator(color = Color(0xFF041A0E), strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text(stringResource(R.string.settings_custom_m3u_load), fontWeight = FontWeight.Bold)
                        }
                    }

                    when (importState) {
                        is PlaylistImportUiState.Success -> {
                            Text(
                                text = importState.message,
                                style = MaterialTheme.typography.bodySmall.copy(color = SignalEmerald, fontWeight = FontWeight.SemiBold)
                            )
                        }
                        is PlaylistImportUiState.Error -> {
                            Text(
                                text = importState.message,
                                style = MaterialTheme.typography.bodySmall.copy(color = LiveCrimson)
                            )
                        }
                        else -> Unit
                    }

                    playlists.forEach { pl ->
                        Surface(
                            color = DeckElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.75.dp, DeckBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${pl.channelCount} channels" + if (pl.isBuiltIn) " · Built-in" else " · Saved URL",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (!pl.isBuiltIn) {
                                    IconButton(
                                        onClick = { onRemovePlaylist(pl.id) },
                                        modifier = Modifier.testTag("remove_playlist_${pl.id}")
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove", tint = LiveCrimson)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item("about_footer") {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "OneLive v${BuildConfig.VERSION_NAME} · ExoPlayer + LibVLC",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DeckSurface,
        shape = RoundedCornerShape(14.dp),
        border = deckBorder(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(color = accent, fontWeight = FontWeight.ExtraBold))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SignalEmerald,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = DeckElevated
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
