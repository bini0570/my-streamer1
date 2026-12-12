package com.example.ui.leagues

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDetailsData
import com.example.data.sports.SportEvent
import com.example.ui.components.EmptyStatePanel
import java.time.ZoneId

/**
 * Always displays ONLY the current/next matchweek's upcoming fixtures with no round selector
 * or round name headers.
 */
@Composable
fun LeagueFixturesTab(
    data: LeagueDetailsData,
    activeZone: ZoneId,
    onMatchClick: (SportEvent) -> Unit
) {
    val currentWeekMatches = remember(data.matches, activeZone) {
        val upcoming = data.matches.filter {
            it.status == EventStatus.LIVE ||
                it.status == EventStatus.UPCOMING ||
                it.status == EventStatus.POSTPONED
        }.sortedBy { it.startTimeUtc }
        groupMatchesByMatchweek(upcoming, activeZone, newestFirst = false)
            .firstOrNull()
            ?.matches
            .orEmpty()
    }

    if (currentWeekMatches.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Filled.CalendarMonth,
                title = stringResource(R.string.league_fixtures_empty_title),
                description = stringResource(R.string.league_fixtures_empty_desc)
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("league_fixtures_content")
    ) {
        items(currentWeekMatches, key = { "fix_${it.id}" }) { event ->
            LeagueMatchRowCard(
                event = event,
                activeZone = activeZone,
                onClick = { onMatchClick(event) }
            )
        }
    }
}

/**
 * Always displays ONLY the latest completed matchweek's results with no round selector
 * or round name headers.
 */
@Composable
fun LeagueResultsTab(
    data: LeagueDetailsData,
    activeZone: ZoneId,
    onMatchClick: (SportEvent) -> Unit
) {
    val latestWeekResults = remember(data.matches, activeZone) {
        val completed = data.matches.filter { it.status == EventStatus.FINISHED }
            .sortedByDescending { it.startTimeUtc }
        groupMatchesByMatchweek(completed, activeZone, newestFirst = true)
            .firstOrNull()
            ?.matches
            .orEmpty()
    }

    if (latestWeekResults.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Filled.SportsScore,
                title = stringResource(R.string.league_results_empty_title),
                description = stringResource(R.string.league_results_empty_desc)
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("league_results_content")
    ) {
        items(latestWeekResults, key = { "res_${it.id}" }) { event ->
            LeagueMatchRowCard(
                event = event,
                activeZone = activeZone,
                onClick = { onMatchClick(event) }
            )
        }
    }
}
