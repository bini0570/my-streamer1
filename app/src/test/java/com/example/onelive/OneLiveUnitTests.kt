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
import com.example.onelive.player.MiniPlayerSession
import com.example.onelive.player.PlayerUiState
import com.example.onelive.player.VideoEngine
import com.example.onelive.sports.LiveMatch
import com.example.onelive.sports.MatchStatus
import com.example.onelive.sports.MatchesFeed
import com.example.onelive.sports.SmartChannelMatcher
import com.example.onelive.sports.TeamSide
import com.example.onelive.ui.components.PersistentMiniPlayer
import com.example.onelive.ui.screens.LiveTvDeckScreen
import com.example.onelive.ui.screens.MatchesDeckScreen
import com.example.onelive.ui.screens.SettingsDeckScreen
import com.example.onelive.ui.theme.OneLiveTheme
import com.example.onelive.viewmodel.PlaylistImportUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
    fun m3uParserExtractsHeadersAttributesAndNetworkBrand() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="SkyPL.uk" tvg-logo="https://img/sky.png" tvg-country="GB" group-title="Sports",Sky Sports Premier League
            #EXTVLCOPT:http-user-agent=CustomUA
            https://cdn.example.com/skypl.m3u8|Referer=https://ref.example.com
            #EXTINF:-1 tvg-id="beIN1.qa" tvg-country="QA" group-title="Sports",beIN Sports 1
            https://cdn.example.com/bein1.m3u8
        """.trimIndent()

        val parsed = M3uParser.parse(m3u, "test_pl")
        assertEquals(2, parsed.size)
        assertEquals("Sky Sports Premier League", parsed[0].name)
        assertEquals("Sky Sports", parsed[0].brandTag)
        assertEquals("GB", parsed[0].countryCode)
        assertEquals("CustomUA", parsed[0].headersMap["User-Agent"])
        assertEquals("https://ref.example.com", parsed[0].headersMap["Referer"])
        assertEquals("beIN Sports", parsed[1].brandTag)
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
            broadcastNames = listOf("USA Network", "Sky Sports")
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
        val chOther = ChannelEntity(
            id = "c2",
            playlistId = "p1",
            name = "News 24",
            streamUrl = "https://cdn.example/news.m3u8",
            logoUrl = null,
            groupTitle = "News",
            countryCode = "US",
            tvgId = "",
            tvgName = "News 24",
            brandTag = "General",
            headersJson = "{}"
        )

        val matched = SmartChannelMatcher.matchAll(listOf(match), listOf(chSky, chOther))
        assertEquals(listOf("c1"), matched["ev1"]?.map { it.id })
    }

    @Test
    fun roomDatabasePersistsChannelsAndFavorites() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OneLiveDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val ch = ChannelEntity(
                id = "ch_fav_1",
                playlistId = PlaylistEntity.BUILT_IN_ID,
                name = "ESPN",
                streamUrl = "https://cdn.example/espn.m3u8",
                logoUrl = null,
                groupTitle = "ESPN",
                countryCode = "US",
                tvgId = "espn",
                tvgName = "ESPN",
                brandTag = "ESPN",
                headersJson = "{}"
            )
            db.channelDao().replacePlaylistChannels(PlaylistEntity.BUILT_IN_ID, listOf(ch))
            db.channelDao().setFavorite("ch_fav_1", true)
            val stored = db.channelDao().observeChannels(includeBuiltIn = true).first()
            assertEquals(1, stored.size)
            assertTrue(stored[0].isFavorite)
        } finally {
            db.close()
        }
    }

    @Test
    fun tvDeckFiltersAndOpensChannelAndMiniPlayerResponds() {
        var clickedId: String? = null
        var expandedMini = false
        val ch1 = ChannelEntity(
            id = "ch_1",
            playlistId = "p1",
            name = "beIN Sports 1",
            streamUrl = "https://cdn.example/bein.m3u8",
            logoUrl = null,
            groupTitle = "beIN Sports",
            countryCode = "QA",
            tvgId = "",
            tvgName = "beIN Sports 1",
            brandTag = "beIN Sports",
            headersJson = "{}"
        )

        composeRule.setContent {
            OneLiveTheme {
                androidx.compose.foundation.layout.Column {
                    LiveTvDeckScreen(
                        channels = listOf(ch1),
                        matchLabelsByChannelId = mapOf("ch_1" to "LIVE · ARS vs CHE"),
                        onChannelClick = { clickedId = it.id },
                        onToggleFavorite = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    PersistentMiniPlayer(
                        session = MiniPlayerSession("ch_1", null, "beIN Sports 1", "On Air", null, true),
                        playerState = PlayerUiState.Playing(false),
                        activeEngine = VideoEngine.VLC,
                        onExpand = { expandedMini = true },
                        onTogglePlayPause = {},
                        onClose = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("tv_deck_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_tile_ch_1").assertIsDisplayed().performClick()
        assertEquals("ch_1", clickedId)
        composeRule.onNodeWithTag("mini_player_bar").assertIsDisplayed().performClick()
        assertTrue(expandedMini)
    }

    @Test
    fun matchesAndSettingsDecksRenderControlsCleanly() {
        var submittedUrl: String? = null
        val match = LiveMatch(
            id = "m_1",
            leagueSlug = "eng.1",
            leagueName = "Premier League",
            status = MatchStatus.UPCOMING,
            statusClock = "19:30",
            startEpochMs = 1_765_645_000_000L,
            home = TeamSide("1", "Liverpool", "LIV", "", null),
            away = TeamSide("2", "Arsenal", "ARS", "", null)
        )

        composeRule.setContent {
            OneLiveTheme {
                androidx.compose.foundation.layout.Column {
                    MatchesDeckScreen(
                        feed = MatchesFeed(today = listOf(match), isLoading = false),
                        matchedChannelsByMatchId = emptyMap(),
                        remindedMatchIds = emptySet(),
                        onRefresh = {},
                        onWatchChannel = { _, _ -> },
                        onToggleReminder = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    SettingsDeckScreen(
                        preferences = OneLivePreferences(preferredEngine = PreferredEngine.EXO),
                        playlists = emptyList(),
                        totalChannels = 3594,
                        liveMatchCount = 4,
                        importState = PlaylistImportUiState.Idle,
                        onSelectEngine = {},
                        onToggleDataSaver = {},
                        onToggleShowBuiltIn = {},
                        onImportPlaylistUrl = { submittedUrl = it },
                        onRemovePlaylist = {},
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("matches_deck_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("match_card_m_1").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_m3u_input").performTextInput("https://example.com/list.m3u")
        composeRule.onNodeWithTag("settings_m3u_add_btn").assertIsEnabled().performClick()
        assertEquals("https://example.com/list.m3u", submittedUrl)
    }
}
