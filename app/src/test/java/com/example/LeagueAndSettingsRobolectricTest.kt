package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entities.ChannelEntity
import com.example.data.local.entities.PlaylistEntity
import com.example.data.playlist.CustomPlaylistLoadUiState
import com.example.data.playlist.PlaylistRepository
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.ThemeMode
import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDetailsData
import com.example.data.sports.LeagueDirectoryItem
import com.example.data.sports.LeagueStatCategory
import com.example.data.sports.LeagueStatLeaderRow
import com.example.data.sports.LeagueTeamSummary
import com.example.data.sports.LiveSoccerTvGuideStore
import com.example.data.sports.SavedTvGuideEntry
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.SportsFeedSnapshot
import com.example.data.sports.StandingRow
import com.example.data.sports.StandingsGroup
import com.example.data.sports.TeamInfo
import com.example.data.sports.TvGuideDiffSummary
import com.example.data.sports.TvGuideUpdateStatus
import com.example.data.sports.TvGuideUpdateUiState
import com.example.ui.components.TvGuideUpdateBanner
import com.example.ui.leagues.LeagueDetailsScreen
import com.example.ui.leagues.LeaguesScreen
import com.example.ui.leagues.groupMatchesByMatchweek
import com.example.ui.leagues.parseStandingZoneColor
import com.example.ui.live.LiveScreen
import com.example.ui.settings.AboutSettingsScreen
import com.example.ui.settings.NotificationsSettingsScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SoundSettingsScreen
import com.example.ui.theme.SportSkyTheme
import com.example.ui.theme.ZoneChampionsLeague
import com.example.ui.theme.ZoneRelegation
import com.example.viewmodel.LeagueDetailsUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LeagueAndSettingsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleLeagueDetails(seasonLabel: String = "2026/27"): LeagueDetailsData {
        val standings = listOf(
            StandingsGroup(
                groupName = "Premier League",
                rows = listOf(
                    StandingRow(
                        rank = 1,
                        teamId = "359",
                        teamName = "Arsenal",
                        teamShortName = "ARS",
                        teamLogoUrl = null,
                        played = "20",
                        wins = "15",
                        draws = "3",
                        losses = "2",
                        goalDiff = "+30",
                        points = "48",
                        noteColorHex = "#008000",
                        goalsFor = "45",
                        goalsAgainst = "15",
                        form = listOf("W", "W", "D", "W", "W"),
                        noteDescription = "UEFA Champions League"
                    ),
                    StandingRow(
                        rank = 20,
                        teamId = "380",
                        teamName = "Wolves",
                        teamShortName = "WOL",
                        teamLogoUrl = null,
                        played = "20",
                        wins = "2",
                        draws = "4",
                        losses = "14",
                        goalDiff = "-27",
                        points = "10",
                        noteColorHex = "#FF0000",
                        goalsFor = "14",
                        goalsAgainst = "41",
                        form = listOf("L", "L", "D", "L", "L"),
                        noteDescription = "Relegation"
                    )
                )
            )
        )
        val matches = listOf(
            SportEvent(
                id = "m_fix_1",
                sportType = SportType.FOOTBALL,
                competitionName = "Premier League",
                title = "Arsenal vs Chelsea",
                startTimeUtc = Instant.parse("2026-12-20T15:00:00Z"),
                status = EventStatus.UPCOMING,
                statusDetail = "Sun 18:00",
                homeTeam = TeamInfo("359", "Arsenal", "ARS", null, null),
                awayTeam = TeamInfo("363", "Chelsea", "CHE", null, null),
                leagueSlug = "eng.1",
                roundLabel = "Matchweek 21"
            ),
            SportEvent(
                id = "m_fix_2",
                sportType = SportType.FOOTBALL,
                competitionName = "Premier League",
                title = "Liverpool vs Man City",
                startTimeUtc = Instant.parse("2026-12-27T15:00:00Z"),
                status = EventStatus.UPCOMING,
                statusDetail = "Sun 18:00",
                homeTeam = TeamInfo("364", "Liverpool", "LIV", null, null),
                awayTeam = TeamInfo("382", "Manchester City", "MCI", null, null),
                leagueSlug = "eng.1",
                roundLabel = "Matchweek 22"
            ),
            SportEvent(
                id = "m_res_1",
                sportType = SportType.FOOTBALL,
                competitionName = "Premier League",
                title = "Arsenal vs Wolves",
                startTimeUtc = Instant.parse("2026-12-13T15:00:00Z"),
                status = EventStatus.FINISHED,
                statusDetail = "FT",
                homeTeam = TeamInfo("359", "Arsenal", "ARS", null, "3"),
                awayTeam = TeamInfo("380", "Wolves", "WOL", null, "0"),
                leagueSlug = "eng.1",
                roundLabel = "Matchweek 20"
            )
        )
        val stats = mapOf(
            LeagueStatCategory.TOP_SCORERS to listOf(
                LeagueStatLeaderRow(
                    rank = 1,
                    id = "p_1",
                    name = "Bukayo Saka",
                    subtitle = "Arsenal · 20 apps",
                    teamId = "359",
                    teamName = "Arsenal",
                    teamLogoUrl = null,
                    value = "16",
                    isTeam = false
                )
            ),
            LeagueStatCategory.MOST_WINS to listOf(
                LeagueStatLeaderRow(
                    rank = 1,
                    id = "359",
                    name = "Arsenal",
                    subtitle = "20 played",
                    teamId = "359",
                    teamName = "Arsenal",
                    teamLogoUrl = null,
                    value = "15",
                    isTeam = true
                )
            )
        )
        val teams = listOf(
            LeagueTeamSummary(
                id = "359",
                name = "Arsenal",
                shortName = "ARS",
                logoUrl = null,
                leagueSlug = "eng.1",
                competitionName = "Premier League",
                rank = 1,
                recordSummary = "15W-3D-2L · 48 pts"
            )
        )
        return LeagueDetailsData(
            leagueSlug = "eng.1",
            competitionName = "Premier League",
            logoUrl = null,
            regionLabel = "England",
            seasonLabel = seasonLabel,
            currentStageLabel = "Matchweek 21",
            standingsGroups = standings,
            matches = matches,
            teams = teams,
            playerLeaders = stats,
            isCup = false
        )
    }

    @Test
    fun leagueDiscoverySupportsSearchAllTodayTomorrowAndFavoritesWithoutRecent() {
        val now = Instant.now()
        val directory = listOf(
            LeagueDirectoryItem("eng_1", "Premier League", "eng.1", "England", "England", null, false),
            LeagueDirectoryItem("esp_1", "La Liga", "esp.1", "Spain", "Spain", null, false),
            LeagueDirectoryItem("ucl", "UEFA Champions League", "uefa.champions", "Europe", "International Competitions", null, true)
        )
        val liveMatch = SportEvent(
            id = "e_live",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "Arsenal vs Chelsea",
            startTimeUtc = now.minusSeconds(1800),
            status = EventStatus.LIVE,
            statusDetail = "30'",
            homeTeam = TeamInfo("359", "Arsenal", "ARS", null, "1"),
            awayTeam = TeamInfo("363", "Chelsea", "CHE", null, "0"),
            leagueSlug = "eng.1"
        )
        var clickedSlug: String? = null
        var toggledFavSlug: String? = null

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                LeaguesScreen(
                    directory = directory,
                    snapshot = SportsFeedSnapshot(
                        ethiopianDateIso = "2026-12-11",
                        fetchedAtEpochMs = now.toEpochMilli(),
                        liveNow = listOf(liveMatch),
                        upcomingToday = emptyList(),
                        isLoading = false
                    ),
                    favoriteLeagues = setOf("Premier League"),
                    onLeagueClick = { clickedSlug = it.slug },
                    onToggleFavoriteLeague = { toggledFavSlug = it.slug },
                    onRefresh = {}
                )
            }
        }

        composeRule.onNodeWithTag("leagues_discovery_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("leagues_favorites_card").assertIsDisplayed()
        composeRule.onNodeWithTag("leagues_recent_row").assertDoesNotExist()

        // Filter by Today -> only Premier League has games today with live dot
        composeRule.onNodeWithTag("leagues_filter_today").performClick()
        composeRule.onNodeWithTag("league_row_eng.1").assertIsDisplayed()
        composeRule.onNodeWithTag("league_live_dot_eng.1").assertIsDisplayed()
        composeRule.onNodeWithTag("league_row_esp.1").assertDoesNotExist()

        // Back to All and search "Champions"
        composeRule.onNodeWithTag("leagues_filter_all").performClick()
        composeRule.onNodeWithTag("leagues_search_input").performTextInput("Champions")
        composeRule.onNodeWithTag("league_row_uefa.champions").assertIsDisplayed()
        composeRule.onNodeWithTag("league_fav_uefa.champions").performClick()
        assertEquals("uefa.champions", toggledFavSlug)

        composeRule.onNodeWithTag("league_row_uefa.champions").performClick()
        assertEquals("uefa.champions", clickedSlug)
    }

    @Test
    fun leagueDetailsTabsAndCupBracketWorkWithoutSeasonSelector() {
        val data = sampleLeagueDetails("2026/27")
        var backClicked = false
        var clickedTeamId: String? = null

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                LeagueDetailsScreen(
                    leagueNameFallback = "Premier League",
                    leagueSlug = "eng.1",
                    directoryEntry = LeagueDirectoryItem("eng_1", "Premier League", "eng.1", "England", "England", null, false),
                    uiState = LeagueDetailsUiState.Success(data),
                    isRefreshing = false,
                    isFavorite = true,
                    activeZone = SportsDateFilter.ETHIOPIA_ZONE,
                    onBack = { backClicked = true },
                    onRefresh = {},
                    onToggleFavorite = {},
                    onMatchClick = {},
                    onTeamClick = { id, _ -> clickedTeamId = id }
                )
            }
        }

        // No season selector, Overview, Statistics, or Teams tabs exist
        composeRule.onNodeWithTag("league_season_selector").assertDoesNotExist()
        composeRule.onNodeWithTag("league_tab_overview").assertDoesNotExist()
        composeRule.onNodeWithTag("league_tab_statistics").assertDoesNotExist()
        composeRule.onNodeWithTag("league_tab_teams").assertDoesNotExist()

        // 1. Table tab is displayed by default when opening a league
        composeRule.onNodeWithTag("league_table_content").assertIsDisplayed()
        composeRule.onNodeWithTag("standing_row_359").assertIsDisplayed()
        composeRule.onNodeWithTag("standing_row_359").performClick()
        assertEquals("359", clickedTeamId)

        // 2. Fixtures tab shows ONLY current week matches with no round selector or round name
        composeRule.onNodeWithTag("league_tab_fixtures").performClick()
        composeRule.onNodeWithTag("league_fixtures_content").assertIsDisplayed()
        composeRule.onNodeWithTag("fixtures_mw_current_label").assertDoesNotExist()
        composeRule.onNodeWithTag("league_match_card_m_fix_1").assertIsDisplayed()
        composeRule.onNodeWithTag("league_match_card_m_fix_2").assertDoesNotExist()

        // 3. Results tab shows completed matches
        composeRule.onNodeWithTag("league_tab_results").performClick()
        composeRule.onNodeWithTag("league_results_content").assertIsDisplayed()
        composeRule.onNodeWithTag("league_match_card_m_res_1").assertIsDisplayed()

        // Back button works
        composeRule.onNodeWithTag("league_detail_back").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun standingsZoneColorsAndMatchweekGroupingWorkAccurately() {
        assertEquals(ZoneChampionsLeague, parseStandingZoneColor("#008000", "UEFA Champions League"))
        assertEquals(ZoneRelegation, parseStandingZoneColor("#FF0000", "Relegation"))

        val grouped = groupMatchesByMatchweek(
            matches = sampleLeagueDetails().matches,
            zone = SportsDateFilter.ETHIOPIA_ZONE,
            newestFirst = false
        )
        assertEquals(3, grouped.size)
        assertEquals("Matchweek 20", grouped[0].label)
        assertEquals("Matchweek 21", grouped[1].label)
        assertEquals("Matchweek 22", grouped[2].label)
    }

    @Test
    fun settingsMainAndSubPagesNavigateWithoutThemeOption() {
        var opened = ""
        composeRule.setContent {
            SportSkyTheme(ThemeMode.LIGHT) {
                SettingsScreen(
                    preferences = AppPreferences(themeMode = ThemeMode.LIGHT),
                    onOpenNotifications = { opened = "notifications" },
                    onOpenSound = { opened = "sound" },
                    onOpenAbout = { opened = "about" }
                )
            }
        }

        composeRule.onNodeWithTag("settings_main_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_account_sync_card").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_sign_out_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_option_theme").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_option_notifications").performScrollTo().performClick()
        assertEquals("notifications", opened)
        composeRule.onNodeWithTag("settings_option_sound").performScrollTo().performClick()
        assertEquals("sound", opened)
        composeRule.onNodeWithTag("settings_option_about").performScrollTo().performClick()
        assertEquals("about", opened)
    }

    @Test
    fun notificationsAndSoundSubScreensToggleSwitchesProperly() {
        var toggledAll: Boolean? = null
        var toggledGoalAlert: Boolean? = null
        var notifBack = false

        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                NotificationsSettingsScreen(
                    preferences = AppPreferences(),
                    onToggleAll = { toggledAll = it },
                    onToggleMatchStarting = {},
                    onToggleGoalAlerts = { toggledGoalAlert = it },
                    onToggleMatchResults = {},
                    onToggleFavoriteTeams = {},
                    onToggleFavoriteLeagues = {},
                    onBack = { notifBack = true }
                )
            }
        }
        composeRule.onNodeWithTag("settings_notifications_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_request_permission_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("switch_notify_goal_alerts").performClick()
        assertEquals(false, toggledGoalAlert)
        composeRule.onNodeWithTag("switch_notifications_all").performClick()
        assertEquals(false, toggledAll)
        composeRule.onNodeWithTag("settings_sub_back").performClick()
        assertTrue(notifBack)
    }

    @Test
    fun notificationsSubScreenShowsPermissionPromptWhenDeniedOnAndroid13Plus() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                NotificationsSettingsScreen(
                    preferences = AppPreferences(),
                    onToggleAll = {},
                    onToggleMatchStarting = {},
                    onToggleGoalAlerts = {},
                    onToggleMatchResults = {},
                    onToggleFavoriteTeams = {},
                    onToggleFavoriteLeagues = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("notif_request_permission_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_notify_goal_alerts").assertIsNotEnabled()
    }

    @Test
    fun soundSettingsScreenTogglesAllFourControls() {
        var appSoundsOut: Boolean? = null
        var vibrationOut: Boolean? = null
        var soundBack = false

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                SoundSettingsScreen(
                    preferences = AppPreferences(),
                    onToggleAppSounds = { appSoundsOut = it },
                    onToggleMatchSound = {},
                    onToggleGoalSound = {},
                    onToggleVibration = { vibrationOut = it },
                    onBack = { soundBack = true }
                )
            }
        }
        composeRule.onNodeWithTag("settings_sound_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_sound_app").performClick()
        assertEquals(false, appSoundsOut)
        composeRule.onNodeWithTag("switch_sound_vibration").performClick()
        assertEquals(false, vibrationOut)
        composeRule.onNodeWithTag("settings_sub_back").performClick()
        assertTrue(soundBack)
    }

    @Test
    fun settingsCustomM3uCardLoadsUrlAndListsSavedPlaylists() {
        var submittedUrl: String? = null
        var removedId: String? = null
        val saved = listOf(
            PlaylistEntity(
                id = "custom_m3u_1",
                name = "My Sports",
                sourceType = PlaylistEntity.SOURCE_CUSTOM_URL,
                sourceLabel = "https://example.com/sports.m3u",
                checksumSha256 = "sha1",
                assetVersion = 1,
                epgUrl = null,
                channelCount = 18,
                isActive = true,
                importedAtEpochMs = 1_000L
            )
        )

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                SettingsScreen(
                    preferences = AppPreferences(themeMode = ThemeMode.DARK),
                    onOpenNotifications = {},
                    onOpenSound = {},
                    onOpenAbout = {},
                    customPlaylists = saved,
                    customPlaylistLoadState = CustomPlaylistLoadUiState(
                        successMessage = "Saved 18 channels from My Sports"
                    ),
                    onLoadCustomPlaylistUrl = { submittedUrl = it },
                    onRemoveCustomPlaylist = { removedId = it }
                )
            }
        }

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToKey("settings_custom_m3u_card")
        composeRule.onNodeWithTag("settings_custom_m3u_load_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("settings_custom_m3u_input").performTextInput("https://example.com/live.m3u8")
        composeRule.onNodeWithTag("settings_custom_m3u_load_button").assertIsEnabled().performClick()
        assertEquals("https://example.com/live.m3u8", submittedUrl)
        composeRule.onNodeWithTag("settings_custom_m3u_success").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_remove_m3u_custom_m3u_1").performClick()
        assertEquals("custom_m3u_1", removedId)
    }

    @Test
    fun aboutScreenDisplaysIdentityVersionAndBackWithoutUpdateButton() {
        var backClicked = false

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                AboutSettingsScreen(
                    onBack = { backClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("about_app_name").assertIsDisplayed()
        composeRule.onNodeWithText("App Version: ${BuildConfig.VERSION_NAME}").assertExists()
        composeRule.onNodeWithTag("about_m3u_update_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_m3u_update_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_sub_back").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun tvGuideStorePersistsAcrossRestartsStagesWebsiteDiffAndBannerAppliesIncrementally() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nowMs = System.currentTimeMillis()
        val fixedClock = java.time.Clock.fixed(java.time.Instant.ofEpochMilli(nowMs), java.time.ZoneOffset.UTC)
        val initialStore = LiveSoccerTvGuideStore(context, fixedClock)
        initialStore.clear()

        // 1. Initial daily fetch saves entries permanently on disk without prompting
        initialStore.processFetchedSnapshot(
            incomingByEventId = mapOf(
                "ev1" to SavedTvGuideEntry(
                    eventId = "ev1",
                    matchDateIso = "2026-12-12",
                    homeTeam = "Arsenal",
                    awayTeam = "Chelsea",
                    startTimeEpochMs = nowMs + 3600_000L,
                    channels = listOf("Sky Sports Main Event"),
                    updatedAtEpochMs = nowMs
                )
            ),
            activeTodayEventIds = setOf("ev1"),
            todayIso = "2026-12-12",
            nowEpochMs = nowMs
        )
        assertFalse(initialStore.shouldAutoSyncToday("2026-12-12", nowMs + 600_000L))

        // 2. Simulated app restart reloads saved TV guide from disk immediately
        val restartedStore = LiveSoccerTvGuideStore(context, fixedClock)
        val reloaded = restartedStore.loadIfNeeded()
        assertEquals(listOf("Sky Sports Main Event"), reloaded["ev1"])
        assertEquals(TvGuideUpdateStatus.IDLE, restartedStore.uiState.value.status)

        // 3. Website change check detects a newly added channel & fixture -> asks update while keeping ev1 intact
        val preApply = restartedStore.processFetchedSnapshot(
            incomingByEventId = mapOf(
                "ev1" to SavedTvGuideEntry(
                    eventId = "ev1",
                    matchDateIso = "2026-12-12",
                    homeTeam = "Arsenal",
                    awayTeam = "Chelsea",
                    startTimeEpochMs = nowMs + 3600_000L,
                    channels = listOf("Sky Sports Main Event", "beIN Sports 1"),
                    updatedAtEpochMs = nowMs
                ),
                "ev2" to SavedTvGuideEntry(
                    eventId = "ev2",
                    matchDateIso = "2026-12-12",
                    homeTeam = "Real Madrid",
                    awayTeam = "Sevilla",
                    startTimeEpochMs = nowMs + 7200_000L,
                    channels = listOf("ESPN+"),
                    updatedAtEpochMs = nowMs
                )
            ),
            activeTodayEventIds = setOf("ev1", "ev2"),
            todayIso = "2026-12-12",
            nowEpochMs = nowMs
        )
        assertEquals(listOf("Sky Sports Main Event"), preApply["ev1"])
        assertEquals(TvGuideUpdateStatus.UPDATE_AVAILABLE, restartedStore.uiState.value.status)

        // 4. Applying update merges added/changed items without wiping existing entries
        val postApply = restartedStore.applyPendingUpdate(nowMs + 1000L)
        assertEquals(listOf("Sky Sports Main Event", "beIN Sports 1"), postApply["ev1"])
        assertEquals(listOf("ESPN+"), postApply["ev2"])
        assertEquals(TvGuideUpdateStatus.UP_TO_DATE, restartedStore.uiState.value.status)

        var bannerUpdated = false
        var bannerDismissed = false
        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                TvGuideUpdateBanner(
                    state = TvGuideUpdateUiState(
                        status = TvGuideUpdateStatus.UPDATE_AVAILABLE,
                        savedMatchCount = 1,
                        savedChannelCount = 1,
                        diff = TvGuideDiffSummary(addedMatches = 1, updatedMatches = 1, addedChannels = 2)
                    ),
                    onUpdateClick = { bannerUpdated = true },
                    onDismissClick = { bannerDismissed = true }
                )
            }
        }
        composeRule.onNodeWithTag("tv_guide_update_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("tv_guide_banner_update_button").performClick()
        assertTrue(bannerUpdated)
        composeRule.onNodeWithTag("tv_guide_banner_dismiss_button").performClick()
        assertTrue(bannerDismissed)
    }

    @Test
    fun liveScreenHasHeroStageGlobalSearchAndWatchColumn() {
        val now = Instant.now()
        val liveWithTv = SportEvent(
            id = "live_tv",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "Arsenal vs Chelsea",
            startTimeUtc = now.minusSeconds(3900),
            status = EventStatus.LIVE,
            statusDetail = "65'",
            homeTeam = TeamInfo(id = "359", name = "Arsenal", shortName = "ARS", score = "2"),
            awayTeam = TeamInfo(id = "363", name = "Chelsea", shortName = "CHE", score = "1")
        )
        val liveWithoutTv = SportEvent(
            id = "live_no_tv",
            sportType = SportType.FOOTBALL,
            competitionName = "La Liga",
            title = "Real Madrid vs Sevilla",
            startTimeUtc = now.minusSeconds(2500),
            status = EventStatus.LIVE,
            statusDetail = "42'",
            homeTeam = TeamInfo(id = "86", name = "Real Madrid", shortName = "RMA", score = "1"),
            awayTeam = TeamInfo(id = "243", name = "Sevilla", shortName = "SEV", score = "0")
        )
        val upcomingWithTv = SportEvent(
            id = "upcoming_tv",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "Liverpool vs Tottenham",
            startTimeUtc = now.plusSeconds(5400),
            status = EventStatus.UPCOMING,
            statusDetail = "19:30",
            homeTeam = TeamInfo(id = "364", name = "Liverpool", shortName = "LIV"),
            awayTeam = TeamInfo(id = "367", name = "Tottenham", shortName = "TOT")
        )
        val upcomingMatch = SportEvent(
            id = "upcoming_1",
            sportType = SportType.FOOTBALL,
            competitionName = "Serie A",
            title = "Inter vs Milan",
            startTimeUtc = now.plusSeconds(7200),
            status = EventStatus.UPCOMING,
            statusDetail = "20:00",
            homeTeam = TeamInfo(id = "110", name = "Inter", shortName = "INT"),
            awayTeam = TeamInfo(id = "103", name = "AC Milan", shortName = "ACM")
        )
        val tvChannel = ChannelEntity(
            id = "ch_sky_pl",
            playlistId = "p1",
            name = "Sky Sports Premier League",
            streamUrl = "https://cdn.example/sky_pl.m3u8",
            logoUrl = null,
            groupTitle = "Sports",
            tvgId = "sky.pl",
            tvgName = "Sky Sports PL",
            headersJson = "{}",
            sortOrder = 0
        )

        var searchOpened = false
        var remindedId: String? = null

        composeRule.setContent {
            SportSkyTheme(ThemeMode.LIGHT) {
                LiveScreen(
                    snapshot = SportsFeedSnapshot(
                        ethiopianDateIso = "2026-12-11",
                        fetchedAtEpochMs = now.toEpochMilli(),
                        liveNow = listOf(liveWithTv, liveWithoutTv),
                        upcomingToday = listOf(upcomingWithTv, upcomingMatch),
                        isLoading = false
                    ),
                    preferences = AppPreferences(themeMode = ThemeMode.LIGHT),
                    matchedChannelsByEventId = mapOf(
                        "live_tv" to listOf(tvChannel),
                        "upcoming_tv" to listOf(tvChannel)
                    ),
                    onTogglePinLeague = {},
                    onManualRefresh = {},
                    onMatchClick = {},
                    onWatchMatchChannel = { _, _ -> },
                    onToggleMatchReminder = { remindedId = it.id },
                    onOpenGlobalSearch = { searchOpened = true }
                )
            }
        }

        // Cluttered inline search bar moved to single floating Global Search trigger
        composeRule.onNodeWithTag("live_search_input").assertDoesNotExist()
        composeRule.onNodeWithTag("global_search_trigger").assertIsDisplayed().performClick()
        assertTrue(searchOpened)

        // Hero stage showcases featured matches; Watch column preserves uniform spacing
        composeRule.onNodeWithTag("arena_hero_pager").assertIsDisplayed()
        composeRule.onNodeWithTag("arena_hero_card_live_tv").assertExists()
        composeRule.onAllNodesWithTag("watch_button_live_tv").onFirst().assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("watch_button_live_no_tv", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onAllNodesWithTag("watch_spacer_live_no_tv", useUnmergedTree = true).onFirst().assertExists()
        composeRule.onNodeWithTag("watch_upcoming_upcoming_tv", useUnmergedTree = true).assertIsDisplayed().assertIsNotEnabled()
        composeRule.onAllNodesWithTag("live_matches_list")[1].performScrollToKey("today_top_ev_upcoming_1")
        composeRule.onNodeWithTag("watch_spacer_upcoming_1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("match_bell_upcoming_1", useUnmergedTree = true).performClick()
        assertEquals("upcoming_1", remindedId)
    }

    @Test
    fun globalSearchSheetAndMiniPlayerBarRespondCorrectly() {
        var expanded = false
        var playPauseClicked = false
        var closed = false
        var clickedMatchId: String? = null
        val showSearch = androidx.compose.runtime.mutableStateOf(false)
        val sampleMatch = SportEvent(
            id = "gs_ev_1",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "Arsenal vs Liverpool",
            startTimeUtc = Instant.now(),
            status = EventStatus.LIVE,
            statusDetail = "55'",
            homeTeam = TeamInfo(id = "359", name = "Arsenal", shortName = "ARS", score = "1"),
            awayTeam = TeamInfo(id = "364", name = "Liverpool", shortName = "LIV", score = "1")
        )

        composeRule.setContent {
            SportSkyTheme(ThemeMode.DARK) {
                if (!showSearch.value) {
                    com.example.player.PersistentMiniPlayerBar(
                        session = com.example.player.MiniPlayerSession(
                            channelId = "ch_1",
                            eventId = "gs_ev_1",
                            title = "beIN Sports 1",
                            subtitle = "Arsenal vs Liverpool",
                            isLive = true
                        ),
                        playbackState = com.example.player.PlaybackUiState.Playing(isPaused = false),
                        activeEngine = com.example.player.PlaybackEngine.EXO_PLAYER,
                        onExpand = { expanded = true },
                        onTogglePlayPause = { playPauseClicked = true },
                        onClose = { closed = true }
                    )
                } else {
                    com.example.ui.components.GlobalSearchSheet(
                        matches = listOf(sampleMatch),
                        channels = emptyList(),
                        leagues = emptyList(),
                        matchedChannelsByEventId = emptyMap(),
                        onDismiss = { showSearch.value = false },
                        onMatchClick = { clickedMatchId = it.id },
                        onChannelClick = {},
                        onLeagueClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("mini_player_bar").assertIsDisplayed().performClick()
        assertTrue(expanded)
        composeRule.onNodeWithTag("mini_player_play_pause").performClick()
        assertTrue(playPauseClicked)
        composeRule.onNodeWithTag("mini_player_close").performClick()
        assertTrue(closed)

        composeRule.runOnUiThread { showSearch.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("global_search_input").assertIsDisplayed().performTextInput("Arsenal")
        composeRule.onNodeWithTag("global_search_match_gs_ev_1").assertIsDisplayed().performClick()
        assertEquals("gs_ev_1", clickedMatchId)
    }

    @Test
    fun themeNotificationAndSoundPreferencesPersistInDataStore() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        // Theme persistence
        repo.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repo.preferences.first().themeMode)
        repo.setThemeMode(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, repo.preferences.first().themeMode)
        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.preferences.first().themeMode)

        // Notification master + 5 individual category controls
        repo.setNotificationsEnabled(false)
        repo.setNotifyMatchStarting(false)
        repo.setNotifyGoalAlerts(true)
        repo.setNotifyMatchResults(false)
        repo.setNotifyFavoriteTeams(false)
        repo.setNotifyFavoriteLeagues(true)

        val notifPrefs = repo.preferences.first()
        assertFalse(notifPrefs.notificationsEnabled)
        assertFalse(notifPrefs.notifyMatchStarting)
        assertTrue(notifPrefs.notifyGoalAlerts)
        assertFalse(notifPrefs.notifyMatchResults)
        assertFalse(notifPrefs.notifyFavoriteTeams)
        assertTrue(notifPrefs.notifyFavoriteLeagues)

        // Sound & vibration controls
        repo.setSoundEnabled(false)
        repo.setMatchNotificationSoundEnabled(false)
        repo.setGoalAlertSoundEnabled(true)
        repo.setNotificationVibrationEnabled(false)

        val soundPrefs = repo.preferences.first()
        assertFalse(soundPrefs.soundEnabled)
        assertFalse(soundPrefs.matchNotificationSoundEnabled)
        assertTrue(soundPrefs.goalAlertSoundEnabled)
        assertFalse(soundPrefs.notificationVibrationEnabled)

        // Recently viewed leagues tracking
        repo.recordRecentlyViewedLeague("eng.1")
        repo.recordRecentlyViewedLeague("esp.1")
        val recent = repo.preferences.first().recentlyViewedLeagues
        assertEquals("esp.1", recent.first())
        assertTrue("eng.1" in recent)
    }

    @Test
    fun customM3uAndM3u8LinksPersistAlongsideBundledPlaylistUntilRemoved() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val m3uBody = """
                #EXTM3U
                #EXTINF:-1 tvg-id="sky.1" group-title="Sports",Sky Sports 1
                https://stream.example/sky1.m3u8
                #EXTINF:-1 tvg-id="tnt.1" group-title="Sports",TNT Sports 1
                https://stream.example/tnt1.m3u8
            """.trimIndent()
            val singleHlsBody = """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-STREAM-INF:BANDWIDTH=1200000
                chunklist.m3u8
            """.trimIndent()

            val mockClient = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val url = chain.request().url.toString()
                    val body = when {
                        url.endsWith("custom.m3u") -> m3uBody
                        url.endsWith("live.m3u8") -> singleHlsBody
                        else -> ""
                    }
                    val code = if (body.isNotEmpty()) 200 else 404
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 200) "OK" else "Not Found")
                        .body(body.toResponseBody("application/x-mpegURL".toMediaType()))
                        .build()
                })
                .build()

            val repo = PlaylistRepository(database = db, httpClient = mockClient, context = context)
            assertTrue(repo.ensureBundledPlaylistLoaded())
            val bundledCount = repo.activeChannels.first().size
            assertTrue(bundledCount > 0)

            // Load custom .m3u playlist -> added alongside built-in channels
            val m3uRes = repo.loadCustomM3uUrl("https://cdn.example.com/custom.m3u")
            assertTrue(m3uRes.isSuccess)
            assertEquals(2, m3uRes.getOrThrow().channelCount)
            assertEquals(bundledCount + 2, repo.activeChannels.first().size)

            // Load single .m3u8 stream URL -> added as playable channel and saved in Room
            val hlsRes = repo.loadCustomM3uUrl("https://cdn.example.com/live.m3u8")
            assertTrue(hlsRes.isSuccess)
            assertEquals(1, hlsRes.getOrThrow().channelCount)
            assertEquals(bundledCount + 3, repo.activeChannels.first().size)

            val savedCustoms = repo.customPlaylists.first()
            assertEquals(2, savedCustoms.size)

            // Removing a custom link leaves built-in channels intact
            repo.removeCustomPlaylist(savedCustoms.first().id)
            assertEquals(1, repo.customPlaylists.first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun aiPredictionScreenAndDetailsRenderExpectedTabsAndMarkets() {
        val sampleToday = com.example.data.predictions.MatchPrediction(
            id = "2026-12-11_m1",
            predictionDateEat = "2026-12-11",
            eventId = "m1",
            leagueSlug = "eng.1",
            competitionName = "Premier League",
            homeTeamId = "360",
            homeTeamName = "Manchester United",
            homeTeamShortName = "MUN",
            homeTeamLogoUrl = null,
            awayTeamId = "359",
            awayTeamName = "Arsenal",
            awayTeamShortName = "ARS",
            awayTeamLogoUrl = null,
            kickoffUtc = Instant.parse("2026-12-11T17:30:00Z"),
            generatedAtUtc = Instant.parse("2026-12-11T05:00:00Z"),
            predictedWinner = com.example.data.predictions.PredictedWinner.AWAY,
            predictedHomeGoals = 1,
            predictedAwayGoals = 2,
            homeWinProb = 27,
            drawProb = 25,
            awayWinProb = 48,
            bttsYesProb = 65,
            bttsNoProb = 35,
            over15Prob = 80,
            under15Prob = 20,
            over25Prob = 57,
            under25Prob = 43,
            over35Prob = 30,
            under35Prob = 70,
            confidencePercent = 74,
            homeForm = emptyList(),
            awayForm = emptyList(),
            headToHead = emptyList(),
            analysisText = "Arsenal enter with stronger attacking output.",
            priorityScore = 0,
            actualStatus = EventStatus.UPCOMING,
            actualStatusDetail = "",
            actualHomeScore = null,
            actualAwayScore = null,
            resultUpdatedAtUtc = null
        )

        val selectedForDetails = androidx.compose.runtime.mutableStateOf<com.example.data.predictions.MatchPrediction?>(null)
        composeRule.setContent {
            SportSkyTheme(ThemeMode.LIGHT) {
                val active = selectedForDetails.value
                if (active == null) {
                    com.example.ui.predictions.AiPredictionScreen(
                        todayPredictions = listOf(sampleToday),
                        yesterdayPredictions = emptyList(),
                        uiState = com.example.data.predictions.AiPredictionsUiState(
                            todayDateEat = "2026-12-11",
                            yesterdayDateEat = "2026-12-10"
                        ),
                        onRetryError = {},
                        onViewDetails = { selectedForDetails.value = it }
                    )
                } else {
                    com.example.ui.predictions.AiPredictionDetailScreen(
                        prediction = active,
                        onBack = { selectedForDetails.value = null }
                    )
                }
            }
        }

        // Today & Yesterday tabs exist, Today shown by default, NO manual Generate button
        composeRule.onNodeWithTag("ai_prediction_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_pred_tab_yesterday").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_pred_tab_today").assertIsDisplayed()
        composeRule.onNodeWithText("Generate Prediction", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Premier League").assertIsDisplayed()
        composeRule.onNodeWithText("Manchester United").assertIsDisplayed()
        composeRule.onNodeWithText("Arsenal").assertIsDisplayed()
        composeRule.onNodeWithTag("prediction_details_btn_${sampleToday.id}").performClick()

        // Details screen renders all required prediction sections
        composeRule.onNodeWithTag("ai_prediction_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Match Winner (1X2)").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_pred_detail_list").performScrollToKey("exact_score_section")
        composeRule.onNodeWithText("Predicted Exact Score").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_pred_detail_list").performScrollToKey("markets_section")
        composeRule.onNodeWithText("Goals & BTTS Probabilities").assertIsDisplayed()
        composeRule.onNodeWithText("Both Teams to Score").assertIsDisplayed()
    }
}
