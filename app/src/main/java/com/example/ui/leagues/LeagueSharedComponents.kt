package com.example.ui.leagues

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.cache.PermanentIconRequests
import com.example.data.sports.EventStatus
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsDateFilter
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.ZoneChampionsLeague
import com.example.ui.theme.ZoneConferenceLeague
import com.example.ui.theme.ZoneEuropaLeague
import com.example.ui.theme.ZoneRelegation
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class MatchweekBucket(
    val label: String,
    val matches: List<SportEvent>
)

/**
 * Organizes league matches into clean Matchweek buckets using real ESPN round labels when available,
 * or grouping matches separated by <= 3 days into cohesive matchweek clusters.
 */
fun groupMatchesByMatchweek(
    matches: List<SportEvent>,
    zone: ZoneId = ZoneId.systemDefault(),
    newestFirst: Boolean = false
): List<MatchweekBucket> {
    if (matches.isEmpty()) return emptyList()

    val sorted = matches.sortedBy { it.startTimeUtc }
    val hasExplicitRounds = sorted.count { !it.roundLabel.isNullOrBlank() } >= (sorted.size + 1) / 2

    val buckets: List<MatchweekBucket> = if (hasExplicitRounds) {
        val grouped = LinkedHashMap<String, MutableList<SportEvent>>()
        sorted.forEach { ev ->
            val key = ev.roundLabel?.takeIf { it.isNotBlank() }
                ?: ev.startTimeUtc.atZone(zone).toLocalDate()
                    .format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
            grouped.getOrPut(key) { ArrayList() }.add(ev)
        }
        grouped.entries.map { (label, list) ->
            MatchweekBucket(
                label = label,
                matches = if (newestFirst) list.sortedByDescending { it.startTimeUtc } else list
            )
        }
    } else {
        val dateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        val clusters = ArrayList<MutableList<SportEvent>>()
        for (ev in sorted) {
            val evDate = ev.startTimeUtc.atZone(zone).toLocalDate()
            val lastCluster = clusters.lastOrNull()
            if (lastCluster == null) {
                clusters.add(mutableListOf(ev))
            } else {
                val anchorDate = lastCluster.last().startTimeUtc.atZone(zone).toLocalDate()
                val gapDays = ChronoUnit.DAYS.between(anchorDate, evDate)
                if (gapDays <= 3L) {
                    lastCluster.add(ev)
                } else {
                    clusters.add(mutableListOf(ev))
                }
            }
        }
        clusters.mapIndexed { idx, cluster ->
            val firstDate = cluster.first().startTimeUtc.atZone(zone).toLocalDate()
            val lastDate = cluster.last().startTimeUtc.atZone(zone).toLocalDate()
            val rangeText = if (firstDate == lastDate) {
                firstDate.format(dateFormatter)
            } else {
                "${firstDate.format(dateFormatter)}–${lastDate.format(dateFormatter)}"
            }
            val label = if (clusters.size > 1) {
                "Round ${idx + 1} · $rangeText"
            } else {
                rangeText
            }
            MatchweekBucket(
                label = label,
                matches = if (newestFirst) cluster.sortedByDescending { it.startTimeUtc } else cluster
            )
        }
    }

    return if (newestFirst) buckets.reversed() else buckets
}

fun parseStandingZoneColor(noteColorHex: String?, noteDescription: String?): Color? {
    val desc = noteDescription?.lowercase(Locale.US).orEmpty()
    if (desc.contains("relegat") || desc.contains("playoff")) {
        return if (desc.contains("relegat")) ZoneRelegation else ZoneConferenceLeague
    }
    if (desc.contains("champions league") || desc.contains("promotion") || desc.contains("libertadores")) {
        return ZoneChampionsLeague
    }
    if (desc.contains("europa league") || desc.contains("sudamericana")) {
        return ZoneEuropaLeague
    }
    if (desc.contains("conference")) {
        return ZoneConferenceLeague
    }
    val rawHex = noteColorHex?.trim()?.removePrefix("#") ?: return null
    if (rawHex.length != 6 && rawHex.length != 8) return null
    return runCatching {
        val parsed = rawHex.toLong(16)
        if (rawHex.length == 6) Color(0xFF000000L or parsed) else Color(parsed)
    }.getOrNull()
}

@Composable
fun LeagueLogoBadge(
    logoUrl: String?,
    leagueName: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Surface(
        color = BroadcastElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(5.dp)) {
            if (!logoUrl.isNullOrBlank()) {
                val request = remember(logoUrl) {
                    PermanentIconRequests.buildPermanentIconRequest(
                        context = context,
                        url = logoUrl,
                        sizePx = 96
                    )
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = "$leagueName logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(size - 10.dp),
                    error = {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = "$leagueName logo",
                            tint = BroadcastEmerald,
                            modifier = Modifier.size((size.value * 0.55f).dp)
                        )
                    }
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = "$leagueName logo",
                    tint = BroadcastEmerald,
                    modifier = Modifier.size((size.value * 0.55f).dp)
                )
            }
        }
    }
}

@Composable
fun FormBadgeChip(
    letter: String,
    modifier: Modifier = Modifier
) {
    val normalized = letter.trim().uppercase(Locale.US)
    val bg = when (normalized) {
        "W" -> ZoneChampionsLeague.copy(alpha = 0.20f)
        "L" -> ZoneRelegation.copy(alpha = 0.20f)
        else -> BroadcastElevated
    }
    val fg = when (normalized) {
        "W" -> ZoneChampionsLeague
        "L" -> ZoneRelegation
        else -> BroadcastTextSecondary
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
    ) {
        Text(
            text = normalized.take(1).ifEmpty { "-" },
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        )
    }
}

@Composable
fun LeagueMatchRowCard(
    event: SportEvent,
    activeZone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateLabel = remember(event.startTimeUtc, activeZone) {
        event.startTimeUtc.atZone(activeZone)
            .format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
    }
    val timeLabel = remember(event.startTimeUtc, activeZone) {
        SportsDateFilter.formatTime(event.startTimeUtc, activeZone, includeZoneSuffix = false)
    }
    val isLive = event.status == EventStatus.LIVE
    val isFinished = event.status == EventStatus.FINISHED

    PremiumGlassCard(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("league_match_card_${event.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextTertiary,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                when {
                    isLive -> {
                        Surface(
                            color = BroadcastCoral.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                PulsingLiveDot(size = 5.dp, color = BroadcastCoral)
                                Text(
                                    text = event.clockDisplay ?: event.statusDetail.ifBlank { "LIVE" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = BroadcastCoral,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }
                    isFinished -> {
                        Surface(
                            color = BroadcastElevated,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = event.statusDetail.ifBlank { "FT" },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastTextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    else -> {
                        Surface(
                            color = BroadcastDeepEmerald,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = timeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastBrightEmerald,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Home team
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = event.homeTeam?.shortName ?: event.homeTeam?.name ?: "Home",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = BroadcastTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TeamCrestImage(
                        logoUrl = event.homeTeam?.logoUrl,
                        fallbackName = event.homeTeam?.name ?: "Home",
                        size = 24.dp
                    )
                }

                // Score or VS center block (Rule #4: crisp high-contrast score, never red or green)
                Surface(
                    color = BroadcastElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.width(64.dp)
                ) {
                    val centerText = if (isLive || isFinished) {
                        "${event.homeTeam?.score ?: "-"}  -  ${event.awayTeam?.score ?: "-"}"
                    } else {
                        "VS"
                    }
                    Text(
                        text = centerText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = BroadcastTextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                    )
                }

                // Away team
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    TeamCrestImage(
                        logoUrl = event.awayTeam?.logoUrl,
                        fallbackName = event.awayTeam?.name ?: "Away",
                        size = 24.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = event.awayTeam?.shortName ?: event.awayTeam?.name ?: "Away",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = BroadcastTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun LeagueSectionLabel(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                color = BroadcastTextPrimary,
                letterSpacing = 0.2.sp
            )
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = BroadcastBrightEmerald,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}
