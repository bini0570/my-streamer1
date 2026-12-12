package com.example.ui.leagues

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.sports.LeagueDetailsData
import com.example.data.sports.LeagueDirectoryItem
import com.example.data.sports.SportEvent
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LocalHasFixedTopBanner
import com.example.ui.components.MatchCardShimmerSkeleton
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBannerTop
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastNavBar
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.glassSpecularBorder
import com.example.viewmodel.LeagueDetailsUiState
import java.time.ZoneId
import java.util.Locale

enum class LeagueDetailTab(val label: String, val tag: String) {
    TABLE("Table", "league_tab_table"),
    BRACKET("Bracket", "league_tab_bracket"),
    FIXTURES("Fixtures", "league_tab_fixtures"),
    RESULTS("Results", "league_tab_results")
}

private val SEASON_YEAR_REGEX = Regex("""\b20\d{2}(?:[-/]\d{2,4})?\b""")

internal fun sanitizeSeasonStageLabel(raw: String?, isCup: Boolean): String {
    val cleaned = raw
        ?.replace(SEASON_YEAR_REGEX, "")
        ?.replace(Regex("""\bseason\b""", RegexOption.IGNORE_CASE), "")
        ?.replace(Regex("""[·\-–|]+\s*$"""), "")
        ?.replace(Regex("""^\s*[·\-–|]+"""), "")
        ?.replace(Regex("""\s{2,}"""), " ")
        ?.trim()
        .orEmpty()
    return cleaned.ifBlank { if (isCup) "Knockout Stage" else "Current Matchweek" }
}

private fun isLikelyCupCompetitionUi(slug: String, name: String): Boolean {
    val lower = "$slug $name".lowercase(Locale.US)
    return lower.contains("cup") ||
        lower.contains("copa") ||
        lower.contains("pokal") ||
        lower.contains("coppa") ||
        lower.contains("coupe") ||
        lower.contains("trophy") ||
        lower.contains("shield") ||
        lower.contains("taca") ||
        lower.contains("taça") ||
        lower.contains("champions") ||
        lower.contains("europa") ||
        lower.contains("conference") ||
        lower.contains("libertadores") ||
        lower.contains("sudamericana") ||
        lower.contains("nations") ||
        lower.contains("euro") ||
        lower.contains("world") ||
        lower.contains("playoff") ||
        lower.contains("knockout")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeagueDetailsScreen(
    leagueNameFallback: String,
    leagueSlug: String,
    directoryEntry: LeagueDirectoryItem?,
    uiState: LeagueDetailsUiState,
    isRefreshing: Boolean,
    isFavorite: Boolean,
    activeZone: ZoneId,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMatchClick: (SportEvent) -> Unit,
    onTeamClick: (teamId: String, teamName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val loadedData = (uiState as? LeagueDetailsUiState.Success)?.data
    val displayTitle = loadedData?.competitionName ?: directoryEntry?.name ?: leagueNameFallback
    val displayCountry = loadedData?.regionLabel ?: directoryEntry?.countrySection ?: "Football"
    val displayLogo = loadedData?.logoUrl ?: directoryEntry?.logoUrl
    val isCup = loadedData?.isCup ?: directoryEntry?.isCup ?: isLikelyCupCompetitionUi(leagueSlug, displayTitle)

    val defaultTab = if (isCup) LeagueDetailTab.BRACKET else LeagueDetailTab.TABLE
    var activeTab by rememberSaveable(leagueSlug) { mutableStateOf(defaultTab) }

    val visibleTabs = remember(isCup) {
        if (isCup) {
            listOf(
                LeagueDetailTab.BRACKET,
                LeagueDetailTab.FIXTURES,
                LeagueDetailTab.RESULTS
            )
        } else {
            listOf(
                LeagueDetailTab.TABLE,
                LeagueDetailTab.FIXTURES,
                LeagueDetailTab.RESULTS
            )
        }
    }

    LaunchedEffect(visibleTabs) {
        if (activeTab !in visibleTabs) {
            activeTab = visibleTabs.first()
        }
    }

    val effectiveTab = if (activeTab in visibleTabs) activeTab else visibleTabs.first()
    val stageSubtitle = sanitizeSeasonStageLabel(loadedData?.currentStageLabel, isCup)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("league_details_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val hasFixedBanner = LocalHasFixedTopBanner.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(BroadcastBannerTop, BroadcastObsidian)
                    )
                )
                .then(if (!hasFixedBanner) Modifier.statusBarsPadding() else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("league_detail_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = BroadcastTextPrimary
                    )
                }
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("league_detail_fav")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (isFavorite) {
                            stringResource(R.string.cd_remove_favorite_league)
                        } else {
                            stringResource(R.string.cd_add_favorite_league)
                        },
                        tint = if (isFavorite) BroadcastAmber else BroadcastTextSecondary
                    )
                }
            }

            // Hero Championship Stage Card
            Row(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = BroadcastElevated,
                    shape = RoundedCornerShape(18.dp),
                    border = glassSpecularBorder(accentColor = BroadcastCyan, width = 0.9.dp),
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        LeagueLogoBadge(
                            logoUrl = displayLogo,
                            leagueName = displayTitle,
                            size = 46.dp
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${LeagueDirectoryItem.countryFlagFor(displayCountry)} $displayCountry",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = BroadcastTextSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = BroadcastDeepEmerald,
                            shape = CircleShape,
                            border = BorderStroke(0.65.dp, BroadcastCyan.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = stageSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastCyanText
                                ),
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Capsule Studio Sub-Navigation (Table/Bracket · Fixtures · Results)
            Surface(
                color = BroadcastNavBar,
                shape = CircleShape,
                border = glassSpecularBorder(width = 0.85.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    visibleTabs.forEach { tab ->
                        val selected = effectiveTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .then(
                                    if (selected) {
                                        Modifier.background(
                                            Brush.horizontalGradient(
                                                colors = listOf(BroadcastEmerald, BroadcastCyan.copy(alpha = 0.88f))
                                            )
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { activeTab = tab }
                                .padding(vertical = 9.dp)
                                .testTag(tab.tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (selected) BroadcastOnAccent else BroadcastTextSecondary
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Pull-to-Refresh Tab Body
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            when (uiState) {
                is LeagueDetailsUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(5) { MatchCardShimmerSkeleton() }
                    }
                }
                is LeagueDetailsUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStatePanel(
                            icon = Icons.Filled.ErrorOutline,
                            title = stringResource(R.string.league_error_title),
                            description = uiState.message,
                            actionLabel = stringResource(R.string.player_retry),
                            onAction = onRefresh
                        )
                    }
                }
                is LeagueDetailsUiState.Success -> {
                    val data: LeagueDetailsData = uiState.data
                    when (effectiveTab) {
                        LeagueDetailTab.TABLE -> LeagueTableTab(
                            data = data,
                            onTeamClick = onTeamClick
                        )
                        LeagueDetailTab.BRACKET -> TournamentBracketTab(
                            data = data,
                            activeZone = activeZone,
                            onMatchClick = onMatchClick
                        )
                        LeagueDetailTab.FIXTURES -> LeagueFixturesTab(
                            data = data,
                            activeZone = activeZone,
                            onMatchClick = onMatchClick
                        )
                        LeagueDetailTab.RESULTS -> LeagueResultsTab(
                            data = data,
                            activeZone = activeZone,
                            onMatchClick = onMatchClick
                        )
                    }
                }
            }
        }
    }
}
