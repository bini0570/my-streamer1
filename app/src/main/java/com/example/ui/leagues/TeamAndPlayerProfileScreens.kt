package com.example.ui.leagues

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.ui.components.LocalHasFixedTopBanner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.cache.PermanentIconRequests
import com.example.data.sports.LeaguePlayerBio
import com.example.data.sports.SportEvent
import com.example.data.sports.SquadPositionGroup
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MatchCardShimmerSkeleton
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBannerTop
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard
import com.example.viewmodel.PlayerProfileUiState
import com.example.viewmodel.TeamProfileUiState
import java.time.ZoneId

@Composable
fun TeamProfileScreen(
    teamNameFallback: String,
    uiState: TeamProfileUiState,
    activeZone: ZoneId,
    isFavoriteTeam: Boolean = false,
    onToggleFavoriteTeam: ((String) -> Unit)? = null,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onPlayerClick: (LeaguePlayerBio) -> Unit,
    onMatchClick: (SportEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val loaded = (uiState as? TeamProfileUiState.Success)?.data
    val title = loaded?.teamName ?: teamNameFallback

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("team_profile_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ProfileTopBar(
            title = title,
            onBack = onBack,
            backTag = "team_profile_back",
            isFavorite = if (onToggleFavoriteTeam != null) isFavoriteTeam else null,
            onToggleFavorite = onToggleFavoriteTeam?.let { toggle -> { toggle(title) } },
            favoriteTag = "team_favorite_button"
        )

        Box(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            when (uiState) {
                is TeamProfileUiState.Loading -> {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(4) { MatchCardShimmerSkeleton() }
                    }
                }
                is TeamProfileUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStatePanel(
                            icon = Icons.Filled.ErrorOutline,
                            title = stringResource(R.string.team_error_title),
                            description = uiState.message,
                            actionLabel = stringResource(R.string.player_retry),
                            onAction = onRefresh
                        )
                    }
                }
                is TeamProfileUiState.Success -> {
                    val data = uiState.data
                    val groupedSquad = remember(data.squad) {
                        SquadPositionGroup.entries.mapNotNull { group ->
                            val list = data.squad.filter { it.positionGroup == group }
                            if (list.isEmpty()) null else group to list
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Club Hero Card
                        item(key = "team_hero") {
                            PremiumGlassCard(accentColor = BroadcastEmerald.copy(alpha = 0.28f)) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        TeamCrestImage(
                                            logoUrl = data.logoUrl,
                                            fallbackName = data.teamName,
                                            size = 56.dp
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = data.teamName,
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BroadcastTextPrimary
                                                ),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = data.competitionName,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = BroadcastTextSecondary
                                                )
                                            )
                                            if (!data.stadium.isNullOrBlank()) {
                                                Text(
                                                    text = data.stadium,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = BroadcastTextTertiary
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    if (data.formLetters.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Recent Form",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = BroadcastTextTertiary
                                                )
                                            )
                                            data.formLetters.forEach { letter ->
                                                FormBadgeChip(letter = letter)
                                            }
                                        }
                                    }

                                    if (data.teamStats.isNotEmpty()) {
                                        HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            data.teamStats.forEach { (k, v) ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = k,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            color = BroadcastTextSecondary
                                                        )
                                                    )
                                                    Text(
                                                        text = v,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            color = BroadcastTextPrimary,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontFeatureSettings = "tnum"
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Recent / Upcoming Club Schedule
                        if (data.schedule.isNotEmpty()) {
                            item(key = "team_schedule_hdr") {
                                LeagueSectionLabel(
                                    title = "Club Matches",
                                    trailing = "${data.schedule.size}"
                                )
                            }
                            items(data.schedule.takeLast(6).reversed(), key = { "tm_${it.id}" }) { match ->
                                LeagueMatchRowCard(
                                    event = match,
                                    activeZone = activeZone,
                                    onClick = { onMatchClick(match) }
                                )
                            }
                        }

                        // Squad grouped by position
                        if (groupedSquad.isNotEmpty()) {
                            item(key = "team_squad_hdr") {
                                LeagueSectionLabel(
                                    title = "Squad",
                                    trailing = "${data.squad.size} players"
                                )
                            }
                            groupedSquad.forEach { (group, players) ->
                                item(key = "squad_grp_${group.name}") {
                                    PremiumGlassCard {
                                        Text(
                                            text = group.displayTitle,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = BroadcastBrightEmerald
                                            ),
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                        HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)
                                        players.forEachIndexed { idx, player ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onPlayerClick(player) }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                                    .testTag("squad_player_${player.id}"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Surface(
                                                    color = BroadcastElevated,
                                                    shape = CircleShape,
                                                    border = BorderStroke(0.5.dp, BroadcastHairline),
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    val imgContext = LocalContext.current
                                                    val photoReq = remember(player.photoUrl) {
                                                        player.photoUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                                            PermanentIconRequests.buildPermanentIconRequest(
                                                                context = imgContext,
                                                                url = url,
                                                                sizePx = 96
                                                            )
                                                        }
                                                    }
                                                    SubcomposeAsyncImage(
                                                        model = photoReq,
                                                        contentDescription = player.name,
                                                        contentScale = ContentScale.Crop,
                                                        error = {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Filled.Person,
                                                                    contentDescription = player.name,
                                                                    tint = BroadcastTextSecondary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = player.name,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = BroadcastTextPrimary
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val meta = listOfNotNull(
                                                        player.jersey?.let { "#$it" },
                                                        player.specificPosition.takeIf { it.isNotBlank() },
                                                        player.nationality
                                                    ).joinToString(" · ")
                                                    if (meta.isNotBlank()) {
                                                        Text(
                                                            text = meta,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                color = BroadcastTextSecondary
                                                            ),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = BroadcastTextTertiary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            if (idx < players.lastIndex) {
                                                HorizontalDivider(
                                                    color = BroadcastHairline,
                                                    thickness = 0.5.dp,
                                                    modifier = Modifier.padding(horizontal = 14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerProfileScreen(
    uiState: PlayerProfileUiState,
    activeZone: ZoneId,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClubClick: (teamId: String, clubName: String) -> Unit,
    onMatchClick: (SportEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val loaded = (uiState as? PlayerProfileUiState.Success)?.data
    val title = loaded?.bio?.name ?: "Player Profile"

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("player_profile_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ProfileTopBar(
            title = title,
            onBack = onBack,
            backTag = "player_profile_back"
        )

        Box(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            when (uiState) {
                is PlayerProfileUiState.Loading -> {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(3) { MatchCardShimmerSkeleton() }
                    }
                }
                is PlayerProfileUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStatePanel(
                            icon = Icons.Filled.ErrorOutline,
                            title = stringResource(R.string.player_profile_error_title),
                            description = uiState.message,
                            actionLabel = stringResource(R.string.player_retry),
                            onAction = onRefresh
                        )
                    }
                }
                is PlayerProfileUiState.Success -> {
                    val data = uiState.data
                    val bio = data.bio
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "player_hero") {
                            PremiumGlassCard(accentColor = BroadcastEmerald.copy(alpha = 0.28f)) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Surface(
                                            color = BroadcastElevated,
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, BroadcastEmerald.copy(alpha = 0.55f)),
                                            modifier = Modifier.size(64.dp)
                                        ) {
                                            val heroContext = LocalContext.current
                                            val heroPhotoReq = remember(bio.photoUrl) {
                                                bio.photoUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                                    PermanentIconRequests.buildPermanentIconRequest(
                                                        context = heroContext,
                                                        url = url,
                                                        sizePx = 160
                                                    )
                                                }
                                            }
                                            SubcomposeAsyncImage(
                                                model = heroPhotoReq,
                                                contentDescription = bio.name,
                                                contentScale = ContentScale.Crop,
                                                error = {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Person,
                                                            contentDescription = bio.name,
                                                            tint = BroadcastTextSecondary,
                                                            modifier = Modifier.size(30.dp)
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = bio.name,
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BroadcastTextPrimary
                                                )
                                            )
                                            val subtitle = listOfNotNull(
                                                bio.specificPosition.takeIf { it.isNotBlank() },
                                                bio.jersey?.let { "#$it" },
                                                bio.nationality,
                                                bio.age?.let { "Age $it" }
                                            ).joinToString(" · ")
                                            if (subtitle.isNotBlank()) {
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        color = BroadcastTextSecondary
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    if (!bio.clubId.isNullOrBlank() && !bio.clubName.isNullOrBlank()) {
                                        Surface(
                                            color = BroadcastElevated,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(0.6.dp, BroadcastHairline),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onClubClick(bio.clubId, bio.clubName) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                TeamCrestImage(
                                                    logoUrl = bio.clubLogoUrl,
                                                    fallbackName = bio.clubName,
                                                    size = 24.dp
                                                )
                                                Text(
                                                    text = bio.clubName,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = BroadcastTextPrimary
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                )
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
                            }
                        }

                        // Season Metrics
                        val metricsToShow = data.seasonMetrics.ifEmpty {
                            buildList {
                                bio.appearances?.let { add("Appearances" to "$it") }
                                bio.goals?.let { add("Goals" to "$it") }
                                bio.assists?.let { add("Assists" to "$it") }
                                bio.minutes?.let { add("Minutes" to "$it") }
                                bio.cleanSheets?.let { add("Clean Sheets" to "$it") }
                                bio.yellowCards?.let { add("Yellow Cards" to "$it") }
                                bio.redCards?.let { add("Red Cards" to "$it") }
                            }
                        }
                        if (metricsToShow.isNotEmpty()) {
                            item(key = "player_metrics") {
                                PremiumGlassCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LeagueSectionLabel(
                                            title = "Statistics"
                                        )
                                        HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)
                                        metricsToShow.forEach { (label, value) ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        color = BroadcastTextSecondary
                                                    )
                                                )
                                                Text(
                                                    text = value,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        color = BroadcastBrightEmerald,
                                                        fontFeatureSettings = "tnum"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (data.recentMatches.isNotEmpty()) {
                            item(key = "player_recent_hdr") {
                                LeagueSectionLabel(title = "Recent Club Matches")
                            }
                            items(data.recentMatches, key = { "pm_${it.id}" }) { match ->
                                LeagueMatchRowCard(
                                    event = match,
                                    activeZone = activeZone,
                                    onClick = { onMatchClick(match) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTopBar(
    title: String,
    onBack: () -> Unit,
    backTag: String,
    isFavorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    favoriteTag: String = "profile_favorite_button"
) {
    val hasFixedBanner = LocalHasFixedTopBanner.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(BroadcastBannerTop, BroadcastObsidian)))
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
                    .testTag(backTag)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = BroadcastTextPrimary
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFavorite != null && onToggleFavorite != null) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(favoriteTag)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(R.string.cd_favorite_club, title),
                        tint = if (isFavorite) BroadcastAmber else BroadcastTextTertiary
                    )
                }
            }
        }
        HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
    }
}
