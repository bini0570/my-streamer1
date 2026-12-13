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
import com.example.onelive.safety.CrashShield
import com.example.onelive.tvguide.SavedGuideEntry
import com.example.onelive.tvguide.SixSiteTvGuideParsers
import com.example.onelive.tvguide.TeamNameNormalizer
import com.example.onelive.tvguide.TvGuideSource
import com.example.onelive.ui.screens.ChannelsSplitScreen
import com.example.onelive.ui.screens.LeaguesTableScreen
import com.example.onelive.ui.screens.MatchCenterScreen
import com.example.onelive.ui.screens.MatchesEditorialScreen
import com.example.onelive.ui.screens.SettingsListScreen
import com.example.onelive.ui.theme.AppThemeMode
import com.example.onelive.ui.theme.DarkOneLivePalette
import com.example.onelive.ui.theme.LightOneLivePalette
import com.example.onelive.ui.theme.LocalOneLivePalette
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
                        preferences = OneLivePreferences(dataSaverEnabled = true),
                        playlists = emptyList(),
                        importState = PlaylistImportUiState.Idle,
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

    @Test
    fun allSixWorldwideTvGuideParsersExtractMatchesAndChannels() {
        // 1. LiveSoccerTV
        val lstv = SixSiteTvGuideParsers.parseBySource(
            TvGuideSource.LIVE_SOCCER_TV,
            """<tr id="583" class="matchrow" data-has-tv="1"><td class="matchcol"><div class="match-name-col"><a href="/match/x">Arsenal vs Chelsea</a></div><div class="mchannels"><a href="/channels/ss/">SuperSport Premier League</a></div></td></tr>"""
        )
        assertEquals(1, lstv.size)
        assertEquals("SuperSport Premier League", lstv[0].channels[0])

        // 2. LiveOnSat
        val los = SixSiteTvGuideParsers.parseBySource(
            TvGuideSource.LIVE_ON_SAT,
            """<div class=fLeft style="width:270px;background-color:#ffd379">Sunderland v Nottingham Forest</div><td class=chan_col><a href="#" class = chan_live_not_free>Arena Sport 1</a>"""
        )
        assertEquals(1, los.size)
        assertEquals("Arena Sport 1", los[0].channels[0])

        // 3. Live-FootballOnTV
        val lfotv = SixSiteTvGuideParsers.parseBySource(
            TvGuideSource.LIVE_FOOTBALL_ON_TV,
            """<div class="fixture"><div class="fixture__teams">Liverpool v Tottenham</div><div class="fixture__channel"><span class="channel-pill">Sky Sports Main Event</span></div></div>"""
        )
        assertEquals(1, lfotv.size)
        assertEquals("Sky Sports Main Event", lfotv[0].channels[0])

        // 4. FutbolEnLaTV
        val fetv = SixSiteTvGuideParsers.parseBySource(
            TvGuideSource.FUTBOL_EN_LA_TV,
            """<tr><td class="canales"><meta itemprop="name" content="At. Madrid - Valencia CF"/><ul class="listaCanales"><li title="DAZN LaLiga (M55 O113)">DAZN LaLiga</li></ul></td></tr>"""
        )
        assertEquals(1, fetv.size)
        assertEquals("DAZN LaLiga", fetv[0].channels[0])

        // 5. Fussballgucken
        val fg = SixSiteTvGuideParsers.parseBySource(
            TvGuideSource.FUSSBALLGUCKEN,
            """<div id="match-200" class="row match"><div class="team-home"><a href="/t/1">Bayern Munchen</a></div><div class="team-guest"><a href="/t/2">Borussia Dortmund</a></div><div class="coverage-list"><a href="/sender/dazn-2">DAZN 2</a></div></div>"""
        )
        assertEquals(1, fg.size)
        assertEquals("DAZN 2", fg[0].channels[0])

        // 6. TVMatchen
        val tvm = SixSiteTvGuideParsers.parseBySource(
            TvGuideSource.TV_MATCHEN,
            """<div class="rt-teams__line"><span class="rt-teams__name">Man City - Everton</span></div><div class="match-details-channels-rt"><a class="rt-channel-link" aria-label="Viaplay SE"></a></div>"""
        )
        assertEquals(1, tvm.size)
        assertEquals("Viaplay SE", tvm[0].channels[0])
    }

    @Test
    fun smartChannelMatcherUsesSavedSixSiteGuideChannels() {
        val key = TeamNameNormalizer.matchKey("Sunderland", "Nottingham Forest")
        val guideMap = mapOf(
            key to SavedGuideEntry(
                matchKey = key,
                homeTeam = "Sunderland",
                awayTeam = "Nottingham Forest",
                channels = listOf("Arena Sport 1", "Viaplay SE"),
                sources = listOf("LiveOnSat", "TVMatchen")
            )
        )
        val match = LiveMatch(
            id = "m_sun",
            leagueSlug = "eng.1",
            leagueName = "Premier League",
            status = MatchStatus.LIVE,
            statusClock = "30'",
            startEpochMs = 1_000L,
            home = TeamSide("1", "Sunderland AFC", "SUN", "1", null),
            away = TeamSide("2", "Nottingham Forest", "NFO", "0", null)
        )
        val arenaCh = ChannelEntity("a1", "p1", "Arena Sport 1 HD", "https://cdn/a1.m3u8", null, "Arena", "RS", "", "Arena Sport 1", "Arena Sport", "{}")
        val matched = SmartChannelMatcher.matchAll(listOf(match), listOf(arenaCh), guideMap)
        assertEquals(listOf("a1"), matched["m_sun"]?.map { it.id })
    }

    @Test
    fun crashShieldRecordsReadsAndClearsCrashSummary() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashShield.clearSavedCrash(context)
        assertEquals(null, CrashShield.readLastCrashSummary(context))

        CrashShield.recordCrash(context, "worker-1", IllegalStateException("Test exception"))
        val summary = CrashShield.readLastCrashSummary(context)
        assertNotNull(summary)
        assertTrue(summary!!.contains("Test exception"))

        CrashShield.clearSavedCrash(context)
        assertEquals(null, CrashShield.readLastCrashSummary(context))
    }

    @Test
    fun introOverlayDisplaysAndDismissesOnTap() {
        var finished = false
        composeRule.setContent {
            OneLiveTheme {
                com.example.onelive.ui.components.OneLiveIntroOverlay(
                    onFinished = { finished = true }
                )
            }
        }
        composeRule.onNodeWithTag("onelive_intro_overlay").assertIsDisplayed().performClick()
        assertTrue(finished)
    }

    @Test
    fun themeModeSwitchesDarkLightSystemAndUpdatesPaletteAndSettings() {
        var selectedTheme: AppThemeMode? = null
        composeRule.setContent {
            OneLiveTheme(themeMode = AppThemeMode.DARK) {
                val activePalette = LocalOneLivePalette.current
                assertEquals(DarkOneLivePalette, activePalette)
                assertTrue(activePalette.isDark)

                SettingsListScreen(
                    preferences = OneLivePreferences(themeMode = AppThemeMode.DARK),
                    playlists = emptyList(),
                    importState = PlaylistImportUiState.Idle,
                    onSelectTheme = { selectedTheme = it },
                    onToggleDataSaver = {},
                    onToggleShowBuiltIn = {},
                    onToggleHideWebFeeds = {},
                    onImportPlaylistUrl = {},
                    onRemovePlaylist = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_theme_system").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_theme_light").assertIsDisplayed().performClick()
        assertEquals(AppThemeMode.LIGHT, selectedTheme)
    }
}
