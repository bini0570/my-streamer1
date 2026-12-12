package com.example

import com.example.data.local.entities.ChannelEntity
import com.example.data.playlist.M3UParser
import com.example.data.playlist.PlaylistRepository
import com.example.data.sports.EventStatus
import com.example.data.sports.LineupPlayer
import com.example.data.sports.MatchEventType
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.TeamInfo
import com.example.data.sports.providers.EspnScoreboardClient
import com.example.data.sports.providers.LiveSoccerTvClient
import com.example.player.buildFootballFormationRows
import com.example.ui.live.ChannelMatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

class SportSkyCoreUnitTest {

    private val testJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private val testEspnClient = EspnScoreboardClient(OkHttpClient())

    @Test
    fun parsesMalformedDoubleCommaAndCustomHeaders() {
        val sample = """
            #EXTM3U url-tvg="https://example.com/epg.xml"
            #PLAYLIST:Test Sports
            #EXTINF:-1 tvg-id="ArenaSport1.sk@SD" tvg-logo="https://i.imgur.com/2qf67zW.png" group-title="Sports",like Gecko) Chrome/149.0.0.0 Safari/537.3" group-title="Sports",Arena Sport 1
            #EXTVLCOPT:http-user-agent=CustomUA/2.0
            #EXTVLCOPT:http-referrer=https://ref.example.com/
            #EXTHTTP:{"Origin":"https://origin.example.com","X-Token":"abc123"}
            https://stream.example.com/arena1/index.m3u8|Authorization=Bearer%20xyz

            #EXTINF:-1 group-title="News;Sports",Duplicate Should Skip
            https://stream.example.com/arena1/index.m3u8

            #EXTINF:-1 group-title="Outdoor;Sports",Valid Second
            https://stream.example.com/second.m3u8

            #EXTINF:-1 group-title="Sports",Bad Url
            not-a-valid-url
        """.trimIndent()

        val parsed = M3UParser.parseText(sample)
        assertEquals("Test Sports", parsed.title)
        assertEquals("https://example.com/epg.xml", parsed.epgUrl)
        assertEquals(2, parsed.channels.size)
        assertEquals(1, parsed.skippedDuplicateCount)
        assertEquals(1, parsed.skippedMalformedCount)

        val first = parsed.channels[0]
        assertEquals("Arena Sport 1", first.name)
        assertEquals("https://stream.example.com/arena1/index.m3u8", first.streamUrl)
        assertEquals("CustomUA/2.0", first.headers["User-Agent"])
        assertEquals("https://ref.example.com/", first.headers["Referer"])
        assertEquals("https://origin.example.com", first.headers["Origin"])
        assertEquals("abc123", first.headers["X-Token"])
        assertEquals("Bearer xyz", first.headers["Authorization"])

        assertEquals("Outdoor · Sports", parsed.channels[1].groupTitle)
    }

    @Test
    fun mergesMultipleM3uPlaylistsAndVerifiesBundledSportsAsset() {
        assertEquals(
            "https://raw.githubusercontent.com/bini0570/Iptv/main/playlist.m3u",
            PlaylistRepository.normalizePlaylistUrl("https://github.com/bini0570/Iptv/blob/main/playlist.m3u")
        )

        val pl1 = M3UParser.parseText(
            """
            #EXTM3U url-tvg="https://example.com/guide.xml"
            #EXTINF:-1 group-title="Sports",beIN Sports 1
            https://stream.example.com/bein1.m3u8
            #EXTINF:-1 group-title="Sports",Sky Sports PL
            https://stream.example.com/skypl.m3u8
            """.trimIndent()
        )
        val pl2 = M3UParser.parseText(
            """
            #EXTM3U
            #EXTINF:-1 group-title="Sports",beIN Sports 1 Duplicate
            https://stream.example.com/bein1.m3u8
            #EXTINF:-1 group-title="Sports",TNT Sports 1
            https://stream.example.com/tnt1.m3u8
            """.trimIndent()
        )
        val merged = PlaylistRepository.mergeParsedPlaylists(listOf(pl1, pl2))
        assertEquals(3, merged.channels.size)
        assertEquals(listOf("beIN Sports 1", "Sky Sports PL", "TNT Sports 1"), merged.channels.map { it.name })
        assertEquals(listOf(0, 1, 2), merged.channels.map { it.sortOrder })
        assertEquals("https://example.com/guide.xml", merged.epgUrl)
        assertEquals(1, merged.skippedDuplicateCount)

        val bundledSportsAsset = File("src/main/assets/playlists/Sports.m3u").takeIf { it.exists() }
            ?: File("app/src/main/assets/playlists/Sports.m3u").takeIf { it.exists() }
        assertNotNull("Bundled Sports.m3u asset should exist", bundledSportsAsset)
        val parsedSports = bundledSportsAsset!!.inputStream().use { M3UParser.parse(it) }
        assertTrue("Bundled Sports.m3u should parse valid channels", parsedSports.channels.isNotEmpty())
    }

    @Test
    fun filtersSportsStrictlyByEthiopianDateAndProviderStatus() {
        val todayEat = LocalDate.of(2026, 12, 7)

        // 2026-12-06T22:30:00Z == 2026-12-07T01:30:00+03:00 (TODAY in Addis Ababa!)
        val earlyMorningEat = SportEvent(
            id = "epl_early",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "MCI vs LIV",
            startTimeUtc = Instant.parse("2026-12-06T22:30:00Z"),
            status = EventStatus.LIVE,
            statusDetail = "63'"
        )
        // Past start time, but provider status is still UPCOMING -> MUST NOT be promoted to LIVE
        val delayedUpcoming = SportEvent(
            id = "epl_upcoming",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "ARS vs CHE",
            startTimeUtc = Instant.parse("2026-12-07T08:00:00Z"),
            status = EventStatus.UPCOMING,
            statusDetail = "Scheduled"
        )
        val finishedToday = delayedUpcoming.copy(id = "fin", status = EventStatus.FINISHED)
        val cancelledToday = delayedUpcoming.copy(id = "can", status = EventStatus.CANCELLED)
        val postponedToday = delayedUpcoming.copy(id = "ppd", status = EventStatus.POSTPONED)
        // Yesterday in Addis Ababa -> should appear in yesterdayGames
        val yesterdayEat = delayedUpcoming.copy(
            id = "yest_fin",
            status = EventStatus.FINISHED,
            startTimeUtc = Instant.parse("2026-12-06T16:00:00Z")
        )
        // Tomorrow in Addis Ababa -> should appear in incomingGames (Tomorrow)
        val tomorrowEat = delayedUpcoming.copy(
            id = "ucl_tomorrow",
            startTimeUtc = Instant.parse("2026-12-08T18:00:00Z")
        )
        // 2 days ago in Addis Ababa -> must be excluded
        val olderEat = earlyMorningEat.copy(
            id = "older",
            startTimeUtc = Instant.parse("2026-12-05T18:00:00Z")
        )

        val result = SportsDateFilter.filterForLiveCenter(
            events = listOf(
                earlyMorningEat,
                delayedUpcoming,
                finishedToday,
                cancelledToday,
                postponedToday,
                yesterdayEat,
                tomorrowEat,
                olderEat
            ),
            todayEat = todayEat
        )

        assertEquals(listOf("yest_fin"), result.yesterdayGames.map { it.id })
        assertEquals(listOf("epl_early"), result.liveNow.map { it.id })
        assertEquals(listOf("epl_upcoming"), result.upcomingToday.map { it.id })
        assertEquals(listOf("fin"), result.finishedToday.map { it.id })
        assertEquals(listOf("ucl_tomorrow"), result.incomingGames.map { it.id })
    }

    @Test
    fun channelMatcherReturnsOnlyMatchingChannelsOrEmpty() {
        val sampleChannels = listOf(
            com.example.data.local.entities.ChannelEntity(
                id = "1", playlistId = "b", name = "ESPN (United States) HD (720p)",
                streamUrl = "https://ex.com/espn.m3u8", logoUrl = null, groupTitle = "Sports",
                tvgId = null, tvgName = null, sortOrder = 0
            ),
            com.example.data.local.entities.ChannelEntity(
                id = "2", playlistId = "b", name = "ESPN 2 HD (720p)",
                streamUrl = "https://ex.com/espn2.m3u8", logoUrl = null, groupTitle = "Sports",
                tvgId = null, tvgName = null, sortOrder = 1
            ),
            com.example.data.local.entities.ChannelEntity(
                id = "3", playlistId = "b", name = "Fox Sports 1 (720p)",
                streamUrl = "https://ex.com/fs1.m3u8", logoUrl = null, groupTitle = "Sports",
                tvgId = null, tvgName = null, sortOrder = 2
            ),
            com.example.data.local.entities.ChannelEntity(
                id = "4", playlistId = "b", name = "beIN Sports USA (576p)",
                streamUrl = "https://ex.com/bein.m3u8", logoUrl = null, groupTitle = "Sports",
                tvgId = null, tvgName = null, sortOrder = 3
            )
        )

        val espnGame = SportEvent(
            id = "g1", sportType = SportType.FOOTBALL, competitionName = "La Liga",
            title = "RMA vs BAR", startTimeUtc = Instant.parse("2026-12-07T20:00:00Z"),
            status = EventStatus.LIVE, statusDetail = "41'",
            broadcastChannels = listOf("ESPN")
        )
        val matchedEspn = com.example.ui.live.ChannelMatcher.findMatchingChannels(espnGame, sampleChannels)
        assertEquals(listOf("1"), matchedEspn.map { it.id })

        val fs1Game = espnGame.copy(id = "g2", broadcastChannels = listOf("FS1"))
        val matchedFs1 = com.example.ui.live.ChannelMatcher.findMatchingChannels(fs1Game, sampleChannels)
        assertEquals(listOf("3"), matchedFs1.map { it.id })

        val peacockGame = espnGame.copy(id = "g3", broadcastChannels = listOf("Peacock"))
        val matchedPeacock = com.example.ui.live.ChannelMatcher.findMatchingChannels(peacockGame, sampleChannels)
        assertTrue(matchedPeacock.isEmpty())

        // Finished games must NEVER be linked to any TV channel
        val finishedGame = espnGame.copy(id = "g4", status = EventStatus.FINISHED, statusDetail = "FT")
        val matchedFinished = com.example.ui.live.ChannelMatcher.findMatchingChannels(finishedGame, sampleChannels)
        assertTrue(matchedFinished.isEmpty())
    }

    @Test
    fun espnSoccerLeagueResolutionAndDateWindowsWorkAccurately() {
        val today = LocalDate.of(2026, 12, 7)
        assertEquals(
            listOf("20261205", "20261206", "20261207", "20261208"),
            SportsDateFilter.espnSingleDateParams(today, includeFutureDays = false)
        )
        assertEquals(
            listOf("20261205", "20261206", "20261207", "20261208", "20261209"),
            SportsDateFilter.espnSingleDateParams(today, includeFutureDays = true)
        )
        assertEquals(
            listOf("20261209"),
            SportsDateFilter.espnFutureOnlyDateParams(today)
        )
        assertEquals(
            listOf("20261206", "20261207"),
            SportsDateFilter.espnQuickTodayDateParams(today)
        )

        val ucl775Ev = testJson.parseToJsonElement("""{"uid":"s:600~l:775~e:401915290"}""").jsonObject
        assertEquals("UEFA Champions League" to "uefa.champions", testEspnClient.resolveSoccerEventLeague(ucl775Ev))

        val eplEv = testJson.parseToJsonElement("""{"uid":"s:600~l:23~e:701234"}""").jsonObject
        assertEquals("Premier League" to "eng.1", testEspnClient.resolveSoccerEventLeague(eplEv))

        val saudiEv = testJson.parseToJsonElement("""{"uid":"s:600~l:2488~e:709999"}""").jsonObject
        assertEquals("Saudi Pro League" to "ksa.1", testEspnClient.resolveSoccerEventLeague(saudiEv))

        val laLigaByHref = testJson.parseToJsonElement(
            """{"links":[{"href":"https://www.espn.com/soccer/league/_/name/esp.1"}]}"""
        ).jsonObject
        assertEquals("La Liga" to "esp.1", testEspnClient.resolveSoccerEventLeague(laLigaByHref))

        assertEquals("uefa.champions", EspnScoreboardClient.resolveSoccerSlugByName("UEFA Champions League"))
        assertEquals("ksa.1", EspnScoreboardClient.resolveSoccerSlugByName("Saudi Pro League"))

        // Generic stage names ("League Phase", "Group Phase", "Group Stage") must NEVER be returned as tournament names
        val uclLeaguePhaseEv = testJson.parseToJsonElement(
            """
            {
              "uid": "s:600~l:999999~e:111",
              "season": { "slug": "league-phase", "displayName": "UEFA Champions League - League Phase" },
              "competitions": [{ "notes": [{ "headline": "UEFA Champions League - League Phase" }] }]
            }
            """.trimIndent()
        ).jsonObject
        val (resolvedName1, resolvedSlug1) = testEspnClient.resolveSoccerEventLeague(uclLeaguePhaseEv)
        assertEquals("UEFA Champions League", resolvedName1)
        assertEquals("uefa.champions", resolvedSlug1)

        val groupPhaseFromNotesEv = testJson.parseToJsonElement(
            """
            {
              "uid": "s:600~l:888888~e:222",
              "season": { "slug": "group-phase" },
              "competitions": [{ "notes": [{ "headline": "CAF Champions League - Group Stage" }] }]
            }
            """.trimIndent()
        ).jsonObject
        val (resolvedName2, _) = testEspnClient.resolveSoccerEventLeague(groupPhaseFromNotesEv)
        assertEquals("CAF Champions League", resolvedName2)

        val pureGenericStageEv = testJson.parseToJsonElement(
            """
            {
              "uid": "s:600~l:777777~e:333",
              "season": { "slug": "league-phase", "name": "Group Phase" }
            }
            """.trimIndent()
        ).jsonObject
        val (resolvedName3, _) = testEspnClient.resolveSoccerEventLeague(pureGenericStageEv)
        assertFalse("Should not return generic stage name", resolvedName3.contains("Phase", ignoreCase = true))
        assertEquals("International Football", resolvedName3)

        // Stage-first notes ("Quarterfinals - 1st Leg - UEFA Europa League") must resolve to UEFA Europa League
        val europaStageFirstEv = testJson.parseToJsonElement(
            """
            {
              "uid": "s:600~l:0~e:444",
              "season": { "slug": "quarterfinals" },
              "competitions": [{ "notes": [{ "headline": "Quarterfinals - 1st Leg - UEFA Europa League" }] }]
            }
            """.trimIndent()
        ).jsonObject
        assertEquals("UEFA Europa League" to "uefa.europa", testEspnClient.resolveSoccerEventLeague(europaStageFirstEv))

        // Scoreboard/table /league/{slug} hrefs and $ref URLs must resolve Europa League & International Friendly
        val europaByScoreboardHref = testJson.parseToJsonElement(
            """{"links":[{"href":"https://www.espn.com/soccer/scoreboard/_/league/uefa.europa"}]}"""
        ).jsonObject
        assertEquals("UEFA Europa League" to "uefa.europa", testEspnClient.resolveSoccerEventLeague(europaByScoreboardHref))

        val friendlyByCompType = testJson.parseToJsonElement(
            """{"uid":"s:600~l:0~e:555","competitions":[{"type":{"text":"International Friendly"}}]}"""
        ).jsonObject
        assertEquals("International Friendly" to "fifa.friendly", testEspnClient.resolveSoccerEventLeague(friendlyByCompType))

        // Dynamically learned ESPN numeric league IDs must resolve subsequent soccer/all events
        testEspnClient.learnSoccerLeagueId("999001", "UEFA Europa League", "uefa.europa")
        val learnedEuropaEv = testJson.parseToJsonElement("""{"uid":"s:600~l:999001~e:666"}""").jsonObject
        assertEquals("UEFA Europa League" to "uefa.europa", testEspnClient.resolveSoccerEventLeague(learnedEuropaEv))

        testEspnClient.learnSoccerLeagueId("999002", "International Friendly", "fifa.friendly")
        val learnedFriendlyEv = testJson.parseToJsonElement("""{"uid":"s:600~l:999002~e:777"}""").jsonObject
        assertEquals("International Friendly" to "fifa.friendly", testEspnClient.resolveSoccerEventLeague(learnedFriendlyEv))
    }

    @Test
    fun espnFootballSummaryParsesLiveScoresStatsTimelineLineupsStandingsAndForm() {
        val sampleJson = """
            {
              "header": {
                "competitions": [{
                  "status": {
                    "displayClock": "67'",
                    "type": { "state": "in", "shortDetail": "67'" }
                  },
                  "competitors": [
                    { "id": "359", "homeAway": "home", "score": "2" },
                    { "id": "363", "homeAway": "away", "score": "1" }
                  ]
                }]
              },
              "boxscore": {
                "teams": [
                  {
                    "team": { "id": "363", "displayName": "Chelsea" },
                    "statistics": [
                      { "name": "possessionPct", "displayValue": "42" },
                      { "name": "shotsOnTarget", "value": 3.0 },
                      { "name": "saves", "displayValue": "4" },
                      { "name": "wonCorners", "displayValue": "2" }
                    ]
                  },
                  {
                    "team": { "id": "359", "displayName": "Arsenal" },
                    "statistics": [
                      { "name": "possessionPct", "displayValue": "58" },
                      { "name": "shotsOnTarget", "value": 6.0 },
                      { "name": "saves", "displayValue": "2" },
                      { "name": "wonCorners", "displayValue": "7" }
                    ]
                  }
                ],
                "form": [
                  {
                    "team": { "id": "359", "displayName": "Arsenal" },
                    "events": [
                      {
                        "id": "old1",
                        "gameDate": "2026-11-10T15:00Z",
                        "homeTeamId": "359",
                        "awayTeamId": "999",
                        "homeTeamScore": "1",
                        "awayTeamScore": "1",
                        "opponent": { "abbreviation": "TOT", "displayName": "Tottenham" }
                      },
                      {
                        "id": "new1",
                        "gameDate": "2026-12-01T15:00Z",
                        "homeTeamId": "359",
                        "awayTeamId": "888",
                        "homeTeamScore": "3",
                        "awayTeamScore": "0",
                        "opponent": { "abbreviation": "MCI", "displayName": "Man City" }
                      }
                    ]
                  }
                ]
              },
              "keyEvents": [
                {
                  "clock": { "displayValue": "14'" },
                  "type": { "text": "Goal" },
                  "scoringPlay": true,
                  "team": { "id": "359" },
                  "participants": [{ "athlete": { "displayName": "Bukayo Saka" } }]
                },
                {
                  "clock": { "displayValue": "28'" },
                  "type": { "text": "Goal Kick" },
                  "scoringPlay": false,
                  "team": { "id": "363" },
                  "participants": [{ "athlete": { "displayName": "Robert Sanchez" } }]
                },
                {
                  "clock": { "displayValue": "39'" },
                  "type": { "text": "Goal Disallowed" },
                  "scoringPlay": false,
                  "team": { "id": "363" },
                  "participants": [{ "athlete": { "displayName": "Cole Palmer" } }]
                },
                {
                  "clock": { "displayValue": "52'" },
                  "type": { "text": "Yellow Card" },
                  "yellowCard": true,
                  "team": { "id": "363" },
                  "participants": [{ "athlete": { "displayName": "Moises Caicedo" } }]
                }
              ],
              "rosters": [
                {
                  "homeAway": "home",
                  "formation": "4-3-3",
                  "team": { "id": "359", "displayName": "Arsenal" },
                  "roster": [
                    {
                      "starter": true,
                      "jersey": "7",
                      "formationPlace": 9,
                      "subbedOut": true,
                      "position": { "abbreviation": "RW" },
                      "athlete": { "displayName": "Bukayo Saka" }
                    },
                    {
                      "starter": false,
                      "jersey": "19",
                      "subbedIn": true,
                      "position": { "abbreviation": "LW" },
                      "athlete": { "displayName": "Leandro Trossard" }
                    }
                  ]
                }
              ],
              "standings": {
                "groups": [{
                  "name": "Premier League",
                  "standings": {
                    "entries": [{
                      "team": { "id": "359", "displayName": "Arsenal", "abbreviation": "ARS" },
                      "stats": [
                        { "name": "rank", "displayValue": "1" },
                        { "name": "gamesPlayed", "abbreviation": "P", "displayValue": "28" },
                        { "name": "wins", "abbreviation": "W", "displayValue": "20" },
                        { "name": "ties", "abbreviation": "D", "displayValue": "4" },
                        { "name": "losses", "abbreviation": "L", "displayValue": "4" },
                        { "name": "pointDifferential", "abbreviation": "GD", "displayValue": "+38" },
                        { "name": "points", "abbreviation": "PTS", "displayValue": "64" }
                      ]
                    }]
                  }
                }]
              }
            }
        """.trimIndent()

        val event = SportEvent(
            id = "espn_fb_1",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            leagueSlug = "eng.1",
            title = "ARS vs CHE",
            startTimeUtc = Instant.parse("2026-12-07T15:00:00Z"),
            status = EventStatus.LIVE,
            statusDetail = "60'",
            homeTeam = TeamInfo(id = "359", name = "Arsenal", shortName = "ARS", score = "1"),
            awayTeam = TeamInfo(id = "363", name = "Chelsea", shortName = "CHE", score = "1")
        )

        val root = testJson.parseToJsonElement(sampleJson).jsonObject
        val summary = testEspnClient.parseMatchSummary(root, event)

        // Live header sync
        assertEquals(EventStatus.LIVE, summary.liveStatus)
        assertEquals("2", summary.liveHomeScore)
        assertEquals("1", summary.liveAwayScore)
        assertEquals("67'", summary.liveStatusDetail)

        // Boxscore stats aligned to home=359 / away=363 (NOT swapped!)
        val poss = summary.stats.first { it.label == "Possession" }
        assertEquals("58%", poss.homeValue)
        assertEquals("42%", poss.awayValue)
        val sot = summary.stats.first { it.label == "Shots on Target" }
        assertEquals("6", sot.homeValue)
        assertEquals("3", sot.awayValue)
        val saves = summary.stats.first { it.label == "Saves" }
        assertEquals("2", saves.homeValue)
        assertEquals("4", saves.awayValue)

        // Timeline excludes "Goal Kick" and "Goal Disallowed"
        assertEquals(2, summary.timeline.size)
        assertEquals(MatchEventType.GOAL, summary.timeline[0].type)
        assertEquals("Bukayo Saka", summary.timeline[0].playerName)
        assertTrue(summary.timeline[0].isHome)
        assertEquals(MatchEventType.YELLOW_CARD, summary.timeline[1].type)
        assertFalse(summary.timeline[1].isHome)

        // Lineups parse boolean subbedOut / subbedIn & formationPlace
        assertEquals("4-3-3", summary.homeLineup?.formation)
        assertEquals(1, summary.homeLineup?.starters?.size)
        assertTrue(summary.homeLineup?.starters?.first()?.subbedOut == true)
        assertEquals(9, summary.homeLineup?.starters?.first()?.formationPlace)
        assertEquals(1, summary.homeLineup?.substitutes?.size)
        assertTrue(summary.homeLineup?.substitutes?.first()?.subbedIn == true)

        // Standings separate P (played=28) from PTS (points=64)
        assertEquals(1, summary.standingsGroups.size)
        val row = summary.standingsGroups.first().rows.first()
        assertEquals("28", row.played)
        assertEquals("64", row.points)
        assertEquals("20", row.wins)
        assertEquals("+38", row.goalDiff)

        // Form sorted newest-first with inferred W / D results
        val recent = summary.homeForm?.recentMatches.orEmpty()
        assertEquals(2, recent.size)
        assertEquals("W", recent[0].result)
        assertEquals("MCI", recent[0].opponentShortName)
        assertEquals("D", recent[1].result)

        // Upcoming match MUST return empty stats and empty timeline even if ESPN includes pre-match boxscore data
        val upcomingJson = sampleJson.replace("\"state\": \"in\"", "\"state\": \"pre\"")
        val upcomingSummary = testEspnClient.parseMatchSummary(
            testJson.parseToJsonElement(upcomingJson).jsonObject,
            event.copy(status = EventStatus.UPCOMING, statusDetail = "Scheduled")
        )
        assertTrue("Upcoming match must have no stats", upcomingSummary.stats.isEmpty())
        assertTrue("Upcoming match must have no timeline", upcomingSummary.timeline.isEmpty())
    }

    @Test
    fun footballFormationPositionsPlayersAccuratelyAcross433And4231() {
        // Real ESPN jersey-slot formationPlace order where fp=4 is CM, fp=5 is CD-R, fp=6 is CD-L
        val starters433 = listOf(
            LineupPlayer(name = "Raya", jersey = "22", position = "G", isStarter = true, formationPlace = 1),
            LineupPlayer(name = "White", jersey = "4", position = "RB", isStarter = true, formationPlace = 2),
            LineupPlayer(name = "Timber", jersey = "12", position = "LB", isStarter = true, formationPlace = 3),
            LineupPlayer(name = "Partey", jersey = "5", position = "CM", isStarter = true, formationPlace = 4),
            LineupPlayer(name = "Saliba", jersey = "2", position = "CD-R", isStarter = true, formationPlace = 5),
            LineupPlayer(name = "Gabriel", jersey = "6", position = "CD-L", isStarter = true, formationPlace = 6),
            LineupPlayer(name = "Odegaard", jersey = "8", position = "RM", isStarter = true, formationPlace = 7),
            LineupPlayer(name = "Rice", jersey = "41", position = "LM", isStarter = true, formationPlace = 8),
            LineupPlayer(name = "Havertz", jersey = "29", position = "F", isStarter = true, formationPlace = 9),
            LineupPlayer(name = "Saka", jersey = "7", position = "RF", isStarter = true, formationPlace = 10),
            LineupPlayer(name = "Martinelli", jersey = "11", position = "LF", isStarter = true, formationPlace = 11)
        )

        val rows433 = buildFootballFormationRows("4-3-3", starters433)
        assertEquals(4, rows433.size)
        assertEquals(listOf("LF", "F", "RF"), rows433[0].map { it.position })
        assertEquals(listOf("LM", "CM", "RM"), rows433[1].map { it.position })
        assertEquals(listOf("LB", "CD-L", "CD-R", "RB"), rows433[2].map { it.position })
        assertEquals(listOf("G"), rows433[3].map { it.position })

        // 4-2-3-1 using LW, AM, RW, CF (even when CF has a lower formationPlace than LW/RW)
        val starters4231 = listOf(
            LineupPlayer(name = "Keeper", jersey = "1", position = "GK", isStarter = true, formationPlace = 1),
            LineupPlayer(name = "RB", jersey = "2", position = "RB", isStarter = true, formationPlace = 2),
            LineupPlayer(name = "LB", jersey = "3", position = "LB", isStarter = true, formationPlace = 3),
            LineupPlayer(name = "DMR", jersey = "4", position = "DM-R", isStarter = true, formationPlace = 4),
            LineupPlayer(name = "CBR", jersey = "5", position = "CD-R", isStarter = true, formationPlace = 5),
            LineupPlayer(name = "CBL", jersey = "6", position = "CD-L", isStarter = true, formationPlace = 6),
            LineupPlayer(name = "RW", jersey = "7", position = "RW", isStarter = true, formationPlace = 10),
            LineupPlayer(name = "DML", jersey = "8", position = "DM-L", isStarter = true, formationPlace = 8),
            LineupPlayer(name = "Striker", jersey = "9", position = "CF", isStarter = true, formationPlace = 9),
            LineupPlayer(name = "Playmaker", jersey = "10", position = "AM", isStarter = true, formationPlace = 7),
            LineupPlayer(name = "LW", jersey = "11", position = "LW", isStarter = true, formationPlace = 11)
        )

        val rows4231 = buildFootballFormationRows("4-2-3-1", starters4231)
        assertEquals(5, rows4231.size)
        assertEquals(listOf("CF"), rows4231[0].map { it.position })
        assertEquals(listOf("LW", "AM", "RW"), rows4231[1].map { it.position })
        assertEquals(listOf("DM-L", "DM-R"), rows4231[2].map { it.position })
        assertEquals(listOf("LB", "CD-L", "CD-R", "RB"), rows4231[3].map { it.position })
        assertEquals(listOf("GK"), rows4231[4].map { it.position })
    }

    @Test
    fun espnFootballLineupComputesRatingsForLiveAndFinishedOnly() {
        val sampleRosterJson = """
            {
              "header": {
                "competitions": [{
                  "status": { "type": { "state": "post", "shortDetail": "FT" } },
                  "competitors": [
                    { "id": "359", "homeAway": "home", "score": "2" },
                    { "id": "363", "homeAway": "away", "score": "0" }
                  ]
                }]
              },
              "rosters": [{
                "homeAway": "home",
                "formation": "4-3-3",
                "team": { "id": "359", "displayName": "Arsenal" },
                "roster": [
                  {
                    "starter": true,
                    "jersey": "7",
                    "formationPlace": 10,
                    "position": { "abbreviation": "RW" },
                    "athlete": { "displayName": "Bukayo Saka" },
                    "stats": [
                      { "name": "totalGoals", "value": 2.0 },
                      { "name": "goalAssists", "value": 1.0 },
                      { "name": "shotsOnTarget", "value": 3.0 }
                    ]
                  },
                  {
                    "starter": true,
                    "jersey": "5",
                    "formationPlace": 4,
                    "position": { "abbreviation": "CM" },
                    "athlete": { "displayName": "Thomas Partey" },
                    "stats": [
                      { "name": "redCards", "value": 1.0 },
                      { "name": "foulsCommitted", "value": 3.0 }
                    ]
                  },
                  {
                    "starter": false,
                    "jersey": "19",
                    "subbedIn": false,
                    "position": { "abbreviation": "LW" },
                    "athlete": { "displayName": "Unused Sub" }
                  }
                ]
              }]
            }
        """.trimIndent()

        val finishedEvent = SportEvent(
            id = "espn_fb_rating",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            leagueSlug = "eng.1",
            title = "ARS vs CHE",
            startTimeUtc = Instant.parse("2026-12-07T15:00:00Z"),
            status = EventStatus.FINISHED,
            statusDetail = "FT",
            homeTeam = TeamInfo(id = "359", name = "Arsenal", shortName = "ARS", score = "2"),
            awayTeam = TeamInfo(id = "363", name = "Chelsea", shortName = "CHE", score = "0")
        )

        val finishedSummary = testEspnClient.parseMatchSummary(
            testJson.parseToJsonElement(sampleRosterJson).jsonObject,
            finishedEvent
        )
        val saka = finishedSummary.homeLineup!!.starters.first { it.name == "Bukayo Saka" }
        val partey = finishedSummary.homeLineup!!.starters.first { it.name == "Thomas Partey" }
        val unusedSub = finishedSummary.homeLineup!!.substitutes.first()

        assertNotNull(saka.rating)
        assertNotNull(partey.rating)
        assertTrue("Goal scorer rating should be in 8.0..9.9, was ${saka.rating}", saka.rating!! in 8.0..9.9)
        assertTrue("Red-carded player rating should be lower than scorer", partey.rating!! < saka.rating!!)
        assertNull("Unused sub should not receive a rating", unusedSub.rating)

        // Upcoming match should NOT assign ratings
        val upcomingJson = sampleRosterJson.replace("\"state\": \"post\"", "\"state\": \"pre\"")
        val upcomingSummary = testEspnClient.parseMatchSummary(
            testJson.parseToJsonElement(upcomingJson).jsonObject,
            finishedEvent.copy(status = EventStatus.UPCOMING, statusDetail = "Scheduled")
        )
        assertNull(upcomingSummary.homeLineup!!.starters.first().rating)
    }

    @Test
    fun parsesSubstitutionsAndHeadToHeadLastFive() {
        val sampleJson = """
            {
              "header": {
                "competitions": [{
                  "status": { "type": { "state": "in", "name": "STATUS_IN_PROGRESS", "shortDetail": "72'" } },
                  "competitors": [
                    { "id": "359", "homeAway": "home", "score": "2" },
                    { "id": "364", "homeAway": "away", "score": "1" }
                  ]
                }]
              },
              "keyEvents": [
                {
                  "type": { "text": "Substitution" },
                  "clock": { "displayValue": "68'" },
                  "team": { "id": "359" },
                  "participants": [
                    { "athlete": { "shortName": "L. Trossard" } },
                    { "athlete": { "shortName": "G. Martinelli" } }
                  ]
                },
                {
                  "type": { "text": "Substitution" },
                  "clock": { "displayValue": "71'" },
                  "team": { "id": "364" },
                  "text": "Substitution, Liverpool. Cody Gakpo replaces Luis Diaz."
                }
              ],
              "headToHeadGames": [
                {
                  "team": { "id": "359", "displayName": "Arsenal", "shortDisplayName": "Arsenal" },
                  "events": [
                    {
                      "id": "999999",
                      "atVs": "vs",
                      "gameDate": "2024-10-27T16:30:00Z",
                      "homeTeamId": "359",
                      "awayTeamId": "364",
                      "homeTeamScore": "2",
                      "awayTeamScore": "2",
                      "leagueName": "English Premier League",
                      "opponent": { "id": "364", "displayName": "Liverpool", "shortDisplayName": "Liverpool" }
                    },
                    {
                      "id": "999998",
                      "atVs": "@",
                      "gameDate": "2024-02-04T16:30:00Z",
                      "homeTeamId": "364",
                      "awayTeamId": "359",
                      "homeTeamScore": "1",
                      "awayTeamScore": "3",
                      "leagueName": "English Premier League",
                      "opponent": { "id": "364", "displayName": "Liverpool", "shortDisplayName": "Liverpool" }
                    },
                    {
                      "id": "current_match_id",
                      "atVs": "vs",
                      "gameDate": "2026-12-09T15:00:00Z",
                      "homeTeamId": "359",
                      "awayTeamId": "364",
                      "homeTeamScore": "2",
                      "awayTeamScore": "1",
                      "leagueName": "English Premier League",
                      "opponent": { "id": "364", "displayName": "Liverpool", "shortDisplayName": "Liverpool" }
                    }
                  ]
                },
                {
                  "team": { "id": "364", "displayName": "Liverpool", "shortDisplayName": "Liverpool" },
                  "events": [
                    {
                      "id": "999999",
                      "atVs": "@",
                      "gameDate": "2024-10-27T16:30:00Z",
                      "homeTeamId": "359",
                      "awayTeamId": "364",
                      "homeTeamScore": "2",
                      "awayTeamScore": "2",
                      "leagueName": "English Premier League",
                      "opponent": { "id": "359", "displayName": "Arsenal", "shortDisplayName": "Arsenal" }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val liveEvent = SportEvent(
            id = "espn_fb_h2h",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            leagueSlug = "eng.1",
            providerEventId = "current_match_id",
            title = "ARS vs LIV",
            startTimeUtc = Instant.parse("2026-12-09T15:00:00Z"),
            status = EventStatus.LIVE,
            statusDetail = "72'",
            homeTeam = TeamInfo(id = "359", name = "Arsenal", shortName = "Arsenal", score = "2"),
            awayTeam = TeamInfo(id = "364", name = "Liverpool", shortName = "Liverpool", score = "1")
        )

        val summary = testEspnClient.parseMatchSummary(
            testJson.parseToJsonElement(sampleJson).jsonObject,
            liveEvent
        )

        // Substitutions parsed cleanly with both incoming and outgoing player names
        assertEquals(2, summary.timeline.size)
        assertEquals(MatchEventType.SUBSTITUTION, summary.timeline[0].type)
        assertEquals("L. Trossard", summary.timeline[0].playerName)
        assertEquals("G. Martinelli", summary.timeline[0].secondaryPlayerName)
        assertTrue(summary.timeline[0].isHome)

        assertEquals(MatchEventType.SUBSTITUTION, summary.timeline[1].type)
        assertEquals("Cody Gakpo", summary.timeline[1].playerName)
        assertEquals("Luis Diaz", summary.timeline[1].secondaryPlayerName)
        assertFalse(summary.timeline[1].isHome)

        // Head-to-Head deduplicates across both team blocks, excludes current match, sorts newest first
        assertEquals(2, summary.headToHead.size)
        assertEquals("999999", summary.headToHead[0].id)
        assertEquals("Arsenal", summary.headToHead[0].homeTeamShortName)
        assertEquals("Liverpool", summary.headToHead[0].awayTeamShortName)
        assertEquals("2", summary.headToHead[0].homeScore)
        assertEquals("2", summary.headToHead[0].awayScore)

        assertEquals("999998", summary.headToHead[1].id)
        assertEquals("Liverpool", summary.headToHead[1].homeTeamShortName)
        assertEquals("Arsenal", summary.headToHead[1].awayTeamShortName)
        assertEquals("1", summary.headToHead[1].homeScore)
        assertEquals("3", summary.headToHead[1].awayScore)
    }

    @Test
    fun parseMatchSummaryExtractsHeadToHeadWithoutOpponentAndFromCompetitorsFormat() {
        val sampleJson = """
            {
              "header": {
                "competitions": [
                  {
                    "status": { "type": { "state": "pre" } },
                    "competitors": [
                      { "homeAway": "home", "id": "86", "team": { "id": "86", "displayName": "Real Madrid", "shortDisplayName": "Real Madrid" } },
                      { "homeAway": "away", "id": "83", "team": { "id": "83", "displayName": "Barcelona", "shortDisplayName": "Barcelona" } }
                    ]
                  }
                ]
              },
              "headToHeadGames": [
                {
                  "team": { "id": "86", "displayName": "Real Madrid", "shortDisplayName": "Real Madrid" },
                  "events": [
                    {
                      "id": "h2h_no_opp_1",
                      "atVs": "vs",
                      "gameDate": "2025-10-26T19:00:00Z",
                      "homeTeamId": "86",
                      "awayTeamId": "83",
                      "score": "2 - 1 (FT)",
                      "leagueName": "Spanish LALIGA"
                    },
                    {
                      "id": "h2h_no_opp_2",
                      "atVs": "@",
                      "gameDate": "2025-05-11T14:15:00Z",
                      "homeTeamId": "83",
                      "awayTeamId": "86",
                      "homeTeamScore": "4",
                      "awayTeamScore": "3",
                      "leagueName": "Spanish LALIGA"
                    }
                  ]
                },
                {
                  "id": "h2h_comp_format_3",
                  "date": "2025-01-12T19:00:00Z",
                  "league": { "name": "Supercopa de España" },
                  "competitions": [
                    {
                      "competitors": [
                        { "homeAway": "home", "id": "86", "score": "2", "team": { "id": "86", "displayName": "Real Madrid", "shortDisplayName": "Real Madrid" } },
                        { "homeAway": "away", "id": "83", "score": "5", "team": { "id": "83", "displayName": "Barcelona", "shortDisplayName": "Barcelona" } }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val upcomingEvent = SportEvent(
            id = "espn_fb_clasico",
            sportType = SportType.FOOTBALL,
            competitionName = "La Liga",
            leagueSlug = "esp.1",
            providerEventId = "current_clasico",
            title = "RMA vs BAR",
            startTimeUtc = Instant.parse("2026-12-12T20:00:00Z"),
            status = EventStatus.UPCOMING,
            statusDetail = "",
            homeTeam = TeamInfo(id = "86", name = "Real Madrid", shortName = "Real Madrid"),
            awayTeam = TeamInfo(id = "83", name = "Barcelona", shortName = "Barcelona")
        )

        val summary = testEspnClient.parseMatchSummary(
            testJson.parseToJsonElement(sampleJson).jsonObject,
            upcomingEvent
        )

        assertEquals(3, summary.headToHead.size)
        assertEquals("h2h_no_opp_1", summary.headToHead[0].id)
        assertEquals("Real Madrid", summary.headToHead[0].homeTeamShortName)
        assertEquals("Barcelona", summary.headToHead[0].awayTeamShortName)
        assertEquals("2", summary.headToHead[0].homeScore)
        assertEquals("1", summary.headToHead[0].awayScore)

        assertEquals("h2h_no_opp_2", summary.headToHead[1].id)
        assertEquals("Barcelona", summary.headToHead[1].homeTeamShortName)
        assertEquals("Real Madrid", summary.headToHead[1].awayTeamShortName)
        assertEquals("4", summary.headToHead[1].homeScore)
        assertEquals("3", summary.headToHead[1].awayScore)

        assertEquals("h2h_comp_format_3", summary.headToHead[2].id)
        assertEquals("Real Madrid", summary.headToHead[2].homeTeamShortName)
        assertEquals("Barcelona", summary.headToHead[2].awayTeamShortName)
        assertEquals("2", summary.headToHead[2].homeScore)
        assertEquals("5", summary.headToHead[2].awayScore)
    }

    @Test
    fun parsesLiveSoccerTvScheduleAndMatchPageChannels() {
        val scheduleHtml = """
            <table class="schedules">
              <tr class="matchrow">
                <td class="timecol">20:00</td>
                <td class="matchcol">
                  <a href="/match/5123456/manchester-city-vs-real-madrid/" title="Manchester City vs Real Madrid">Manchester City vs Real Madrid</a>
                </td>
                <td class="channels">
                  <a href="/channels/tnt-sports-1/">TNT Sports 1</a>
                  <a href="/channels/bein-sports-1-hd/">beIN Sports 1 HD</a>
                </td>
              </tr>
              <tr class="matchrow">
                <td class="timecol">17:30</td>
                <td class="matchcol">
                  <a href="/match/5123499/paris-saint-germain-vs-internazionale/">PSG vs Inter</a>
                </td>
                <td class="channels">
                  <span class="b_channel">Canal+ Foot, Sky Sport Uno</span>
                </td>
              </tr>
            </table>
        """.trimIndent()

        val fixtures = LiveSoccerTvClient.parseScheduleHtml(scheduleHtml)
        assertEquals(2, fixtures.size)
        assertEquals("https://www.livesoccertv.com/match/5123456/manchester-city-vs-real-madrid/", fixtures[0].matchUrl)
        assertEquals("Manchester City", fixtures[0].homeName)
        assertEquals("Real Madrid", fixtures[0].awayName)
        assertTrue("TNT Sports 1" in fixtures[0].inlineChannels)
        assertTrue("beIN Sports 1 HD" in fixtures[0].inlineChannels)

        val matchPageHtml = """
            <table id="wc_table">
              <tr><td>United Kingdom</td><td><a href="/channels/sky-sports-premier-league/">Sky Sports Premier League</a>, <a href="/channels/bbc-radio-5/">BBC Radio 5 Live</a></td></tr>
              <tr><td>International</td><td><a href="/channels/bein-sports-1/">beIN Sports 1</a>, <a href="/channels/supersport-premier-league/">SuperSport Premier League</a>, <a href="/channels/bet365/">Bet365</a></td></tr>
            </table>
        """.trimIndent()
        val matchChannels = LiveSoccerTvClient.parseMatchPageChannelsHtml(matchPageHtml)
        assertTrue("Sky Sports Premier League" in matchChannels)
        assertTrue("beIN Sports 1" in matchChannels)
        assertTrue("SuperSport Premier League" in matchChannels)
        assertFalse("Radio channels must be excluded", matchChannels.any { it.contains("Radio", ignoreCase = true) })
        assertFalse("Betting sites must be excluded", matchChannels.any { it.contains("Bet365", ignoreCase = true) })

        val espnEvent = SportEvent(
            id = "espn_ucl_1",
            sportType = SportType.FOOTBALL,
            competitionName = "UEFA Champions League",
            title = "Man City vs Real Madrid",
            startTimeUtc = Instant.parse("2026-12-09T20:00:00Z"),
            status = EventStatus.UPCOMING,
            statusDetail = "20:00",
            homeTeam = TeamInfo(id = "382", name = "Man City", shortName = "MCI"),
            awayTeam = TeamInfo(id = "86", name = "Real Madrid CF", shortName = "RMA")
        )
        val matchedFixture = LiveSoccerTvClient.findBestFixtureMatch(espnEvent, fixtures)
        assertNotNull(matchedFixture)
        assertEquals(fixtures[0].matchUrl, matchedFixture!!.matchUrl)
    }

    @Test
    fun matchesLiveSoccerTvBroadcastersAgainstUserM3uPlaylistAccurately() {
        val playlist = listOf(
            ChannelEntity(
                id = "ch_bein1",
                playlistId = "p1",
                name = "AR: beIN Sports 1 FHD",
                streamUrl = "https://example.com/bein1.m3u8",
                logoUrl = null,
                groupTitle = "Sports",
                tvgId = null,
                tvgName = null,
                sortOrder = 0
            ),
            ChannelEntity(
                id = "ch_bein2",
                playlistId = "p1",
                name = "AR: beIN Sports 2 FHD",
                streamUrl = "https://example.com/bein2.m3u8",
                logoUrl = null,
                groupTitle = "Sports",
                tvgId = null,
                tvgName = null,
                sortOrder = 1
            ),
            ChannelEntity(
                id = "ch_sky_pl",
                playlistId = "p1",
                name = "UK: Sky Sports Premier League [1080p]",
                streamUrl = "https://example.com/skypl.m3u8",
                logoUrl = null,
                groupTitle = "Sports",
                tvgId = null,
                tvgName = null,
                sortOrder = 2
            ),
            ChannelEntity(
                id = "ch_bt1",
                playlistId = "p1",
                name = "BT Sport 1 HD",
                streamUrl = "https://example.com/bt1.m3u8",
                logoUrl = null,
                groupTitle = "Sports",
                tvgId = null,
                tvgName = null,
                sortOrder = 3
            ),
            ChannelEntity(
                id = "ch_unrelated",
                playlistId = "p1",
                name = "Sky Sports News",
                streamUrl = "https://example.com/skynews.m3u8",
                logoUrl = null,
                groupTitle = "News",
                tvgId = null,
                tvgName = null,
                sortOrder = 4
            )
        )

        val upcomingEvent = SportEvent(
            id = "ev_today_1",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "Arsenal vs Chelsea",
            startTimeUtc = Instant.parse("2026-12-09T19:00:00Z"),
            status = EventStatus.UPCOMING,
            statusDetail = "19:00",
            homeTeam = TeamInfo(id = "1", name = "Arsenal", shortName = "ARS"),
            awayTeam = TeamInfo(id = "2", name = "Chelsea", shortName = "CHE")
        )

        val liveSoccerTvCoverage = mapOf(
            "ev_today_1" to listOf("beIN Sports 1 HD", "Sky Sports Premier League", "TNT Sports 1")
        )

        val matched = ChannelMatcher.matchAllEvents(
            events = listOf(upcomingEvent),
            allChannels = playlist,
            extraBroadcastChannelsByEventId = liveSoccerTvCoverage
        )["ev_today_1"].orEmpty()

        val matchedIds = matched.map { it.id }.toSet()
        assertTrue("Should match beIN Sports 1 FHD", "ch_bein1" in matchedIds)
        assertTrue("Should match Sky Sports Premier League", "ch_sky_pl" in matchedIds)
        assertTrue("Should alias TNT Sports 1 -> BT Sport 1 HD", "ch_bt1" in matchedIds)
        assertFalse("Must NOT match wrong numbered channel beIN Sports 2", "ch_bein2" in matchedIds)
        assertFalse("Must NOT match Sky Sports News", "ch_unrelated" in matchedIds)

        // Finished games must remain unlinked from TV
        val finishedMatched = ChannelMatcher.matchAllEvents(
            events = listOf(upcomingEvent.copy(status = EventStatus.FINISHED)),
            allChannels = playlist,
            extraBroadcastChannelsByEventId = liveSoccerTvCoverage
        )
        assertTrue(finishedMatched.isEmpty())
    }

    @Test
    fun channelMatcherUsesAiAliasesForMessyChannelNamesWithNumberGuards() {
        val messyPlaylist = listOf(
            ChannelEntity(
                id = "ch_bn_max_1",
                playlistId = "p1",
                name = "AR | BN MAX 1 [FHD]",
                streamUrl = "https://example.com/bnmax1.m3u8",
                logoUrl = null,
                groupTitle = "ARABIC SPORTS",
                tvgId = null,
                tvgName = null,
                sortOrder = 0
            ),
            ChannelEntity(
                id = "ch_bn_max_2",
                playlistId = "p1",
                name = "AR | BN MAX 2 [FHD]",
                streamUrl = "https://example.com/bnmax2.m3u8",
                logoUrl = null,
                groupTitle = "ARABIC SPORTS",
                tvgId = null,
                tvgName = null,
                sortOrder = 1
            ),
            ChannelEntity(
                id = "ch_m_ldc_2",
                playlistId = "p1",
                name = "ES: M+ LdC 2 VIP",
                streamUrl = "https://example.com/mldc2.m3u8",
                logoUrl = null,
                groupTitle = "SPAIN",
                tvgId = null,
                tvgName = null,
                sortOrder = 2
            ),
            ChannelEntity(
                id = "ch_sky_sp_pl",
                playlistId = "p1",
                name = "UK: SKY SP PL VIP",
                streamUrl = "https://example.com/skysppl.m3u8",
                logoUrl = null,
                groupTitle = "UK",
                tvgId = null,
                tvgName = null,
                sortOrder = 3
            ),
            ChannelEntity(
                id = "ch_movies",
                playlistId = "p1",
                name = "AR | Cinema VIP",
                streamUrl = "https://example.com/cinema.m3u8",
                logoUrl = null,
                groupTitle = "Movies",
                tvgId = null,
                tvgName = null,
                sortOrder = 4
            )
        )

        val aiAliases = mapOf(
            ChannelMatcher.normalizeChannelName("AR | BN MAX 1 [FHD]") to listOf("bein sports 1"),
            ChannelMatcher.normalizeChannelName("AR | BN MAX 2 [FHD]") to listOf("bein sports 2"),
            ChannelMatcher.normalizeChannelName("ES: M+ LdC 2 VIP") to listOf("movistar liga de campeones 2"),
            ChannelMatcher.normalizeChannelName("UK: SKY SP PL VIP") to listOf("sky sports premier league")
        )

        val event = SportEvent(
            id = "ev_ai_1",
            sportType = SportType.FOOTBALL,
            competitionName = "UEFA Champions League",
            title = "Arsenal vs Real Madrid",
            startTimeUtc = Instant.parse("2026-12-09T20:00:00Z"),
            status = EventStatus.LIVE,
            statusDetail = "55'",
            homeTeam = TeamInfo(id = "1", name = "Arsenal", shortName = "ARS"),
            awayTeam = TeamInfo(id = "2", name = "Real Madrid", shortName = "RMA")
        )

        val coverage = mapOf(
            "ev_ai_1" to listOf("beIN Sports 1", "Sky Sports Premier League")
        )

        val matched = ChannelMatcher.matchAllEvents(
            events = listOf(event),
            allChannels = messyPlaylist,
            extraBroadcastChannelsByEventId = coverage,
            aiChannelAliasesByNormName = aiAliases
        )["ev_ai_1"].orEmpty()

        val matchedIds = matched.map { it.id }.toSet()
        assertTrue("AI alias should map AR | BN MAX 1 to beIN Sports 1", "ch_bn_max_1" in matchedIds)
        assertTrue("AI alias should map UK: SKY SP PL VIP to Sky Sports Premier League", "ch_sky_sp_pl" in matchedIds)
        assertFalse("Number guard must keep AR | BN MAX 2 from matching beIN Sports 1", "ch_bn_max_2" in matchedIds)
        assertFalse("Unrelated Movistar channel must not match", "ch_m_ldc_2" in matchedIds)
        assertFalse("Movies channel must not match", "ch_movies" in matchedIds)

        assertTrue(
            "Exact alias names should be skipped by AI candidate pre-filter",
            ChannelMatcher.hasKnownDirectAlias(ChannelMatcher.normalizeChannelName("beIN Sports 1 HD"))
        )
        assertFalse(
            "Abbreviated messy channel names should remain candidates for AI mapping",
            ChannelMatcher.hasKnownDirectAlias(ChannelMatcher.normalizeChannelName("AR | BN MAX 1 [FHD]"))
        )
    }

    @Test
    fun leagueDirectoryContainsExactOfficialCompetitionsWithoutDuplicates() {
        val directory = testEspnClient.getSoccerLeagueDirectory()
        assertEquals("Directory should contain exact 46 ESPN-supported official competitions", 46, directory.size)
        // Unique slugs only
        assertEquals(directory.size, directory.map { it.slug }.distinct().size)
        // England's 6 competitions lead the country directory
        val englandComps = directory.filter { it.countrySection == "England" }
        assertEquals(6, englandComps.size)
        assertEquals("eng.1", directory.first().slug)
        // All 10 International Competitions present in their dedicated section
        val international = directory.filter { it.countrySection == "International Competitions" }
        assertEquals(10, international.size)
        assertTrue(international.any { it.slug == "uefa.champions" })
        assertTrue(international.any { it.slug == "caf.nations" })
        assertTrue(international.any { it.slug == "afc.champions" })
    }

    @Test
    fun appPreferencesDefaultSettingsAndThemeModes() {
        val defaults = com.example.data.preferences.AppPreferences()
        assertEquals(com.example.data.preferences.ThemeMode.LIGHT, defaults.themeMode)
        assertTrue(defaults.notificationsEnabled)
        assertTrue(defaults.soundEnabled)
        assertEquals(
            setOf("Dark", "Light", "System"),
            com.example.data.preferences.ThemeMode.entries.map { it.label }.toSet()
        )
    }

    @Test
    fun aiPredictionEvaluatorGradesEveryCategoryIndependently() {
        val base = com.example.data.predictions.MatchPrediction(
            id = "2026-12-10_evt1",
            predictionDateEat = "2026-12-10",
            eventId = "evt1",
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
            kickoffUtc = Instant.parse("2026-12-10T18:00:00Z"),
            generatedAtUtc = Instant.parse("2026-12-10T06:00:00Z"),
            predictedWinner = com.example.data.predictions.PredictedWinner.AWAY,
            predictedHomeGoals = 1,
            predictedAwayGoals = 2,
            homeWinProb = 28,
            drawProb = 24,
            awayWinProb = 48,
            bttsYesProb = 64,
            bttsNoProb = 36,
            over15Prob = 78,
            under15Prob = 22,
            over25Prob = 58,
            under25Prob = 42,
            over35Prob = 31,
            under35Prob = 69,
            confidencePercent = 72,
            homeForm = emptyList(),
            awayForm = emptyList(),
            headToHead = emptyList(),
            analysisText = "Arsenal carry stronger attacking form.",
            priorityScore = 0,
            actualStatus = EventStatus.UPCOMING,
            actualStatusDetail = "",
            actualHomeScore = null,
            actualAwayScore = null,
            resultUpdatedAtUtc = null
        )

        // Before match finishes, EVERY category must be PENDING
        val pendingEval = com.example.data.predictions.AiPredictionEvaluator.evaluate(base)
        assertTrue(pendingEval.allCategories.all {
            it.outcome == com.example.data.predictions.PredictionCategoryOutcome.PENDING
        })

        // Actual score 1-3: Away won (CORRECT), Exact 1-2 (INCORRECT), BTTS Yes (CORRECT),
        // Over 1.5 Yes (CORRECT), Over 2.5 Yes (CORRECT), Over 3.5 picked No/Under (INCORRECT since 4 goals),
        // Under 2.5 picked Over (CORRECT), Under 3.5 picked Under (INCORRECT since 4 goals).
        val finished = base.copy(
            actualStatus = EventStatus.FINISHED,
            actualStatusDetail = "FT",
            actualHomeScore = 1,
            actualAwayScore = 3
        )
        val graded = com.example.data.predictions.AiPredictionEvaluator.evaluate(finished)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.CORRECT, graded.matchWinner.outcome)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.INCORRECT, graded.exactScore.outcome)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.CORRECT, graded.btts.outcome)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.CORRECT, graded.over15.outcome)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.CORRECT, graded.over25.outcome)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.INCORRECT, graded.over35.outcome)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.CORRECT, graded.under25.outcome)
        assertEquals(com.example.data.predictions.PredictionCategoryOutcome.INCORRECT, graded.under35.outcome)
        assertEquals(5, graded.correctCount)
        assertEquals(8, graded.gradedCount)
    }

    @Test
    fun aiPredictionProbabilityNormalizationSumsToOneHundred() {
        val (h, d, a) = com.example.data.predictions.AiPredictionRepository.normalizeTriple(45, 30, 35)
        assertEquals(100, h + d + a)
        assertTrue(h > a && a > d)
    }

    @Test
    fun elcheVsSevillaMatcherAccuracyAndCompetitionFallback() {
        fun ch(id: String, name: String) = ChannelEntity(
            id = id,
            playlistId = "p_live",
            name = name,
            streamUrl = "https://example.com/$id.m3u8",
            logoUrl = null,
            groupTitle = "Sports",
            tvgId = null,
            tvgName = null,
            sortOrder = 0
        )

        val playlist = listOf(
            ch("bein_en_1", "beIN Sports English 1 (576p)"),
            ch("bein_en_2", "beIN Sports English 2 (576p)"),
            ch("bein_en_3", "beIN Sports English 3 (576p)"),
            ch("bein_turk_1", "beIN Sports 1 Turk (1080p)"),
            ch("belarus5", "Belarus-5 (1080p) [Not 24/7]"),
            ch("belarus5_int", "Belarus-5 Internet (1080p) [Not 24/7]"),
            ch("digi3", "Digi Sport 3 HD (1080i)"),
            ch("prima3", "Prima Sport 3 (576p)"),
            ch("max4", "Max Sport 4"),
            ch("spiler2", "Spiler 2"),
            ch("espn2_co", "ESPN 2 Latin America Colombia (1080p)"),
            ch("espn2_us", "ESPN 2 HD (720p)"),
            ch("megogo_sport", "MEGOGO Sport")
        )

        val elcheSevilla = SportEvent(
            id = "laliga_elche_sevilla",
            sportType = SportType.FOOTBALL,
            competitionName = "La Liga",
            leagueSlug = "esp.1",
            title = "Elche vs Sevilla",
            startTimeUtc = Instant.parse("2026-12-11T20:00:00Z"),
            status = EventStatus.LIVE,
            statusDetail = "34'",
            broadcastChannels = listOf("ESPN+", "ESPN Deportes")
        )

        // 1) With full LiveSoccerTV international broadcasts: all 8 true channels match, 0 false positives
        val liveSoccerTvList = listOf(
            "beIN Sports HD 1", "beIN Sports English", "Belarus 5",
            "Digi Sport 3 Romania", "Prima Sport 3", "MAX Sport 4",
            "Spíler2", "ESPN2 Colombia", "Megogo", "MEGOGO Football 1"
        )
        val matched = ChannelMatcher.findMatchingChannels(
            event = elcheSevilla,
            allChannels = playlist,
            extraBroadcastChannels = liveSoccerTvList,
            enableCompetitionFallback = true
        ).map { it.id }.toSet()

        assertEquals(
            setOf("bein_en_1", "belarus5", "belarus5_int", "digi3", "prima3", "max4", "spiler2", "espn2_co"),
            matched
        )
        assertFalse("beIN Sports English 2 must not false-match unnumbered beIN Sports English", "bein_en_2" in matched)
        assertFalse("beIN Sports English 3 must not false-match unnumbered beIN Sports English", "bein_en_3" in matched)
        assertFalse("beIN Sports 1 Turk must not false-match MENA beIN Sports HD 1", "bein_turk_1" in matched)
        assertFalse("US ESPN 2 HD must not false-match ESPN2 Colombia", "espn2_us" in matched)
        assertFalse("MEGOGO Sport must not false-match generic Megogo app", "megogo_sport" in matched)

        // 2) When LiveSoccerTV is blocked/empty and ESPN only has ESPN+/ESPN Deportes:
        //    enableCompetitionFallback = true still finds real La Liga broadcasters from user's M3U
        val fallbackMatched = ChannelMatcher.findMatchingChannels(
            event = elcheSevilla,
            allChannels = playlist,
            extraBroadcastChannels = emptyList(),
            enableCompetitionFallback = true
        ).map { it.id }.toSet()

        assertTrue("Fallback must return real La Liga channels from playlist", fallbackMatched.isNotEmpty())
        assertTrue("Fallback should include beIN Sports English 1", "bein_en_1" in fallbackMatched)
        assertFalse("Fallback must still block beIN Sports 1 Turk for La Liga", "bein_turk_1" in fallbackMatched)

        // 3) Cloudflare challenge detection + #intl table extraction
        assertTrue(LiveSoccerTvClient.looksLikeCloudflareChallenge("<html><title>Just a moment...</title><body>Checking your browser before accessing</body></html>"))
        assertFalse(LiveSoccerTvClient.looksLikeCloudflareChallenge("<html><title>Elche vs Sevilla</title><body><table id=\"intl\"><tr><td>Romania</td><td><span>Digi Sport 3 Romania</span>, <span>Prima Sport 3</span></td></tr></table></body></html>"))

        val intlParsed = LiveSoccerTvClient.parseMatchPageChannelsHtml(
            """
            <table id="intl">
              <tr><td>Romania</td><td><span>Digi Sport 3 Romania</span>, <span>Prima Sport 3</span></td></tr>
              <tr><td>Bulgaria</td><td><a>MAX Sport 4</a></td></tr>
            </table>
            """.trimIndent()
        )
        assertTrue("Digi Sport 3 Romania" in intlParsed)
        assertTrue("Prima Sport 3" in intlParsed)
        assertTrue("MAX Sport 4" in intlParsed)
    }

    @Test
    fun behindLiveWindowErrorMapsToLiveReconnectAndIsDetected() {
        val wrappedBehindLive = IllegalStateException(
            "Source wrapper",
            androidx.media3.exoplayer.source.BehindLiveWindowException()
        )
        assertTrue(
            com.example.player.PlaybackErrorMapper.isBehindLiveWindow(
                errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                cause = wrappedBehindLive
            )
        )
        assertTrue(
            com.example.player.PlaybackErrorMapper.isBehindLiveWindow(
                errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
                cause = null
            )
        )
        assertFalse(
            com.example.player.PlaybackErrorMapper.isBehindLiveWindow(
                errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                cause = IllegalStateException("Generic IO error")
            )
        )

        val mappedByCause = com.example.player.PlaybackErrorMapper.mapError(
            errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            errorCodeName = "ERROR_CODE_BEHIND_LIVE_WINDOW",
            cause = androidx.media3.exoplayer.source.BehindLiveWindowException()
        )
        assertEquals(com.example.player.PlaybackErrorKind.CONNECTION, mappedByCause.kind)
        assertEquals("Reconnecting to Live", mappedByCause.headline)

        val mappedByCode = com.example.player.PlaybackErrorMapper.mapError(
            errorCode = androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
            errorCodeName = "ERROR_CODE_BEHIND_LIVE_WINDOW",
            cause = null
        )
        assertEquals(com.example.player.PlaybackErrorKind.CONNECTION, mappedByCode.kind)
        assertEquals("Reconnecting to Live", mappedByCode.headline)
    }

    @Test
    fun precomputedCoverageParsesPrunesMatchesFallbackAndPreservesOnCloudflareBlock() {
        val nowMs = Instant.parse("2026-12-12T18:00:00Z").toEpochMilli()
        val jsonPayload = """
            {
              "schemaVersion": 1,
              "generatedAtUtc": "2026-12-12T17:30:00Z",
              "playlistContentSha256": "abc123sha",
              "channelCount": 3,
              "lastRunCloudflareBlocked": false,
              "matches": {
                "football_1001": {
                  "eventId": "football_1001",
                  "homeTeam": "Atlético Madrid",
                  "awayTeam": "Sevilla",
                  "homeNorm": "atletico madrid",
                  "awayNorm": "sevilla",
                  "matchDateUtc": "2026-12-12",
                  "startTimeUtc": "2026-12-12T20:00:00Z",
                  "status": "UPCOMING",
                  "competitionSlug": "esp.1",
                  "liveSoccerTvUrl": "https://www.livesoccertv.com/match/1001/atletico-vs-sevilla/",
                  "broadcastChannels": ["beIN Sports 1", "Movistar LaLiga"],
                  "matchedChannelIds": ["ch_bein_1", "ch_deleted_999"],
                  "matchedChannelRefs": [
                    { "id": "ch_bein_1", "name": "beIN Sports 1 FHD" },
                    { "id": "ch_deleted_999", "name": "Deleted Channel" }
                  ],
                  "coverageSource": "LIVESOCCERTV",
                  "updatedAtUtc": "2026-12-12T17:30:00Z",
                  "expiresAtUtc": "2026-12-13T02:00:00Z"
                },
                "football_finished": {
                  "eventId": "football_finished",
                  "homeTeam": "Chelsea",
                  "awayTeam": "Fulham",
                  "startTimeUtc": "2026-12-12T12:00:00Z",
                  "status": "FINISHED",
                  "broadcastChannels": ["Sky Sports Main Event"],
                  "matchedChannelIds": ["ch_sky_1"],
                  "coverageSource": "LIVESOCCERTV",
                  "expiresAtUtc": "2026-12-12T19:00:00Z"
                },
                "football_expired": {
                  "eventId": "football_expired",
                  "homeTeam": "Roma",
                  "awayTeam": "Lazio",
                  "startTimeUtc": "2026-12-11T19:00:00Z",
                  "status": "UPCOMING",
                  "broadcastChannels": ["DAZN 1"],
                  "matchedChannelIds": ["ch_dazn_1"],
                  "coverageSource": "LIVESOCCERTV",
                  "expiresAtUtc": "2026-12-12T01:00:00Z"
                }
              }
            }
        """.trimIndent()

        val parsed = com.example.data.sports.PrecomputedCoverageRepository.parseDatabase(jsonPayload, nowMs)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.matchesByEventId.size)
        assertTrue("football_1001" in parsed.matchesByEventId)
        assertFalse("Finished match must be pruned", "football_finished" in parsed.matchesByEventId)
        assertFalse("Expired match must be pruned", "football_expired" in parsed.matchesByEventId)

        // Rescheduled match (+24h) or shifted provider ID resolves via normalized team pair fallback
        val rescheduledEvent = SportEvent(
            id = "football_moved_id_999",
            sportType = SportType.FOOTBALL,
            competitionName = "La Liga",
            leagueSlug = "esp.1",
            title = "Atletico Madrid vs Sevilla",
            startTimeUtc = Instant.parse("2026-12-13T18:00:00Z"),
            status = EventStatus.UPCOMING,
            statusDetail = "",
            homeTeam = TeamInfo(id = "1068", name = "Atletico Madrid", shortName = "ATM"),
            awayTeam = TeamInfo(id = "243", name = "Sevilla", shortName = "SEV")
        )
        val foundFallback = com.example.data.sports.PrecomputedCoverageRepository.findMatchCoverage(
            event = rescheduledEvent,
            state = parsed,
            nowEpochMs = nowMs
        )
        assertNotNull("Should resolve rescheduled match via normalized team names", foundFallback)
        assertEquals("football_1001", foundFallback!!.eventId)

        // Cloudflare-blocked incoming snapshot must preserve valid prior LiveSoccerTV coverage
        val cfBlockedIncomingJson = """
            {
              "schemaVersion": 1,
              "generatedAtUtc": "2026-12-12T18:00:00Z",
              "playlistContentSha256": "abc123sha",
              "channelCount": 3,
              "lastRunCloudflareBlocked": true,
              "matches": {}
            }
        """.trimIndent()
        val blockedState = com.example.data.sports.PrecomputedCoverageRepository.parseDatabase(cfBlockedIncomingJson, nowMs)!!
        val mergedAfterCf = com.example.data.sports.PrecomputedCoverageRepository.mergeWithExisting(
            current = parsed,
            incoming = blockedState,
            nowEpochMs = nowMs
        )
        assertTrue("Cloudflare block must never erase valid coverage", "football_1001" in mergedAfterCf.matchesByEventId)

        // ChannelMatcher fast-path with matching SHA verifies channels exist in user's Room playlist
        val playlist = listOf(
            ChannelEntity(
                id = "ch_bein_1",
                playlistId = "p1",
                name = "beIN Sports 1 FHD",
                streamUrl = "https://example.com/bein1.m3u8",
                logoUrl = null,
                groupTitle = "Sports",
                tvgId = null,
                tvgName = null,
                sortOrder = 0
            ),
            ChannelEntity(
                id = "ch_movistar",
                playlistId = "p1",
                name = "Movistar LaLiga HD",
                streamUrl = "https://example.com/movistar.m3u8",
                logoUrl = null,
                groupTitle = "Sports",
                tvgId = null,
                tvgName = null,
                sortOrder = 1
            )
        )

        val matchingShaResolutions = com.example.data.sports.PrecomputedCoverageRepository.buildResolutionsForEvents(
            events = listOf(rescheduledEvent),
            state = mergedAfterCf,
            activePlaylistSha256 = "abc123sha",
            nowEpochMs = nowMs
        )
        assertTrue(matchingShaResolutions[rescheduledEvent.id]?.trustMatchedIds == true)

        val fastMatched = ChannelMatcher.matchAllEvents(
            events = listOf(rescheduledEvent),
            allChannels = playlist,
            precomputedCoverageByEventId = matchingShaResolutions
        )[rescheduledEvent.id].orEmpty()
        assertEquals("Only existing playlist channel IDs should be returned", listOf("ch_bein_1"), fastMatched.map { it.id })

        // Custom / mismatched playlist SHA falls back to precomputed broadcastChannels via ChannelMatcher
        val customShaResolutions = com.example.data.sports.PrecomputedCoverageRepository.buildResolutionsForEvents(
            events = listOf(rescheduledEvent),
            state = mergedAfterCf,
            activePlaylistSha256 = "custom_other_sha",
            nowEpochMs = nowMs
        )
        assertFalse(customShaResolutions[rescheduledEvent.id]?.trustMatchedIds == true)

        val customMatched = ChannelMatcher.matchAllEvents(
            events = listOf(rescheduledEvent),
            allChannels = playlist,
            precomputedCoverageByEventId = customShaResolutions
        )[rescheduledEvent.id].orEmpty().map { it.id }.toSet()
        assertEquals(setOf("ch_bein_1", "ch_movistar"), customMatched)
    }

    @Test
    fun playerPrewarmBufferTuningAndChannelSelectionWorkAsExpected() {
        // Verify anti-stall live playback buffer & tighter Data-Saver byte cap
        assertTrue("Initial playback buffer should guard against HLS segment stalls", com.example.player.PlayerManager.BUFFER_FOR_PLAYBACK_MS >= 2_000)
        assertTrue("Target buffer bytes should avoid excessive channel-zap data waste", com.example.player.PlayerManager.TARGET_BUFFER_BYTES <= 4 * 1024 * 1024)
        assertTrue(com.example.player.PlayerManager.MIN_BUFFER_MS < com.example.player.PlayerManager.MAX_BUFFER_MS)
        assertEquals(
            com.example.player.StreamHeaderProfile.VLC,
            com.example.player.PlayerManager.resolveInitialProfileOrder(emptyMap()).first()
        )
        assertEquals(
            com.example.player.StreamHeaderProfile.DEFAULT,
            com.example.player.PlayerManager.resolveInitialProfileOrder(mapOf("User-Agent" to "Custom/1.0")).first()
        )
        assertTrue(com.example.player.PlayerManager.isLikelyDashUrl("https://cdn.example.com/live/manifest.mpd"))
        assertTrue(com.example.player.PlayerManager.isRtspUrl("rtsp://stream.example.com:554/live"))

        val nowMs = 1_000_000L
        val readyEntry = com.example.player.CachedStreamProbe(
            result = com.example.player.StreamProbeResult.Ready(
                profile = com.example.player.StreamHeaderProfile.VLC,
                contentTypeIsHls = true,
                resolvedUrl = "https://cdn.example.com/edge/live.m3u8"
            ),
            cachedAtMs = nowMs
        )
        val failedEntry = com.example.player.CachedStreamProbe(
            result = com.example.player.StreamProbeResult.HttpFailure(404),
            cachedAtMs = nowMs
        )

        // Freshness TTL checks
        assertNotNull(com.example.player.PlayerManager.resolveFreshProbe(readyEntry, nowMs + 60_000L))
        assertNull(com.example.player.PlayerManager.resolveFreshProbe(readyEntry, nowMs + com.example.player.PlayerManager.PREWARM_READY_TTL_MS + 1L))
        assertNotNull(com.example.player.PlayerManager.resolveFreshProbe(failedEntry, nowMs + 10_000L))
        assertNull(com.example.player.PlayerManager.resolveFreshProbe(failedEntry, nowMs + com.example.player.PlayerManager.PREWARM_FAILURE_TTL_MS + 1L))

        // Resolved redirect URL selection
        assertEquals(
            "https://cdn.example.com/edge/live.m3u8",
            com.example.player.PlayerManager.resolveEffectivePlaybackUrl(
                "https://origin.example.com/start",
                "https://cdn.example.com/edge/live.m3u8"
            )
        )
        assertEquals(
            "https://origin.example.com/start",
            com.example.player.PlayerManager.resolveEffectivePlaybackUrl(
                "https://origin.example.com/start",
                "invalid://not-http"
            )
        )

        val chDead = ChannelEntity(
            id = "ch1",
            playlistId = "p1",
            name = "beIN Sports 1 (Dead)",
            streamUrl = "https://example.com/dead.m3u8",
            logoUrl = null,
            groupTitle = "Sports",
            tvgId = null,
            tvgName = null,
            sortOrder = 0
        )
        val chUnknown = ChannelEntity(
            id = "ch2",
            playlistId = "p1",
            name = "beIN Sports 1 (Unknown)",
            streamUrl = "https://example.com/unknown.m3u8",
            logoUrl = null,
            groupTitle = "Sports",
            tvgId = null,
            tvgName = null,
            sortOrder = 1
        )
        val chReady = ChannelEntity(
            id = "ch3",
            playlistId = "p1",
            name = "beIN Sports 1 (Healthy)",
            streamUrl = "https://example.com/healthy.m3u8",
            logoUrl = null,
            groupTitle = "Sports",
            tvgId = null,
            tvgName = null,
            sortOrder = 2
        )
        val probes = mapOf(
            chDead.streamUrl to failedEntry.result,
            chReady.streamUrl to readyEntry.result
        )
        val channels = listOf(chDead, chUnknown, chReady)

        // When current channel is already known failed, Watch Live TV jumps directly to pre-warmed Ready channel
        assertEquals(
            "ch3",
            com.example.player.PlayerManager.selectPreferredChannelId(channels, "ch1") { probes[it] }
        )
        // When current channel is not known failed, preserve user's selected channel
        assertEquals(
            "ch2",
            com.example.player.PlayerManager.selectPreferredChannelId(channels, "ch2") { probes[it] }
        )
        // Backup failover prefers pre-warmed Ready channel over untried unknown/failed channels
        assertEquals(
            "ch3",
            com.example.player.PlayerManager.selectNextBackupChannel(channels, setOf("ch1")) { probes[it] }?.id
        )
    }

    @Test
    fun playerAutoRecoveryHandlesOfflineTimeoutAndFastBackupSwitch() {
        val offlineError = com.example.player.PlaybackUiState.Error(
            headline = "TV Offline",
            kind = com.example.player.PlaybackErrorKind.CONNECTION,
            errorCodeName = "OFFLINE"
        )
        assertEquals(
            com.example.player.AutoRecoveryDecision.None,
            com.example.player.decideAutoRecovery(
                error = offlineError,
                autoRetryCount = 0,
                triedCount = 1,
                hasNextBackup = true
            )
        )

        val timeoutError = com.example.player.PlaybackUiState.Error(
            headline = "Connection Timeout",
            kind = com.example.player.PlaybackErrorKind.CONNECTION,
            errorCodeName = com.example.player.PlayerManager.ERROR_CODE_LOAD_TIMEOUT
        )
        val timeoutDecision = com.example.player.decideAutoRecovery(
            error = timeoutError,
            autoRetryCount = 0,
            triedCount = 1,
            hasNextBackup = true
        )
        assertTrue("Stall timeout should switch straight to backup when available", timeoutDecision is com.example.player.AutoRecoveryDecision.SwitchToBackup)

        val transientConnError = com.example.player.PlaybackUiState.Error(
            headline = "Connection Error",
            kind = com.example.player.PlaybackErrorKind.CONNECTION,
            errorCodeName = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"
        )
        val firstRetry = com.example.player.decideAutoRecovery(
            error = transientConnError,
            autoRetryCount = 0,
            triedCount = 1,
            hasNextBackup = true
        )
        assertTrue(firstRetry is com.example.player.AutoRecoveryDecision.RetryCurrent)
        assertEquals(1, (firstRetry as com.example.player.AutoRecoveryDecision.RetryCurrent).maxAttempts)

        val afterOneRetry = com.example.player.decideAutoRecovery(
            error = transientConnError,
            autoRetryCount = 1,
            triedCount = 1,
            hasNextBackup = true
        )
        assertTrue("After 1 quick retry with backup available, should switch to backup", afterOneRetry is com.example.player.AutoRecoveryDecision.SwitchToBackup)

        val geoBlockedError = com.example.player.PlaybackUiState.Error(
            headline = "Geo-Blocked",
            kind = com.example.player.PlaybackErrorKind.GEO_BLOCKED,
            errorCodeName = "HTTP_403"
        )
        assertTrue(
            com.example.player.decideAutoRecovery(
                error = geoBlockedError,
                autoRetryCount = 0,
                triedCount = 1,
                hasNextBackup = true
            ) is com.example.player.AutoRecoveryDecision.SwitchToBackup
        )
    }

    @Test
    fun adaptivePollingAndSnapshotDeduplicationWorksAsExpected() {
        // Active live games tighten polling to 15s even when default user interval is 45s
        assertEquals(
            15,
            com.example.data.sports.SportsRefreshManager.computeAdaptiveIntervalSeconds(
                baseIntervalSec = 45,
                liveCount = 3,
                nextKickoffInMinutes = 120L
            )
        )
        // Imminent kickoff (within 15 min) polls every 25s
        assertEquals(
            25,
            com.example.data.sports.SportsRefreshManager.computeAdaptiveIntervalSeconds(
                baseIntervalSec = 45,
                liveCount = 0,
                nextKickoffInMinutes = 8L
            )
        )
        // Idle period with no live games and no imminent kickoff relaxes to 60s
        assertEquals(
            60,
            com.example.data.sports.SportsRefreshManager.computeAdaptiveIntervalSeconds(
                baseIntervalSec = 30,
                liveCount = 0,
                nextKickoffInMinutes = 90L
            )
        )
        assertEquals(
            60,
            com.example.data.sports.SportsRefreshManager.computeAdaptiveIntervalSeconds(
                baseIntervalSec = 30,
                liveCount = 0,
                nextKickoffInMinutes = null
            )
        )

        val nowMs = Instant.parse("2026-12-12T15:00:00Z").toEpochMilli()
        val upcomingSoon = SportEvent(
            id = "ev_soon",
            sportType = SportType.FOOTBALL,
            competitionName = "Premier League",
            title = "ARS vs CHE",
            startTimeUtc = Instant.parse("2026-12-12T15:10:00Z"),
            status = EventStatus.UPCOMING,
            statusDetail = "",
            homeTeam = TeamInfo(id = "1", name = "Arsenal", shortName = "ARS", score = null),
            awayTeam = TeamInfo(id = "2", name = "Chelsea", shortName = "CHE", score = null)
        )
        assertEquals(
            10L,
            com.example.data.sports.SportsRefreshManager.findMinutesUntilNextKickoff(
                listOf(upcomingSoon),
                nowEpochMs = nowMs
            )
        )

        val liveEvent = upcomingSoon.copy(
            status = EventStatus.LIVE,
            statusDetail = "34'",
            homeTeam = upcomingSoon.homeTeam?.copy(score = "1"),
            awayTeam = upcomingSoon.awayTeam?.copy(score = "0")
        )
        val snap1 = com.example.data.sports.SportsFeedSnapshot(
            ethiopianDateIso = "2026-12-12",
            fetchedAtEpochMs = nowMs,
            liveNow = listOf(liveEvent),
            upcomingToday = emptyList(),
            incomingGames = emptyList(),
            finishedToday = emptyList(),
            isStale = false,
            isLoading = false
        )
        val snapSameContentNewTimestamp = snap1.copy(fetchedAtEpochMs = nowMs + 15_000L)
        assertFalse(
            "Timestamp-only poll should be treated as unchanged",
            com.example.data.sports.SportsRepository.hasSnapshotContentChanged(snap1, snapSameContentNewTimestamp)
        )

        val snapGoalScored = snap1.copy(
            fetchedAtEpochMs = nowMs + 15_000L,
            liveNow = listOf(liveEvent.copy(homeTeam = liveEvent.homeTeam?.copy(score = "2")))
        )
        assertTrue(
            "Score change must trigger snapshot emission",
            com.example.data.sports.SportsRepository.hasSnapshotContentChanged(snap1, snapGoalScored)
        )
    }

    @Test
    fun permanentAssetStoreNormalizesIconKeysAndPersistsTeamRegistry() = kotlinx.coroutines.runBlocking {
        // Strip volatile cache-busting & tracking params while preserving meaningful resize/id params
        assertEquals(
            "https://a.espncdn.com/i/teamlogos/soccer/500/359.png?w=96&h=96",
            com.example.data.cache.PermanentIconRequests.normalizeIconCacheKey(
                " https://a.espncdn.com/i/teamlogos/soccer/500/359.png?w=96&ts=1734000000&h=96&utm_source=app&cb=42 "
            )
        )
        assertEquals(
            "https://cdn.example.com/tv/bein1.png",
            com.example.data.cache.PermanentIconRequests.normalizeIconCacheKey(
                "https://cdn.example.com/tv/bein1.png?nocache=1&t=999"
            )
        )

        val tempFile = java.io.File.createTempFile("sportsky_perm_registry_", ".json")
        tempFile.delete()
        try {
            val writer = com.example.data.cache.PermanentSportsRegistry(tempFile)
            val fullEvent = SportEvent(
                id = "espn_perm_1",
                sportType = SportType.FOOTBALL,
                competitionName = "Premier League",
                leagueSlug = "eng.1",
                title = "Arsenal vs Chelsea",
                startTimeUtc = Instant.parse("2026-12-12T17:30:00Z"),
                status = EventStatus.LIVE,
                statusDetail = "41'",
                homeTeam = TeamInfo(
                    id = "359",
                    name = "Arsenal",
                    shortName = "Arsenal",
                    logoUrl = "https://a.espncdn.com/i/teamlogos/soccer/500/359.png",
                    score = "1"
                ),
                awayTeam = TeamInfo(
                    id = "363",
                    name = "Chelsea",
                    shortName = "Chelsea",
                    logoUrl = "https://a.espncdn.com/i/teamlogos/soccer/500/363.png",
                    score = "0"
                )
            )
            writer.recordEvents(listOf(fullEvent))
            writer.persistIfDirty(force = true)
            assertTrue("Permanent registry JSON should be saved on disk", tempFile.exists())

            // Reload in a brand-new instance simulating an app restart
            val reader = com.example.data.cache.PermanentSportsRegistry(tempFile)
            val sparseLivePoll = fullEvent.copy(
                competitionName = "International Football",
                leagueSlug = "all",
                homeTeam = fullEvent.homeTeam?.copy(logoUrl = null),
                awayTeam = fullEvent.awayTeam?.copy(id = "", logoUrl = null)
            )
            val enriched = reader.enrichEvent(sparseLivePoll)
            assertEquals("Premier League", enriched.competitionName)
            assertEquals("eng.1", enriched.leagueSlug)
            assertEquals("https://a.espncdn.com/i/teamlogos/soccer/500/359.png", enriched.homeTeam?.logoUrl)
            assertEquals("https://a.espncdn.com/i/teamlogos/soccer/500/363.png", enriched.awayTeam?.logoUrl)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun tvBrandClassifierGroupsChannelsByNetworkBrand() {
        fun ch(id: String, name: String, group: String = "Sports") = ChannelEntity(
            id = id,
            playlistId = "p1",
            name = name,
            streamUrl = "https://example.com/$id.m3u8",
            logoUrl = null,
            groupTitle = group,
            tvgId = null,
            tvgName = null,
            sortOrder = 0
        )

        val channels = listOf(
            ch("1", "US | ESPN 1 FHD"),
            ch("2", "US: ESPN 2 HD"),
            ch("3", "ESPN Deportes"),
            ch("4", "UK: TNT Sports 1 4K"),
            ch("5", "UK | BT Sport 2 HD"),
            ch("6", "UK: Sky Sports Premier League"),
            ch("7", "AR: beIN Sports 1 Premium"),
            ch("8", "ZA | SuperSport Football HD"),
            ch("9", "ZA | SABC Sport 1 HD"),
            ch("10", "ZA | SABC Sport 2 HD"),
            ch("11", "Arsenal vs Chelsea Live Event 1")
        )

        val index = com.example.ui.channels.TvBrandClassifier.buildBrandIndex(channels)
        assertEquals("ESPN", index.brandFor(channels[0]))
        assertEquals("ESPN", index.brandFor(channels[1]))
        assertEquals("ESPN", index.brandFor(channels[2]))
        assertEquals("TNT Sports", index.brandFor(channels[3]))
        assertEquals("TNT Sports", index.brandFor(channels[4]))
        assertEquals("Sky Sports", index.brandFor(channels[5]))
        assertEquals("beIN Sports", index.brandFor(channels[6]))
        assertEquals("SuperSport", index.brandFor(channels[7]))
        assertEquals("SABC Sport", index.brandFor(channels[8]))
        assertEquals("SABC Sport", index.brandFor(channels[9]))
        assertEquals(com.example.ui.channels.TvBrandIndex.OTHER_BRAND, index.brandFor(channels[10]))

        // ESPN has 3 channels so it should appear first; Other should appear last
        assertEquals("ESPN", index.categories.first().name)
        assertEquals(3, index.categories.first().count)
        assertEquals(com.example.ui.channels.TvBrandIndex.OTHER_BRAND, index.categories.last().name)
    }

    @Test
    fun liveSoccerTvGuideStoreRunsOnceDailyAndAppliesIncrementalAddRemoveWithoutWipingAll() {
        val day = "2026-12-12"
        val nowMs = Instant.parse("2026-12-12T14:00:00Z").toEpochMilli()
        val existingDb = com.example.data.sports.SavedTvGuideDatabase(
            savedDateIso = day,
            lastFetchedEpochMs = nowMs - 2 * 3600_000L,
            lastCheckedEpochMs = nowMs - 2 * 3600_000L,
            lastUpdatedEpochMs = nowMs - 2 * 3600_000L,
            entriesByEventId = mapOf(
                // Unchanged active match absent from partial website check -> must stay intact
                "m_keep" to com.example.data.sports.SavedTvGuideEntry(
                    eventId = "m_keep",
                    matchDateIso = day,
                    homeTeam = "Liverpool",
                    awayTeam = "Everton",
                    startTimeEpochMs = nowMs + 3600_000L,
                    channels = listOf("Sky Sports Main Event"),
                    updatedAtEpochMs = nowMs - 2 * 3600_000L
                ),
                // Active match whose broadcasters changed on the website -> incremental update
                "m_change" to com.example.data.sports.SavedTvGuideEntry(
                    eventId = "m_change",
                    matchDateIso = day,
                    homeTeam = "Arsenal",
                    awayTeam = "Chelsea",
                    startTimeEpochMs = nowMs + 7200_000L,
                    channels = listOf("beIN Sports 1", "TNT Sports 1"),
                    updatedAtEpochMs = nowMs - 2 * 3600_000L
                ),
                // Expired match from yesterday -> should be pruned cleanly
                "m_expired" to com.example.data.sports.SavedTvGuideEntry(
                    eventId = "m_expired",
                    matchDateIso = "2026-12-11",
                    homeTeam = "PSG",
                    awayTeam = "Lyon",
                    startTimeEpochMs = nowMs - 10 * 3600_000L,
                    channels = listOf("Canal+ Foot"),
                    updatedAtEpochMs = nowMs - 10 * 3600_000L
                )
            )
        )

        // Same day within 24h should NOT auto-sync again when app opens
        assertFalse(
            com.example.data.sports.LiveSoccerTvGuideStore.shouldAutoSyncToday(
                db = existingDb,
                todayIso = day,
                nowEpochMs = nowMs
            )
        )
        // Next day should allow once-a-day website check
        assertTrue(
            com.example.data.sports.LiveSoccerTvGuideStore.shouldAutoSyncToday(
                db = existingDb,
                todayIso = "2026-12-13",
                nowEpochMs = nowMs + 24 * 3600_000L
            )
        )

        val incoming = mapOf(
            // Added TNT Sports 2, removed TNT Sports 1, kept beIN Sports 1
            "m_change" to com.example.data.sports.SavedTvGuideEntry(
                eventId = "m_change",
                matchDateIso = day,
                homeTeam = "Arsenal",
                awayTeam = "Chelsea",
                startTimeEpochMs = nowMs + 7200_000L,
                channels = listOf("beIN Sports 1", "TNT Sports 2"),
                updatedAtEpochMs = nowMs
            ),
            // Newly added match on LiveSoccerTV
            "m_new" to com.example.data.sports.SavedTvGuideEntry(
                eventId = "m_new",
                matchDateIso = day,
                homeTeam = "Real Madrid",
                awayTeam = "Barcelona",
                startTimeEpochMs = nowMs + 9000_000L,
                channels = listOf("ESPN+", "Movistar LaLiga"),
                updatedAtEpochMs = nowMs
            )
        )

        val patch = com.example.data.sports.LiveSoccerTvGuideStore.computeIncrementalPatch(
            currentDb = existingDb,
            incomingByEventId = incoming,
            activeEventIds = setOf("m_keep", "m_change", "m_new"),
            todayIso = day,
            nowEpochMs = nowMs
        )
        assertEquals(1, patch.diff.addedMatches)
        assertEquals(1, patch.diff.updatedMatches)
        assertEquals(1, patch.diff.removedMatches)
        assertTrue(patch.diff.hasChanges)

        val applied = com.example.data.sports.LiveSoccerTvGuideStore.applyIncrementalPatch(
            currentDb = existingDb,
            patch = patch,
            nowEpochMs = nowMs
        )
        // m_keep stayed completely untouched; m_expired removed; m_change updated; m_new added
        assertEquals(listOf("Sky Sports Main Event"), applied.entriesByEventId["m_keep"]?.channels)
        assertEquals(listOf("beIN Sports 1", "TNT Sports 2"), applied.entriesByEventId["m_change"]?.channels)
        assertEquals(listOf("ESPN+", "Movistar LaLiga"), applied.entriesByEventId["m_new"]?.channels)
        assertNull(applied.entriesByEventId["m_expired"])
    }
}



