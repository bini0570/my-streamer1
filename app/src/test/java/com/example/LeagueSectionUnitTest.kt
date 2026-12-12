package com.example

import com.example.data.sports.LeagueSeasons
import com.example.data.sports.LeagueStatCategory
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.SquadPositionGroup
import com.example.data.sports.providers.EspnLeagueDataHelper
import com.example.data.sports.providers.EspnScoreboardClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class LeagueSectionUnitTest {

    private val client = EspnScoreboardClient(OkHttpClient())

    @Test
    fun defaultLeagueSeasonTargetsCurrentSeasonAndMapsEspnYears() {
        assertEquals(
            listOf("2025/26", "2024/25", "2023/24", "2022/23"),
            LeagueSeasons.seasonsForDate(LocalDate.of(2026, 4, 15))
        )
        assertEquals(
            listOf("2026/27", "2025/26", "2024/25", "2023/24"),
            LeagueSeasons.seasonsForDate(LocalDate.of(2026, 9, 1))
        )
        assertEquals(4, LeagueSeasons.available.size)
        assertEquals(LeagueSeasons.available.first(), LeagueSeasons.defaultSeason)
        assertEquals(2026, LeagueSeasons.toEspnYear("2026/27"))
        assertEquals(2025, LeagueSeasons.toEspnYear("2025/26"))
        assertEquals(2024, LeagueSeasons.toEspnYear("2024/25"))
        assertEquals(2023, LeagueSeasons.toEspnYear("2023/24"))
    }

    @Test
    fun weeklyAndRecentDatesIncludeFullMatchweekAndCupFallback() {
        val leagueJson = """
            {
              "leagues": [
                {
                  "calendarType": "day",
                  "calendar": [
                    "2026-12-05T08:00Z",
                    "2026-12-06T08:00Z",
                    "2026-12-12T08:00Z",
                    "2026-12-13T08:00Z",
                    "2026-12-14T08:00Z",
                    "2026-12-19T08:00Z"
                  ]
                }
              ]
            }
        """.trimIndent()
        val root = Json.parseToJsonElement(leagueJson).jsonObject
        val dates = EspnLeagueDataHelper.extractWeeklyAndRecentMatchDates(
            baseRoot = root,
            todayEat = LocalDate.of(2026, 12, 9)
        )
        assertEquals(
            listOf("20261205", "20261206", "20261212", "20261213", "20261214"),
            dates
        )

        val cupJson = """
            {
              "leagues": [
                {
                  "calendarType": "list",
                  "calendar": [{"label": "UEFA Champions League", "entries": []}]
                }
              ]
            }
        """.trimIndent()
        val cupRoot = Json.parseToJsonElement(cupJson).jsonObject
        val cupDates = EspnLeagueDataHelper.extractWeeklyAndRecentMatchDates(
            baseRoot = cupRoot,
            todayEat = LocalDate.of(2026, 12, 9)
        )
        assertEquals(15, cupDates.size)
        assertEquals("20261202", cupDates.first())
        assertEquals("20261216", cupDates.last())
    }

    @Test
    fun soccerLeagueDirectoryGroupsOfficialCountriesAndInternationalCompetitions() {
        val directory = client.getSoccerLeagueDirectory()
        assertEquals(46, directory.size)
        assertEquals(46, directory.map { it.slug }.distinct().size)

        val expectedCountries = listOf(
            "England",
            "Spain",
            "Germany",
            "Italy",
            "France",
            "Saudi Arabia",
            "Portugal",
            "Netherlands",
            "Belgium",
            "Turkey",
            "Scotland",
            "Brazil",
            "Argentina",
            "USA & Canada",
            "Mexico",
            "Egypt",
            "South Africa"
        )
        val sections = directory.map { it.countrySection }.toSet()
        assertEquals((expectedCountries + "International Competitions").toSet(), sections)

        val international = directory.filter { it.countrySection == "International Competitions" }
        assertEquals(10, international.size)
        assertTrue(international.all { it.isCup })

        val epl = directory.firstOrNull { it.slug == "eng.1" }
        assertNotNull(epl)
        assertEquals("Premier League", epl!!.name)
        assertEquals("England", epl.countrySection)
        assertNotNull(epl.logoUrl)

        val ucl = directory.firstOrNull { it.slug == "uefa.champions" }
        assertNotNull(ucl)
        assertEquals("International Competitions", ucl!!.countrySection)
        assertNotNull(ucl.logoUrl)
        assertTrue(ucl.isCup)

        // Ensure unsupported/extra leagues are not exposed in the directory
        assertTrue(directory.none { it.slug == "eng.w.1" || it.slug == "fifa.world" || it.countrySection == "Ethiopia" })
    }

    @Test
    fun parseStandingsExtractsGoalsFormAndQualificationNotes() {
        val sampleJson = """
            {
              "children": [
                {
                  "name": "Premier League",
                  "standings": {
                    "entries": [
                      {
                        "team": {
                          "id": "364",
                          "displayName": "Liverpool",
                          "shortDisplayName": "Liverpool",
                          "logos": [{"href": "https://a.espncdn.com/i/teamlogos/soccer/500/364.png"}]
                        },
                        "note": {
                          "color": "#008000",
                          "description": "UEFA Champions League"
                        },
                        "stats": [
                          {"name": "rank", "displayValue": "1"},
                          {"name": "gamesPlayed", "displayValue": "15"},
                          {"name": "wins", "displayValue": "12"},
                          {"name": "ties", "displayValue": "2"},
                          {"name": "losses", "displayValue": "1"},
                          {"name": "pointsFor", "displayValue": "34"},
                          {"name": "pointsAgainst", "displayValue": "11"},
                          {"name": "pointDifferential", "displayValue": "+23"},
                          {"name": "points", "displayValue": "38"},
                          {"name": "recentForm", "displayValue": "WWDWW"}
                        ]
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(sampleJson).jsonObject
        val groups = client.parseStandingsFromRoot(root)
        assertEquals(1, groups.size)
        val row = groups.first().rows.first()
        assertEquals(1, row.rank)
        assertEquals("364", row.teamId)
        assertEquals("Liverpool", row.teamName)
        assertEquals("15", row.played)
        assertEquals("12", row.wins)
        assertEquals("2", row.draws)
        assertEquals("1", row.losses)
        assertEquals("34", row.goalsFor)
        assertEquals("11", row.goalsAgainst)
        assertEquals("+23", row.goalDiff)
        assertEquals("38", row.points)
        assertEquals("#008000", row.noteColorHex)
        assertEquals("UEFA Champions League", row.noteDescription)
        assertEquals(listOf("W", "W", "D", "W", "W"), row.form)
    }

    @Test
    fun ethiopiaTimeFormattingAndStatCategoriesMatchAppStandards() {
        val eatTime = SportsDateFilter.formatTime(
            utcInstant = Instant.parse("2026-12-12T15:00:00Z"),
            zone = SportsDateFilter.ETHIOPIA_ZONE,
            includeZoneSuffix = true
        )
        assertEquals("18:00 EAT", eatTime)
        assertEquals(9, LeagueStatCategory.entries.size)
        assertEquals(4, SquadPositionGroup.entries.size)
    }
}
