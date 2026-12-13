package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entities.ChannelEntity
import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDirectoryItem
import com.example.data.sports.SportEvent
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.glassSpecularBorder

private enum class OmniSearchScope(val label: String) {
    ALL("All"),
    MATCHES("Matches"),
    CHANNELS("Live TV"),
    LEAGUES("Leagues")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchSheet(
    matches: List<SportEvent>,
    channels: List<ChannelEntity>,
    leagues: List<LeagueDirectoryItem>,
    matchedChannelsByEventId: Map<String, List<ChannelEntity>>,
    initialQuery: String = "",
    onDismiss: () -> Unit,
    onMatchClick: (SportEvent) -> Unit,
    onChannelClick: (ChannelEntity) -> Unit,
    onLeagueClick: (LeagueDirectoryItem) -> Unit
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var scope by rememberSaveable { mutableStateOf(OmniSearchScope.ALL) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val q = query.trim()
    val filteredMatches = remember(matches, q, scope) {
        if (scope != OmniSearchScope.ALL && scope != OmniSearchScope.MATCHES) emptyList()
        else if (q.isEmpty()) matches.filter { it.isConfirmedLive }.take(6)
        else matches.filter { ev ->
            ev.title.contains(q, ignoreCase = true) ||
                ev.competitionName.contains(q, ignoreCase = true) ||
                ev.homeTeam?.name?.contains(q, ignoreCase = true) == true ||
                ev.awayTeam?.name?.contains(q, ignoreCase = true) == true
        }.take(20)
    }

    val filteredChannels = remember(channels, q, scope) {
        if (scope != OmniSearchScope.ALL && scope != OmniSearchScope.CHANNELS) emptyList()
        else if (q.isEmpty()) channels.filter { it.isFavorite }.take(8).ifEmpty { channels.take(6) }
        else channels.filter { ch ->
            ch.name.contains(q, ignoreCase = true) ||
                ch.groupTitle.contains(q, ignoreCase = true)
        }.take(30)
    }

    val filteredLeagues = remember(leagues, q, scope) {
        if (scope != OmniSearchScope.ALL && scope != OmniSearchScope.LEAGUES) emptyList()
        else if (q.isEmpty()) leagues.take(8)
        else leagues.filter { item ->
            item.name.contains(q, ignoreCase = true) ||
                item.countrySection.contains(q, ignoreCase = true)
        }.take(20)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BroadcastSurface,
        contentColor = BroadcastTextPrimary,
        modifier = Modifier.testTag("global_search_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            text = "Search matches, teams, TV channels, or leagues…",
                            color = BroadcastTextTertiary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = BroadcastCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.testTag("global_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear",
                                    tint = BroadcastTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BroadcastElevated,
                        unfocusedContainerColor = BroadcastElevated,
                        focusedBorderColor = BroadcastCyan,
                        unfocusedBorderColor = BroadcastHairline,
                        focusedTextColor = BroadcastTextPrimary,
                        unfocusedTextColor = BroadcastTextPrimary,
                        cursorColor = BroadcastCyan
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("global_search_input")
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(OmniSearchScope.entries) { opt ->
                    val selected = scope == opt
                    Surface(
                        onClick = { scope = opt },
                        color = if (selected) BroadcastEmerald else BroadcastElevated,
                        shape = CircleShape,
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) BroadcastEmerald else BroadcastHairline
                        )
                    ) {
                        Text(
                            text = opt.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (selected) BroadcastOnAccent else BroadcastTextSecondary
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (filteredMatches.isNotEmpty()) {
                    item(key = "gs_matches_hdr") {
                        StudioSectionHeader(
                            title = if (q.isEmpty()) "Live Now" else "Matches",
                            badge = "${filteredMatches.size}",
                            accentColor = BroadcastCoral
                        )
                    }
                    items(filteredMatches, key = { "gs_m_${it.id}" }) { ev ->
                        val hasTv = !matchedChannelsByEventId[ev.id].isNullOrEmpty()
                        Surface(
                            onClick = {
                                onDismiss()
                                onMatchClick(ev)
                            },
                            color = BroadcastElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = glassSpecularBorder(
                                accentColor = if (ev.isConfirmedLive) BroadcastCoral else null,
                                width = 0.75.dp
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SportsSoccer,
                                    contentDescription = null,
                                    tint = if (ev.isConfirmedLive) BroadcastCoral else BroadcastCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ev.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = BroadcastTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(ev.competitionName)
                                            if (ev.status == EventStatus.LIVE) append(" · ${ev.statusDetail.ifBlank { "LIVE" }}")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (ev.isConfirmedLive) BroadcastCoral else BroadcastTextSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (hasTv) {
                                    Surface(
                                        color = BroadcastDeepEmerald,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "TV",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = BroadcastBrightEmerald
                                            ),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredChannels.isNotEmpty()) {
                    item(key = "gs_channels_hdr") {
                        StudioSectionHeader(
                            title = if (q.isEmpty()) "Quick Live TV" else "Live TV Channels",
                            badge = "${filteredChannels.size}",
                            accentColor = BroadcastCyan,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(filteredChannels, key = { "gs_c_${it.id}" }) { ch ->
                        Surface(
                            onClick = {
                                onDismiss()
                                onChannelClick(ch)
                            },
                            color = BroadcastElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.75.dp, BroadcastHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ChannelLogoBox(
                                    logoUrl = ch.logoUrl,
                                    channelName = ch.name,
                                    size = 34.dp,
                                    cornerRadius = 8.dp,
                                    isOffline = ch.isOffline
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = BroadcastTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (ch.groupTitle.isNotBlank()) {
                                        Text(
                                            text = ch.groupTitle,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = BroadcastTextSecondary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Watch",
                                    tint = BroadcastBrightEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (filteredLeagues.isNotEmpty()) {
                    item(key = "gs_leagues_hdr") {
                        StudioSectionHeader(
                            title = "Leagues & Cups",
                            badge = "${filteredLeagues.size}",
                            accentColor = BroadcastEmerald,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(filteredLeagues, key = { "gs_l_${it.slug}" }) { league ->
                        Surface(
                            onClick = {
                                onDismiss()
                                onLeagueClick(league)
                            },
                            color = BroadcastElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.75.dp, BroadcastHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!league.logoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = league.logoUrl,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.LiveTv,
                                        contentDescription = null,
                                        tint = BroadcastCyanText,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = league.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = BroadcastTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${league.countryFlag} ${league.countrySection}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = BroadcastTextSecondary
                                        ),
                                        maxLines = 1
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = BroadcastTextTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (filteredMatches.isEmpty() && filteredChannels.isEmpty() && filteredLeagues.isEmpty()) {
                    item(key = "gs_empty") {
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyStatePanel(
                            icon = Icons.Filled.Search,
                            title = "No results for \"$q\"",
                            description = "Try searching a club name, TV network, or competition."
                        )
                    }
                }
            }
        }
    }
}
