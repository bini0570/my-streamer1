package com.example.onelive.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.onelive.data.ChannelEntity
import com.example.onelive.ui.components.ChannelLogo
import com.example.onelive.ui.components.LivePulseDot
import com.example.onelive.ui.theme.CobaltPrimary
import com.example.onelive.ui.theme.CobaltSoftBg
import com.example.onelive.ui.theme.DeckBackground
import com.example.onelive.ui.theme.DeckBorder
import com.example.onelive.ui.theme.DeckElevated
import com.example.onelive.ui.theme.DeckSurface
import com.example.onelive.ui.theme.LiveCrimson
import com.example.onelive.ui.theme.SignalEmerald
import com.example.onelive.ui.theme.StarAmber
import com.example.onelive.ui.theme.TextMuted
import com.example.onelive.ui.theme.TextPrimary
import com.example.onelive.ui.theme.TextSecondary
import com.example.onelive.ui.theme.deckBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SCOPE_ALL = "__ALL__"
private const val SCOPE_FAVORITES = "__FAVS__"
private const val SCOPE_ON_AIR = "__ON_AIR__"

@Composable
fun LiveTvDeckScreen(
    channels: List<ChannelEntity>,
    matchLabelsByChannelId: Map<String, String>,
    onChannelClick: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedScope by rememberSaveable { mutableStateOf(SCOPE_ALL) }

    val brandCategories by produceState(initialValue = emptyList<Pair<String, Int>>(), channels) {
        value = withContext(Dispatchers.Default) {
            channels.groupingBy { it.brandTag }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key to it.value }
                .take(18)
        }
    }

    val favorites = remember(channels) { channels.filter { it.isFavorite } }

    val filtered by produceState(
        initialValue = channels,
        channels,
        searchQuery,
        selectedScope,
        matchLabelsByChannelId
    ) {
        value = withContext(Dispatchers.Default) {
            val q = searchQuery.trim()
            channels.asSequence()
                .filter { ch ->
                    when (selectedScope) {
                        SCOPE_ALL -> true
                        SCOPE_FAVORITES -> ch.isFavorite
                        SCOPE_ON_AIR -> matchLabelsByChannelId.containsKey(ch.id)
                        else -> ch.brandTag.equals(selectedScope, ignoreCase = true)
                    }
                }
                .filter { ch ->
                    q.isEmpty() ||
                        ch.name.contains(q, ignoreCase = true) ||
                        ch.brandTag.contains(q, ignoreCase = true) ||
                        ch.countryCode.contains(q, ignoreCase = true) ||
                        (matchLabelsByChannelId[ch.id]?.contains(q, ignoreCase = true) == true)
                }
                .toList()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("tv_deck_screen")
    ) {
        // Clean OneLive Studio Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(CobaltPrimary, SignalEmerald))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "OneLive",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${filtered.size} live channels ready",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (matchLabelsByChannelId.isNotEmpty()) {
                Surface(
                    onClick = {
                        selectedScope = if (selectedScope == SCOPE_ON_AIR) SCOPE_ALL else SCOPE_ON_AIR
                    },
                    color = if (selectedScope == SCOPE_ON_AIR) LiveCrimson else LiveCrimson.copy(alpha = 0.14f),
                    shape = CircleShape,
                    border = BorderStroke(0.75.dp, LiveCrimson.copy(alpha = 0.55f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        LivePulseDot(
                            size = 5.5.dp,
                            color = if (selectedScope == SCOPE_ON_AIR) Color.White else LiveCrimson
                        )
                        Text(
                            text = "${matchLabelsByChannelId.size} ON AIR",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (selectedScope == SCOPE_ON_AIR) Color.White else LiveCrimson,
                                fontWeight = FontWeight.ExtraBold
                            )
                        )
                    }
                }
            }
        }

        // Fast Search Bar
        Surface(
            color = DeckSurface,
            shape = RoundedCornerShape(14.dp),
            border = deckBorder(if (searchQuery.isNotEmpty()) CobaltPrimary else null),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(44.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search",
                    tint = if (searchQuery.isNotEmpty()) CobaltPrimary else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.tv_search_hint),
                            style = MaterialTheme.typography.bodySmall.copy(color = TextMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        cursorBrush = SolidColor(CobaltPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tv_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Network & Scope Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item("scope_all") {
                DeckScopeChip(
                    label = "All (${channels.size})",
                    selected = selectedScope == SCOPE_ALL,
                    onClick = { selectedScope = SCOPE_ALL },
                    tag = "tv_chip_all"
                )
            }
            item("scope_fav") {
                DeckScopeChip(
                    label = if (favorites.isNotEmpty()) "★ Favorites (${favorites.size})" else "★ Favorites",
                    selected = selectedScope == SCOPE_FAVORITES,
                    accent = StarAmber,
                    onClick = {
                        selectedScope = if (selectedScope == SCOPE_FAVORITES) SCOPE_ALL else SCOPE_FAVORITES
                    },
                    tag = "tv_chip_favorites"
                )
            }
            if (matchLabelsByChannelId.isNotEmpty()) {
                item("scope_on_air") {
                    DeckScopeChip(
                        label = "On Air Matches",
                        selected = selectedScope == SCOPE_ON_AIR,
                        accent = LiveCrimson,
                        onClick = {
                            selectedScope = if (selectedScope == SCOPE_ON_AIR) SCOPE_ALL else SCOPE_ON_AIR
                        },
                        tag = "tv_chip_on_air"
                    )
                }
            }
            items(brandCategories, key = { "brand_${it.first}" }) { (brand, count) ->
                val active = selectedScope.equals(brand, ignoreCase = true)
                DeckScopeChip(
                    label = "$brand · $count",
                    selected = active,
                    onClick = { selectedScope = if (active) SCOPE_ALL else brand },
                    tag = "tv_chip_brand_$brand"
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(Icons.Filled.LiveTv, contentDescription = null, tint = TextMuted, modifier = Modifier.size(44.dp))
                    Text("No channels match", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (selectedScope == SCOPE_FAVORITES) {
                            "Tap ★ on any channel tile to pin it here."
                        } else {
                            "Try another search or add a custom M3U playlist in Settings."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columns = if (maxWidth >= 680.dp) 4 else 2
                val rows = remember(filtered, columns) { filtered.chunked(columns) }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("tv_channel_grid")
                ) {
                    if (selectedScope == SCOPE_ALL && searchQuery.isEmpty() && favorites.isNotEmpty()) {
                        item("fav_quick_strip") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "PINNED FAVORITES",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = StarAmber,
                                        letterSpacing = 1.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(favorites, key = { "pin_${it.id}" }) { ch ->
                                        Surface(
                                            onClick = { onChannelClick(ch) },
                                            color = DeckSurface,
                                            shape = RoundedCornerShape(14.dp),
                                            border = deckBorder(StarAmber, 0.85.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                ChannelLogo(logoUrl = ch.logoUrl, name = ch.name, size = 30.dp)
                                                Text(
                                                    text = ch.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }

                    items(rows, key = { "grid_${it.first().id}" }) { rowChannels ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (ch in rowChannels) {
                                ChannelGridTile(
                                    channel = ch,
                                    matchLabel = matchLabelsByChannelId[ch.id],
                                    onClick = { onChannelClick(ch) },
                                    onToggleFavorite = { onToggleFavorite(ch) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(columns - rowChannels.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckScopeChip(
    label: String,
    selected: Boolean,
    accent: Color = CobaltPrimary,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        color = if (selected) accent else DeckSurface,
        shape = CircleShape,
        border = BorderStroke(0.85.dp, if (selected) accent else DeckBorder),
        modifier = Modifier
            .height(34.dp)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (selected && (accent == SignalEmerald || accent == StarAmber)) {
                        Color(0xFF0A0F14)
                    } else if (selected) {
                        Color.White
                    } else {
                        TextSecondary
                    },
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChannelGridTile(
    channel: ChannelEntity,
    matchLabel: String?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLiveGame = !matchLabel.isNullOrBlank()
    val borderAccent = when {
        isLiveGame -> SignalEmerald
        channel.isFavorite -> StarAmber
        else -> null
    }

    Surface(
        color = DeckSurface,
        shape = RoundedCornerShape(16.dp),
        border = deckBorder(borderAccent, 0.9.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("channel_tile_${channel.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Monitor Bay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.65f)
                    .background(Brush.verticalGradient(listOf(DeckElevated, DeckBackground)))
                    .padding(8.dp)
            ) {
                ChannelLogo(
                    logoUrl = channel.logoUrl,
                    name = channel.name,
                    size = 48.dp,
                    cornerRadius = 12.dp,
                    modifier = Modifier.align(Alignment.Center)
                )

                if (isLiveGame) {
                    Surface(
                        color = LiveCrimson.copy(alpha = 0.2f),
                        shape = CircleShape,
                        border = BorderStroke(0.6.dp, LiveCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            LivePulseDot(size = 4.5.dp, color = LiveCrimson)
                            Text(
                                text = "ON AIR",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.5.sp,
                                    color = LiveCrimson,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                        }
                    }
                } else if (channel.countryCode.isNotBlank()) {
                    Surface(
                        color = CobaltSoftBg,
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = channel.countryCode,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                color = TextSecondary,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp)
                        .testTag("channel_fav_${channel.id}")
                ) {
                    Icon(
                        imageVector = if (channel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Favorite",
                        tint = if (channel.isFavorite) StarAmber else TextMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Bottom Console Info Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = matchLabel ?: channel.brandTag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isLiveGame) SignalEmerald else TextSecondary,
                            fontWeight = if (isLiveGame) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isLiveGame) SignalEmerald else CobaltPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play",
                        tint = if (isLiveGame) Color(0xFF041A0E) else Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
