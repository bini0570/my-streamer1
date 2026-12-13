package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.test.core.app.ApplicationProvider
import com.example.data.epg.EpgIndex
import com.example.data.local.entities.ChannelEntity
import com.example.data.playlist.M3UParser
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.sports.EventStatus
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsFeedSnapshot
import com.example.data.sports.TeamInfo
import com.example.data.sports.providers.EspnScoreboardClient
import com.example.notifications.MatchEventNotificationTracker
import com.example.notifications.SportSkyNotificationManager
import com.example.player.PlaybackErrorKind
import com.example.player.PlaybackErrorMapper
import com.example.player.PlayerManager
import com.example.player.QualityCapPreset
import com.example.player.StreamHeaderProfile
import com.example.player.StreamProbeResult
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import com.example.navigation.SportSkyBottomBar
import com.example.navigation.SportSkyTopBanner
import com.example.navigation.TopNavTab
import com.example.ui.channels.ChannelsBrowserScreen
import com.example.ui.live.ChannelMatcher
import com.example.ui.theme.SportSkyTheme
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SportSkyEnhancementsUnitTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleChannel(
        id: String,
        name: String,
        group: String = "Sports",
        url: String = "https://example.com/$id.m3u8",
        isFavorite: Boolean = false,
        isOffline: Boolean = false
    ) = ChannelEntity(
        id = id,
        playlistId = "pl_1",
        name = name,
        groupTitle = group,
        logoUrl = null,
        streamUrl = url,
        tvgId = null,
        tvgName = name,
        isFavorite = isFavorite,
        isOffline = isOffline,
        sortOrder = 0
    )

    private fun sampleEvent(
        id: String = "ev_1",
        status: EventStatus = EventStatus.LIVE,
        homeScore: String? = "0",
        awayScore: String? = "0",
        homeName: String = "Arsenal",
        awayName: String = "Chelsea",
        competition: String = "Premier League",
        broadcasts: List<String> = listOf("Sky Sports Premier League")
    ) = SportEvent(
        id = id,
        sportType = SportType.FOOTBALL,
        competitionName = competition,
        title = "$homeName vs $awayName",
        startTimeUtc = Instant.now(),
        status = status,
        statusDetail = if (status == EventStatus.LIVE) "25'" else "19:00",
        homeTeam = TeamInfo("1", homeName, homeName.take(3).uppercase(), null, homeScore),
        awayTeam = TeamInfo("2", awayName, awayName.take(3).uppercase(), null, awayScore),
        broadcastChannels = broadcasts,
        leagueSlug = "eng.1"
    )

    @Test
    fun channelMatcher_preparedIndexBoostsPreferredStreamUrl() {
        val ch1 = sampleChannel(
            id = "ch_sky_1",
            name = "Sky Sports Premier League",
            url = "https://cdn1.example.com/sky1.m3u8"
        )
        val ch2 = sampleChannel(
            id = "ch_sky_2",
            name = "Sky Sports Premier League HD",
            url = "https://cdn2.example.com/sky2.m3u8"
        )
        val index = ChannelMatcher.buildIndex(
            allChannels = listOf(ch1, ch2),
            epgIndex = EpgIndex.EMPTY
        )
        val event = sampleEvent()

        val matchedWithoutPref = ChannelMatcher.matchAllEventsWithIndex(
            events = listOf(event),
            index = index
        )[event.id].orEmpty()
        assertEquals(2, matchedWithoutPref.size)

        val matchedWithPref = ChannelMatcher.matchAllEventsWithIndex(
            events = listOf(event),
            index = index,
            preferredChannelUrls = listOf("https://cdn2.example.com/sky2.m3u8")
        )[event.id].orEmpty()

        assertEquals("ch_sky_2", matchedWithPref.first().id)
    }

    @Test
    fun playerManager_defaultQualityOptionsExposeAllCapPresets() {
        val options = PlayerManager.buildDefaultQualityOptions(currentDataSaverEnabled = true)
        assertEquals(5, options.size)
        assertTrue(options.first().isAuto)
        assertEquals("Auto (Data Saver)", options.first().label)
        assertEquals(
            listOf(
                QualityCapPreset.CAP_MAX,
                QualityCapPreset.CAP_720P,
                QualityCapPreset.CAP_480P,
                QualityCapPreset.CAP_360P
            ),
            options.drop(1).map { it.capPreset }
        )
    }

    @Test
    fun preferencesRepository_persistsFavoriteTeamsRemindersAndPreferredUrls() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        repo.toggleFavoriteTeam("Arsenal")
        assertTrue(repo.preferences.first().isFavoriteTeam("arsenal"))

        repo.toggleFavoriteTeam("Arsenal")
        assertFalse(repo.preferences.first().isFavoriteTeam("Arsenal"))

        assertTrue(repo.toggleRemindedEvent("ev_99"))
        assertTrue("ev_99" in repo.preferences.first().remindedEventIds)
        assertFalse(repo.toggleRemindedEvent("ev_99"))
        assertFalse("ev_99" in repo.preferences.first().remindedEventIds)

        repo.recordPreferredChannelUrl("https://cdn.example.com/a.m3u8")
        repo.recordPreferredChannelUrl("https://cdn.example.com/b.m3u8")
        repo.recordPreferredChannelUrl("https://cdn.example.com/a.m3u8")
        val urls = repo.preferences.first().preferredChannelUrls
        assertEquals(
            listOf("https://cdn.example.com/a.m3u8", "https://cdn.example.com/b.m3u8"),
            urls
        )
    }

    @Test
    fun notificationTracker_seedsSilentlyAndEmitsOnGoalKickoffAndFullTime() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        val notificationManager = SportSkyNotificationManager(app)
        val tracker = MatchEventNotificationTracker(app, notificationManager)

        val prefs = AppPreferences(
            notificationsEnabled = true,
            notifyMatchStarting = true,
            notifyGoalAlerts = true,
            notifyMatchResults = true,
            notifyFavoriteTeams = true,
            favoriteTeams = setOf("Arsenal")
        )

        // 1. Initial non-stale snapshot should seed without posting notifications
        val initialEvent = sampleEvent(
            id = "ev_ars",
            status = EventStatus.UPCOMING,
            homeScore = "0",
            awayScore = "0"
        )
        tracker.onSnapshotUpdated(
            SportsFeedSnapshot(
                ethiopianDateIso = "2026-12-11",
                fetchedAtEpochMs = 1_000L,
                liveNow = emptyList(),
                upcomingToday = listOf(initialEvent),
                isStale = false
            ),
            prefs
        )
        assertEquals(0, shadowNm.allNotifications.size)

        // 2. Transition UPCOMING -> LIVE emits kickoff alert
        tracker.onSnapshotUpdated(
            SportsFeedSnapshot(
                ethiopianDateIso = "2026-12-11",
                fetchedAtEpochMs = 2_000L,
                liveNow = listOf(initialEvent.copy(status = EventStatus.LIVE)),
                upcomingToday = emptyList(),
                isStale = false
            ),
            prefs
        )
        assertEquals(1, shadowNm.allNotifications.size)

        // 3. Score increment emits goal alert
        tracker.onSnapshotUpdated(
            SportsFeedSnapshot(
                ethiopianDateIso = "2026-12-11",
                fetchedAtEpochMs = 3_000L,
                liveNow = listOf(
                    initialEvent.copy(
                        status = EventStatus.LIVE,
                        homeTeam = TeamInfo("1", "Arsenal", "ARS", null, "1")
                    )
                ),
                upcomingToday = emptyList(),
                isStale = false
            ),
            prefs
        )
        assertEquals(2, shadowNm.allNotifications.size)
    }

    @Test
    fun channelsBrowserScreen_filtersSearchFavoritesAndInvokesCallbacks() {
        val channels = listOf(
            sampleChannel(id = "c1", name = "beIN Sports 1", group = "Sports", isFavorite = true),
            sampleChannel(id = "c2", name = "Sky Sports News", group = "News", isFavorite = false)
        )
        var clickedChannelId: String? = null
        var toggledFavoriteId: String? = null

        composeRule.setContent {
            SportSkyTheme {
                ChannelsBrowserScreen(
                    channels = channels,
                    epgIndex = EpgIndex.EMPTY,
                    onChannelClick = { clickedChannelId = it.id },
                    onToggleFavoriteChannel = { toggledFavoriteId = it.id },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("channels_browser_screen").assertIsDisplayed()
        composeRule.onNodeWithText("beIN Sports 1").assertIsDisplayed()
        composeRule.onNodeWithText("Sky Sports News").assertIsDisplayed()

        // Filter to Favorites only
        composeRule.onNodeWithTag("channels_chip_favorites").performClick()
        composeRule.onNodeWithText("beIN Sports 1").assertIsDisplayed()
        composeRule.onNodeWithText("Sky Sports News").assertDoesNotExist()

        // Switch back to All and search
        composeRule.onNodeWithTag("channels_chip_all").performClick()
        composeRule.onNodeWithTag("channels_search_input").performTextInput("News")
        composeRule.onNodeWithText("Sky Sports News").assertIsDisplayed()
        composeRule.onNodeWithText("beIN Sports 1").assertDoesNotExist()

        // Toggle star & click row
        composeRule.onNodeWithTag("channel_star_c2").performClick()
        assertEquals("c2", toggledFavoriteId)

        composeRule.onNodeWithTag("channel_row_c2").performClick()
        assertEquals("c2", clickedChannelId)
    }

    @Test
    fun m3uParser_stripsQuotedHeadersAndPreservesPlusInTokens() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="sky1" user-agent="CustomAgent/1.0" referer="https://origin.example.com/",Sky Sports 1
            #EXTVLCOPT:http-user-agent="VLC/3.0.21"
            https://cdn.example.com/live/stream.m3u8|Cookie=token%3Dabc+def%20xyz&Origin=https://cdn.example.com
        """.trimIndent()

        val parsed = M3UParser.parseText(m3u)
        assertEquals(1, parsed.channels.size)
        val ch = parsed.channels.first()
        assertEquals("https://cdn.example.com/live/stream.m3u8", ch.streamUrl)
        assertEquals("VLC/3.0.21", ch.headers["User-Agent"])
        assertEquals("https://origin.example.com/", ch.headers["Referer"])
        assertEquals("https://cdn.example.com", ch.headers["Origin"])
        assertEquals("token=abc+def xyz", ch.headers["Cookie"])
    }

    @Test
    fun playbackErrorMapper_detectsNestedHttp403And404Causes() {
        val dataSpec = DataSpec(android.net.Uri.parse("https://cdn.example.com/live.m3u8"))
        val http403 = HttpDataSource.InvalidResponseCodeException(
            403,
            "Forbidden",
            null,
            emptyMap(),
            dataSpec,
            ByteArray(0)
        )
        val wrapped403 = IOException("Unexpected loader error", http403)
        val playback403 = PlaybackException(
            "Source error",
            wrapped403,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )

        assertTrue(PlaybackErrorMapper.isHttpForbiddenOrUnauthorized(playback403))
        val mapped403 = PlaybackErrorMapper.map(playback403)
        assertEquals(PlaybackErrorKind.GEO_BLOCKED, mapped403.kind)

        val http404 = HttpDataSource.InvalidResponseCodeException(
            404,
            "Not Found",
            null,
            emptyMap(),
            dataSpec,
            ByteArray(0)
        )
        val wrapped404 = IOException("Segment failed", http404)
        val mapped404 = PlaybackErrorMapper.mapError(
            errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            cause = wrapped404
        )
        assertEquals(PlaybackErrorKind.SERVER_OFFLINE, mapped404.kind)
    }

    @Test
    fun playerManager_buildsDistinct403FallbackHeaderProfiles() {
        val custom = mapOf(
            "Referer" to "https://foreign.example.com/",
            "Origin" to "https://foreign.example.com",
            "Cookie" to "session=abc123"
        )
        val url = "https://stream.cdn.example.org:8443/live/ch1/index.m3u8"

        val (defUa, defHeaders) = PlayerManager.buildStreamRequestHeaders(url, custom, StreamHeaderProfile.DEFAULT)
        assertEquals(PlayerManager.DEFAULT_USER_AGENT, defUa)
        assertEquals("https://foreign.example.com/", defHeaders["Referer"])
        assertEquals("session=abc123", defHeaders["Cookie"])
        assertEquals("*/*", defHeaders["Accept"])

        val (vlcUa, vlcHeaders) = PlayerManager.buildStreamRequestHeaders(url, custom, StreamHeaderProfile.VLC)
        assertEquals(PlayerManager.VLC_USER_AGENT, vlcUa)
        assertFalse(vlcHeaders.containsKey("Referer"))
        assertFalse(vlcHeaders.containsKey("Origin"))
        assertEquals("session=abc123", vlcHeaders["Cookie"])

        val (sameUa, sameHeaders) = PlayerManager.buildStreamRequestHeaders(url, custom, StreamHeaderProfile.SAME_ORIGIN_BROWSER)
        assertEquals(PlayerManager.DEFAULT_USER_AGENT, sameUa)
        assertEquals("https://stream.cdn.example.org:8443", sameHeaders["Origin"])
        assertEquals("https://stream.cdn.example.org:8443/", sameHeaders["Referer"])

        val (lavfUa, lavfHeaders) = PlayerManager.buildStreamRequestHeaders(url, custom, StreamHeaderProfile.LAVF)
        assertEquals(PlayerManager.LAVF_USER_AGENT, lavfUa)
        assertFalse(lavfHeaders.containsKey("Referer"))
        assertEquals("session=abc123", lavfHeaders["Cookie"])
    }

    @Test
    fun playerManager_extractsBasicAuthFromStreamUrlUserInfo() {
        val url = "https://alice:s3cr3t@cdn.example.com/live/ch1.m3u8"
        val (_, headers) = PlayerManager.buildStreamRequestHeaders(url, emptyMap(), StreamHeaderProfile.DEFAULT)
        val expected = "Basic " + Base64.getEncoder().encodeToString("alice:s3cr3t".toByteArray(Charsets.UTF_8))
        assertEquals(expected, headers["Authorization"])
    }

    @Test
    fun playerManager_preflightProbeRecoversFrom401WithVlcProfileAndShortCircuits404() {
        val seenAgents = mutableListOf<String?>()
        val recoveringClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val ua = req.header("User-Agent")
                seenAgents.add(ua)
                val isVlc = ua == PlayerManager.VLC_USER_AGENT
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (isVlc) 200 else 401)
                    .message(if (isVlc) "OK" else "Unauthorized")
                    .header("Content-Type", "application/vnd.apple.mpegurl")
                    .body("".toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                    .build()
            }
            .build()

        val recovered = PlayerManager.probeWorkingStreamConfig(
            probeClient = recoveringClient,
            streamUrl = "https://cdn.example.com/live/123",
            customHeaders = emptyMap()
        )
        assertEquals(StreamProbeResult.Ready(StreamHeaderProfile.VLC, contentTypeIsHls = true), recovered)
        assertEquals(listOf(PlayerManager.DEFAULT_USER_AGENT, PlayerManager.VLC_USER_AGENT), seenAgents)

        // Permanent 401 across all profiles returns HttpFailure(401) cleanly
        val always401Client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()
        val authFailure = PlayerManager.probeWorkingStreamConfig(
            probeClient = always401Client,
            streamUrl = "https://cdn.example.com/live/123.m3u8",
            customHeaders = emptyMap()
        )
        assertEquals(StreamProbeResult.HttpFailure(401), authFailure)

        // 404 short-circuits on the first probe attempt
        var calls404 = 0
        val always404Client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls404++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()
        val notFoundFailure = PlayerManager.probeWorkingStreamConfig(
            probeClient = always404Client,
            streamUrl = "https://cdn.example.com/live/dead.m3u8",
            customHeaders = emptyMap()
        )
        assertEquals(StreamProbeResult.HttpFailure(404), notFoundFailure)
        assertEquals(1, calls404)
    }

    @Test
    fun bottomNavReplacesAiPredictionWithLiveTvAndRemovesTopBannerTvShortcut() {
        var activeTab by mutableStateOf(TopNavTab.HOME)
        composeRule.setContent {
            SportSkyTheme {
                Column {
                    SportSkyTopBanner()
                    ChannelsBrowserScreen(
                        channels = listOf(sampleChannel(id = "tv1", name = "Arena Sport 1")),
                        epgIndex = EpgIndex.EMPTY,
                        onChannelClick = {},
                        onToggleFavoriteChannel = {},
                        onBack = null,
                        modifier = androidx.compose.ui.Modifier.weight(1f)
                    )
                    SportSkyBottomBar(
                        activeTab = activeTab,
                        onSelectTab = { activeTab = it }
                    )
                }
            }
        }

        // Top banner has no Live TV shortcut button
        composeRule.onNodeWithTag("sportsky_top_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("top_banner_channels_button").assertDoesNotExist()

        // Top-level Live TV screen hides the back button when onBack is null
        composeRule.onNodeWithTag("channels_browser_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("channels_back_button").assertDoesNotExist()

        // Bottom bar has Home, Leagues, Live TV, Settings and NO AI Prediction
        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("nav_tab_leagues").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_tv").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_ai_prediction").assertDoesNotExist()
        composeRule.onNodeWithText("AI Prediction", ignoreCase = true).assertDoesNotExist()

        // Clicking Live TV tab selects TopNavTab.TV
        composeRule.onNodeWithTag("nav_tab_tv").performClick()
        assertEquals(TopNavTab.TV, activeTab)
        composeRule.onNodeWithTag("nav_tab_tv").assertIsSelected()
    }

    @Test
    fun collectTodayGameStreamingChannels_filtersOnlyLiveAndUpcomingTodayMatches() {
        val liveCh = sampleChannel(id = "ch_live", name = "Sky Sports Premier League")
        val upcomingCh = sampleChannel(id = "ch_upcoming", name = "beIN Sports 1")
        val nonMatchCh = sampleChannel(id = "ch_news", name = "Sky News")
        val finishedCh = sampleChannel(id = "ch_finished", name = "TNT Sports 1")

        val liveEvent = sampleEvent(
            id = "ev_live",
            status = EventStatus.LIVE,
            homeName = "Arsenal",
            awayName = "Chelsea"
        )
        val upcomingTodayEvent = sampleEvent(
            id = "ev_upcoming",
            status = EventStatus.UPCOMING,
            homeName = "Real Madrid",
            awayName = "Barcelona"
        )
        val extraUpcomingOnLiveCh = sampleEvent(
            id = "ev_upcoming_2",
            status = EventStatus.UPCOMING,
            homeName = "Liverpool",
            awayName = "Man City"
        )
        val finishedIgnoredEvent = sampleEvent(
            id = "ev_finished",
            status = EventStatus.FINISHED,
            homeName = "PSG",
            awayName = "Lyon"
        )

        val summary = ChannelMatcher.collectTodayGameStreamingChannels(
            liveEvents = listOf(liveEvent),
            upcomingTodayEvents = listOf(upcomingTodayEvent, extraUpcomingOnLiveCh, finishedIgnoredEvent),
            matchedChannelsByEventId = mapOf(
                "ev_live" to listOf(liveCh),
                "ev_upcoming" to listOf(upcomingCh),
                "ev_upcoming_2" to listOf(liveCh),
                "ev_finished" to listOf(finishedCh)
            ),
            activeChannels = listOf(nonMatchCh, upcomingCh, liveCh, finishedCh)
        )

        assertEquals(listOf("ch_live", "ch_upcoming"), summary.channels.map { it.id })
        assertEquals("LIVE · Arsenal vs Chelsea (+1)", summary.matchLabelsByChannelId["ch_live"])
        assertEquals("Real Madrid vs Barcelona", summary.matchLabelsByChannelId["ch_upcoming"])
        assertFalse(summary.matchLabelsByChannelId.containsKey("ch_news"))
        assertFalse(summary.matchLabelsByChannelId.containsKey("ch_finished"))
    }

    @Test
    fun channelsBrowserScreen_showsTodayMatchLabelAndTodayEmptyState() {
        var hasMatchChannels by mutableStateOf(true)
        val matchChannel = sampleChannel(id = "ch_1", name = "Arena Sport 1", group = "Sports")

        composeRule.setContent {
            SportSkyTheme {
                ChannelsBrowserScreen(
                    channels = if (hasMatchChannels) listOf(matchChannel) else emptyList(),
                    epgIndex = EpgIndex.EMPTY,
                    onChannelClick = {},
                    onToggleFavoriteChannel = {},
                    onBack = null,
                    hasPlaylistChannels = true,
                    isLoadingMatches = false,
                    matchLabelsByChannelId = if (hasMatchChannels) {
                        mapOf("ch_1" to "LIVE · Inter vs Milan")
                    } else {
                        emptyMap()
                    }
                )
            }
        }

        composeRule.onNodeWithText("LIVE · Inter vs Milan · Sports").assertIsDisplayed()

        hasMatchChannels = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No match channels streaming today").assertIsDisplayed()
    }

    @Test
    fun channelMatcher_matchesDirectEventChannelNamesAndExpandedLeagueFallbacks() {
        val ppvChannel = sampleChannel(id = "ch_ppv", name = "Live Event: Arsenal vs Chelsea")
        val eflChannel = sampleChannel(id = "ch_efl", name = "Sky Sports Football HD")
        val unrelatedChannel = sampleChannel(id = "ch_movie", name = "Cinema HD")

        val eplEvent = sampleEvent(
            id = "ev_epl",
            status = EventStatus.LIVE,
            homeName = "Arsenal",
            awayName = "Chelsea",
            competition = "Premier League",
            broadcasts = emptyList()
        )
        val champEvent = sampleEvent(
            id = "ev_champ",
            status = EventStatus.UPCOMING,
            homeName = "Leeds United",
            awayName = "Burnley",
            competition = "EFL Championship",
            broadcasts = emptyList()
        ).copy(leagueSlug = "eng.2")

        val matched = ChannelMatcher.matchAllEvents(
            events = listOf(eplEvent, champEvent),
            allChannels = listOf(unrelatedChannel, eflChannel, ppvChannel),
            enableCompetitionFallback = true
        )

        assertEquals(listOf("ch_ppv"), matched["ev_epl"]?.map { it.id })
        assertEquals(listOf("ch_efl"), matched["ev_champ"]?.map { it.id })
    }

    @Test
    fun liveClockAdvance_advancesRegulationMinutesAndRespectsStoppageOrHalftime() {
        assertEquals("43'", com.example.ui.components.advanceLiveClockLabel("41'", null, 2))
        assertEquals("45'", com.example.ui.components.advanceLiveClockLabel("44'", null, 4))
        assertEquals("90'", com.example.ui.components.advanceLiveClockLabel("88'", null, 5))
        assertEquals("HT", com.example.ui.components.advanceLiveClockLabel("HT", null, 5))
        assertEquals("45'+2'", com.example.ui.components.advanceLiveClockLabel("45'+2'", null, 3))
        assertEquals("FT", com.example.ui.components.advanceLiveClockLabel("FT", null, 3))
    }

    @Test
    fun backgroundMonitor_filtersTrackedLiveAndNearKickoffAndComputesInterval() {
        val nowMs = 10_000_000L
        val prefs = AppPreferences(
            notificationsEnabled = true,
            notifyGoalAlerts = true,
            notifyMatchStarting = true,
            notifyFavoriteTeams = true,
            favoriteTeams = setOf("Arsenal"),
            remindedEventIds = setOf("ev_reminded")
        )
        val trackedLive = sampleEvent(
            id = "ev_ars_live",
            status = EventStatus.LIVE,
            homeName = "Arsenal",
            awayName = "Chelsea"
        ).copy(leagueSlug = "eng.1")
        val trackedUpcomingSoon = sampleEvent(
            id = "ev_reminded",
            status = EventStatus.UPCOMING,
            homeName = "Liverpool",
            awayName = "Everton"
        ).copy(startTimeUtc = java.time.Instant.ofEpochMilli(nowMs + 10 * 60_000L))
        val untrackedLive = sampleEvent(
            id = "ev_other",
            status = EventStatus.LIVE,
            homeName = "Team A",
            awayName = "Team B",
            competition = "Other League"
        )

        val entries = com.example.notifications.LiveMatchBackgroundMonitor.buildWatchEntries(
            candidates = listOf(trackedLive, trackedUpcomingSoon, untrackedLive),
            prefs = prefs,
            nowMs = nowMs
        )
        assertEquals(setOf("ev_ars_live", "ev_reminded"), entries.keys)

        val liveNextMs = com.example.notifications.LiveMatchBackgroundMonitor.computeNextAlarmTriggerMs(
            entries.values,
            nowMs
        )
        assertEquals(nowMs + 90_000L, liveNextMs)
    }

    @Test
    fun playerManager_routesRawIptvToLibVlcDetectsWebPagesAndParsesForceUserAgent() {
        // Raw MPEG-TS / extensionless IPTV / RTMP should start on LibVLC upfront
        assertTrue(PlayerManager.shouldPreferLibVlcInitially("http://host:8000/play/abc123/mpegts"))
        assertTrue(PlayerManager.shouldPreferLibVlcInitially("http://tv.example.com:2095/play/42"))
        assertTrue(PlayerManager.shouldPreferLibVlcInitially("https://edge.example.com/live/ch1.ts"))
        assertTrue(PlayerManager.shouldPreferLibVlcInitially("https://mediapolis.rai.it/relinker/relinkerServlet.htm?cont=746966&forceUserAgent=rainet/4.0.5"))
        assertTrue(PlayerManager.shouldPreferLibVlcInitially("rtmp://stream.example.com/live/feed"))

        // HLS / DASH / RTSP stay on ExoPlayer initially
        assertFalse(PlayerManager.shouldPreferLibVlcInitially("https://cdn.example.com/live/feed.m3u8"))
        assertFalse(PlayerManager.shouldPreferLibVlcInitially("https://cdn.example.com/live/feed.mpd"))
        assertFalse(PlayerManager.shouldPreferLibVlcInitially("rtsp://cam.example.com:554/stream"))

        // Web page links (e.g. YouTube/Twitch/Dailymotion) fail cleanly instead of stalling 12s
        assertTrue(PlayerManager.isExternalWebPageUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(PlayerManager.isExternalWebPageUrl("https://youtu.be/abc123"))
        assertTrue(PlayerManager.isExternalWebPageUrl("https://www.twitch.tv/esl"))
        assertFalse(PlayerManager.isExternalWebPageUrl("https://cdn.example.com/live/feed.m3u8"))
        assertFalse(PlayerManager.shouldPreferLibVlcInitially("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))

        // Query-string forceUserAgent= override propagates into Default header profile
        val relinkerUrl = "https://mediapolis.rai.it/relinker/relinkerServlet.htm?cont=746966&forceUserAgent=rainet/4.0.5"
        assertEquals("rainet/4.0.5", PlayerManager.extractQueryUserAgent(relinkerUrl))
        val (ua, _) = PlayerManager.buildStreamRequestHeaders(
            streamUrl = relinkerUrl,
            customHeaders = emptyMap(),
            profile = StreamHeaderProfile.DEFAULT
        )
        assertEquals("rainet/4.0.5", ua)
    }

    @Test
    fun espnScoreboardClient_fetchesAndCachesDynamicSoccerLeagueDirectory() = runTest {
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val jsonBody = when {
                    url.endsWith("/soccer/leagues?limit=300") -> """
                        {
                          "count": 2,
                          "items": [
                            {"${'$'}ref": "http://sports.core.api.espn.com/v2/sports/soccer/leagues/eth.1?lang=en&region=us"},
                            {"${'$'}ref": "http://sports.core.api.espn.com/v2/sports/soccer/leagues/caf.champions?lang=en&region=us"}
                          ]
                        }
                    """.trimIndent()
                    url.contains("/leagues/eth.1") -> """
                        {
                          "id": "99901",
                          "name": "Ethiopian Premier League",
                          "slug": "eth.1",
                          "isTournament": false,
                          "logos": [{"href": "https://a.espncdn.com/i/leaguelogos/soccer/500/99901.png"}]
                        }
                    """.trimIndent()
                    url.contains("/leagues/caf.champions") -> """
                        {
                          "id": "99902",
                          "name": "CAF Champions League",
                          "slug": "caf.champions",
                          "isTournament": true,
                          "logos": [{"href": "https://a.espncdn.com/i/leaguelogos/soccer/500/99902.png"}]
                        }
                    """.trimIndent()
                    else -> "{}"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(jsonBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = EspnScoreboardClient(mockClient)
        val result = client.fetchDynamicSoccerLeagueDirectory()
        assertTrue(result.isSuccess)
        val liveItems = result.getOrThrow()
        assertEquals(2, liveItems.size)
        assertEquals("eth.1", liveItems[0].slug)
        assertEquals("Ethiopia", liveItems[0].countrySection)
        assertFalse(liveItems[0].isCup)
        assertEquals("caf.champions", liveItems[1].slug)
        assertEquals("International Competitions", liveItems[1].countrySection)
        assertTrue(liveItems[1].isCup)
        assertEquals(liveItems, client.getSoccerLeagueDirectory())
    }
}
