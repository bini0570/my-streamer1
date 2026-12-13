package com.example.onelive

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.onelive.data.ChannelEntity
import com.example.onelive.data.M3uParser
import com.example.onelive.data.OneLiveDatabase
import com.example.onelive.data.OneLivePreferences
import com.example.onelive.data.PlaylistEntity
import com.example.onelive.data.PreferredEngine
import com.example.onelive.sports.EspnSportsClient
import com.example.onelive.sports.LeagueItem
import com.example.onelive.sports.LiveMatch
import com.example.onelive.sports.MatchCenterData
import com.example.onelive.sports.MatchStatRow
import com.example.onelive.sports.MatchStatus
import com.example.onelive.sports.MatchesFeed
import com.example.onelive.sports.SmartChannelMatcher
import com.example.onelive.sports.StandingRow
import com.example.onelive.sports.TeamSide
import com.example.onelive.ui.screens.ChannelsSplitScreen
import com.example.onelive.ui.screens.LeaguesTableScreen
import com.example.onelive.ui.screens.MatchCenterScreen
import com.example.onelive.ui.screens.MatchesEditorialScreen
import com.example.onelive.ui.screens.SettingsListScreen
import com.example.onelive.ui.theme.OneLiveTheme
import com.example.onelive.viewmodel.PlaylistImportUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class OneLiveUnitTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m3uParserExtractsHeadersAttributesAndFlagsWebFeeds() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="SkyPL.uk" tvg-logo="https://img/sky.png" tvg-country="GB" group-title="Sports",Sky Sports Premier League
            #EXTVLCOPT:http-user-agent=CustomUA
            https://cdn.example.com/skypl.m3u8|Referer=https://ref.example.com
            #EXTINF:-1 tvg-country="FR" group-title="Sports",L'Equipe Web
            https://www.dailymotion.com/video/x2lefik
        """.trimIndent()

        val parsed = M3uParser.parse(m3u, "test_pl")
        assertEquals(2, parsed.size)
        assertEquals("Sky Sports", parsed[0].brandTag)
        assertFalse(parsed[0].isWebFeed)
        assertEquals("CustomUA", parsed[0].headersMap["User-Agent"])
        assertEquals("https://ref.example.com", parsed[0].headersMap["Referer"])
        assertTrue(parsed[1].isWebFeed)
    }

    @Test
    fun espnClientParsesMatchSummaryStatsRostersAndEvents() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val client = EspnSportsClient(context, OkHttpClient())
        val match = LiveMatch(
            id = "401",
            leagueSlug = "eng.1",
            leagueName = "Premier League",
            status = MatchStatus.LIVE,
            statusClock = "65'",
            startEpochMs = 1_000L,
            home = TeamSide("10", "Arsenal", "ARS", "2", null),
            away = TeamSide("20", "Fulham", "FUL", "1", null)
        )
        val json = """
            {
              "gameInfo": {"venue": {"fullName": "Emirates Stadium"}},
              "header": {
                "competitions": [{
                  "details": [{
                    "clock": {"displayValue": "24'"},
                    "scoringPlay": true,
                    "team": {"id": "10"},
                    "participants": [{"athlete": {"displayName": "Bukayo Saka"}}]
                  }]
                }]
              },
              "boxscore": {
                "teams": [
                  {"homeAway": "home", "statistics": [{"name": "possessionPct", "displayValue": "62%"}]},
                  {"homeAway": "away", "statistics": [{"name": "possessionPct", "displayValue": "38%"}]}
                ]
              },
              "rosters": [
                {"homeAway": "home", "roster": [{"jersey": "7", "starter": true, "position": {"abbreviation": "F"}, "athlete": {"displayName": "Bukayo Saka"}}]}
              ]
            }
        """.trimIndent()

        val parsed = client.parseMatchSummaryJson(json, match)
        assertNotNull(parsed)
        assertEquals("Emirates Stadium", parsed!!.stadium)
        assertEquals(1, parsed.stats.size)
        assertEquals("62%", parsed.stats[0].homeValue)
        assertEquals(1, parsed.events.size)
        assertTrue(parsed.events[0].isGoal)
        assertEquals("Bukayo Saka", parsed.homeLineup[0].name)
    }

    @Test
    fun smartChannelMatcherLinksBroadcastChannelsToLiveMatch() {
        val match = LiveMatch(
            id = "ev1",
            leagueSlug = "eng.1",
            leagueName = "Premier League",
            status = MatchStatus.LIVE,
            statusClock = "64'",
            startEpochMs = 1_000L,
            home = TeamSide("1", "Arsenal", "ARS", "2", null),
            away = TeamSide("2", "Chelsea", "CHE", "1", null),
            broadcastNames = listOf("Sky Sports")
        )
        val chSky = ChannelEntity(
            id = "c1",
            playlistId = "p1",
            name = "Sky Sports Premier League",
            streamUrl = "https://cdn.example/1.m3u8",
            logoUrl = null,
            groupTitle = "Sky Sports",
            countryCode = "GB",
            tvgId = "",
            tvgName = "Sky Sports Premier League",
            brandTag = "Sky Sports",
            headersJson = "{}"
        )

        val matched = SmartChannelMatcher.matchAll(listOf(match), listOf(chSky))
        assertEquals(listOf("c1"), matched["ev1"]?.map { it.id })
    }

    @Test
    fun roomDatabaseFiltersWebFeedsAndPersistsFavorites() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OneLiveDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val direct = ChannelEntity("d1", PlaylistEntity.BUILT_IN_ID, "ESPN", "https://cdn/espn.m3u8", null, "ESPN", "US", "", "ESPN", "ESPN", "{}", isWebFeed = false)
            val web = ChannelEntity("w1", PlaylistEntity.BUILT_IN_ID, "YT Feed", "https://youtube.com/live", null, "Web", "", "", "YT", "Sports World", "{}", isWebFeed = true)
            db.channelDao().replacePlaylistChannels(PlaylistEntity.BUILT_IN_ID, listOf(direct, web))
            db.channelDao().setFavorite("d1", true)

            val hidden = db.channelDao().observeChannels(includeBuiltIn = true, hideWebFeeds = true).first()
            assertEquals(listOf("d1"), hidden.map { it.id })
            assertTrue(hidden[0].isFavorite)
        } finally {
            db.close()
        }
    }

    @Test
    fun splitChannelsMatchesCenterTablesAndSettingsRenderCleanly() {
        var clickedChannelId: String? = null
        var clickedMatchId: String? = null
        var submittedUrl: String? = null
        val ch = ChannelEntity("ch_1", "p1", "beIN Sports 1", "https://cdn/b.m3u8", null, "beIN", "QA", "", "beIN 1", "beIN Sports", "{}")
        val match = LiveMatch("m_1", "eng.1", "Premier League", MatchStatus.LIVE, "55'", 1_000L, TeamSide("1", "Liverpool", "LIV", "1", null), TeamSide("2", "Arsenal", "ARS", "1", null))

        composeRule.setContent {
            OneLiveTheme {
                androidx.compose.foundation.layout.Column {
                    ChannelsSplitScreen(
                        channels = listOf(ch),
                        activeChannelId = null,
                        matchLabelsByChannelId = mapOf("ch_1" to "LIVE · LIV vs ARS"),
                        onChannelClick = { clickedChannelId = it.id },
                        onToggleFavorite = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    MatchesEditorialScreen(
                        feed = MatchesFeed(today = listOf(match), isLoading = false),
                        matchedChannelsByMatchId = mapOf("m_1" to listOf(ch)),
                        remindedMatchIds = emptySet(),
                        onRefresh = {},
                        onMatchClick = { clickedMatchId = it.id },
                        onWatchChannel = { _, _ -> },
                        onToggleReminder = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    SettingsListScreen(
                        preferences = OneLivePreferences(preferredEngine = PreferredEngine.EXO),
                        playlists = emptyList(),
                        importState = PlaylistImportUiState.Idle,
                        onSelectEngine = {},
                        onToggleDataSaver = {},
                        onToggleShowBuiltIn = {},
                        onToggleHideWebFeeds = {},
                        onImportPlaylistUrl = { submittedUrl = it },
                        onRemovePlaylist = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tv_split_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_left_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_row_ch_1").performClick()
        assertEquals("ch_1", clickedChannelId)

        composeRule.onNodeWithTag("matches_editorial_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("match_row_m_1").performClick()
        assertEquals("m_1", clickedMatchId)

        composeRule.onNodeWithTag("settings_m3u_input").performTextInput("https://example.com/tv.m3u8")
        composeRule.onNodeWithTag("settings_m3u_add_btn").assertIsEnabled().performClick()
        assertEquals("https://example.com/tv.m3u8", submittedUrl)
    }

    @Test
    fun matchCenterAndLeaguesTablesRenderTabsCorrectly() {
        val match = LiveMatch("m_2", "eng.1", "Premier League", MatchStatus.LIVE, "70'", 1_000L, TeamSide("1", "Arsenal", "ARS", "2", null), TeamSide("2", "Chelsea", "CHE", "0", null))
        val mc = MatchCenterData("m_2", "Emirates Stadium", listOf("Sky Sports"), listOf(MatchStatRow("Possession", "60%", "40%", 0.6f)), emptyList(), emptyList(), emptyList())

        composeRule.setContent {
            OneLiveTheme {
                androidx.compose.foundation.layout.Column {
                    MatchCenterScreen(
                        match = match,
                        data = mc,
                        isLoading = false,
                        matchedChannels = emptyList(),
                        onBack = {},
                        onPlayChannel = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    LeaguesTableScreen(
                        leagues = listOf(LeagueItem("eng.1", "Premier League", "England", "Europe", null)),
                        standingsRows = listOf(StandingRow(1, "Arsenal", null, 15, 11, 3, 1, 20, 36)),
                        isLoadingStandings = false,
                        onSelectLeague = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("match_center_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("mc_tab_stats").performClick()
        composeRule.onNodeWithTag("leagues_table_screen").assertIsDisplayed()
    }
}
