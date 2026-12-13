package com.example.onelive.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import com.example.onelive.ui.theme.AmberGold
import com.example.onelive.ui.theme.EmeraldLive
import com.example.onelive.ui.theme.EmeraldSoft
import com.example.onelive.ui.theme.HairlineGray
import com.example.onelive.ui.theme.InkMuted
import com.example.onelive.ui.theme.InkPrimary
import com.example.onelive.ui.theme.InkSecondary
import com.example.onelive.ui.theme.PaperWhite
import com.example.onelive.ui.theme.PearlCanvas
import com.example.onelive.ui.theme.SoftSlateRail
import com.example.onelive.ui.theme.VermilionRed
import com.example.onelive.ui.theme.VermilionSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RAIL_ALL = "__ALL__"
private const val RAIL_FAVS = "__FAVS__"
private const val RAIL_ON_AIR = "__ON_AIR__"

private data class RailCategory(
    val key: String,
    val label: String,
    val count: Int
)

@Composable
fun ChannelsSplitScreen(
    channels: List<ChannelEntity>,
    activeChannelId: String?,
    matchLabelsByChannelId: Map<String, String>,
    onChannelClick: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedRail by rememberSaveable { mutableStateOf(RAIL_ALL) }

    val railCategories by produceState(
        initialValue = listOf(RailCategory(RAIL_ALL, "All", channels.size)),
        channels,
        matchLabelsByChannelId
    ) {
        value = withContext(Dispatchers.Default) {
            val favCount = channels.count { it.isFavorite }
            val onAirCount = channels.count { matchLabelsByChannelId.containsKey(it.id) }
            val list = ArrayList<RailCategory>()
            list += RailCategory(RAIL_ALL, "All TV", channels.size)
            list += RailCategory(RAIL_FAVS, "★ Favs", favCount)
            if (onAirCount > 0) {
                list += RailCategory(RAIL_ON_AIR, "On Air", onAirCount)
            }
            channels.groupingBy { it.brandTag }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .forEach { (brand, count) ->
                    list += RailCategory(brand, brand, count)
                }
            list
        }
    }

    val filteredChannels by produceState(
        initialValue = channels,
        channels,
        searchQuery,
        selectedRail,
        matchLabelsByChannelId
    ) {
        value = withContext(Dispatchers.Default) {
            val q = searchQuery.trim()
            channels.asSequence()
                .filter { ch ->
                    when (selectedRail) {
                        RAIL_ALL -> true
                        RAIL_FAVS -> ch.isFavorite
                        RAIL_ON_AIR -> matchLabelsByChannelId.containsKey(ch.id)
                        else -> ch.brandTag.equals(selectedRail, ignoreCase = true)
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
            .background(PearlCanvas)
            .testTag("tv_split_screen")
    ) {
        // Hairline Flat Search Strip (zero rounded card chrome)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PaperWhite)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = InkMuted, modifier = Modifier.size(18.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.tv_search_hint),
                        style = MaterialTheme.typography.bodySmall.copy(color = InkMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    cursorBrush = SolidColor(VermilionRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tv_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = InkSecondary, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = "${filteredChannels.size}",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = InkSecondary,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        HorizontalDivider(color = HairlineGray, thickness = 0.8.dp)

        // Side-by-Side Split IPTV Browser: Left Category Rail + Right Numbered Channel List
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Vertical Category Rail
            LazyColumn(
                modifier = Modifier
                    .width(96.dp)
                    .fillMaxHeight()
                    .background(SoftSlateRail)
                    .testTag("tv_left_rail")
            ) {
                items(railCategories, key = { it.key }) { cat ->
                    val selected = selectedRail == cat.key
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (selected) PaperWhite else Color.Transparent)
                            .clickable { selectedRail = cat.key }
                            .padding(vertical = 12.dp, horizontal = 8.dp)
                            .testTag("rail_${cat.key}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .background(if (selected) VermilionRed else Color.Transparent)
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) VermilionRed else InkPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${cat.count}",
                                style = MaterialTheme.typography.labelSmall.copy(color = InkMuted, fontSize = 9.5.sp)
                            )
                        }
                    }
                    HorizontalDivider(color = HairlineGray.copy(alpha = 0.55f), thickness = 0.5.dp)
                }
            }

            VerticalDivider(color = HairlineGray, thickness = 0.8.dp)

            // Right Borderless Numbered Channel List
            if (filteredChannels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(PaperWhite),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(Icons.Filled.LiveTv, contentDescription = null, tint = InkMuted, modifier = Modifier.size(36.dp))
                        Text("No channels here", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (selectedRail == RAIL_FAVS) {
                                "Tap ★ next to a channel to save it."
                            } else {
                                "Select another category or clear search."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(PaperWhite)
                        .testTag("tv_channel_list")
                ) {
                    itemsIndexed(filteredChannels, key = { _, ch -> ch.id }) { index, ch ->
                        val isPlaying = ch.id == activeChannelId
                        val liveMatch = matchLabelsByChannelId[ch.id]
                        NumberedChannelRow(
                            number = index + 1,
                            channel = ch,
                            isPlaying = isPlaying,
                            liveMatchLabel = liveMatch,
                            onClick = { onChannelClick(ch) },
                            onToggleFavorite = { onToggleFavorite(ch) }
                        )
                        HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberedChannelRow(
    number: Int,
    channel: ChannelEntity,
    isPlaying: Boolean,
    liveMatchLabel: String?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val numText = number.toString().padStart(3, '0')
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isPlaying) VermilionSoft.copy(alpha = 0.45f) else PaperWhite)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("channel_row_${channel.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(
            text = numText,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (isPlaying) VermilionRed else InkMuted,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            modifier = Modifier.width(26.dp)
        )

        ChannelLogo(logoUrl = channel.logoUrl, name = channel.name, size = 34.dp, cornerRadius = 6.dp)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isPlaying) VermilionRed else InkPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (channel.isWebFeed) {
                    Surface(color = SoftSlateRail, shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = "WEB",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = InkSecondary),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            when {
                isPlaying -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = VermilionRed, modifier = Modifier.size(12.dp))
                        Text(
                            text = "Now playing in top theater",
                            style = MaterialTheme.typography.labelSmall.copy(color = VermilionRed, fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }
                }
                !liveMatchLabel.isNullOrBlank() -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LivePulseDot(size = 5.dp, color = EmeraldLive)
                        Text(
                            text = liveMatchLabel,
                            style = MaterialTheme.typography.labelSmall.copy(color = EmeraldLive, fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                else -> {
                    Text(
                        text = buildString {
                            append(channel.brandTag)
                            if (channel.countryCode.isNotBlank()) {
                                append(" · ")
                                append(channel.countryCode)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(color = InkMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .size(30.dp)
                .testTag("channel_fav_${channel.id}")
        ) {
            Icon(
                imageVector = if (channel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Favorite",
                tint = if (channel.isFavorite) AmberGold else InkMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
