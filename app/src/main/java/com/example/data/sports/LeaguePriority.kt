package com.example.data.sports

import java.util.Locale

/**
 * Deterministic FotMob-style competition priority ranking so the world's top leagues
 * always appear at the top of Today's matches & Leagues directory above secondary competitions.
 */
object LeaguePriority {

    private fun isWomenCompetition(norm: String): Boolean {
        return norm.contains("women") ||
            norm.contains("woman") ||
            norm.contains("frauen") ||
            norm.contains("femenil") ||
            norm.contains("femenina") ||
            norm.contains("femminile") ||
            norm.contains("vrouwen") ||
            norm.contains("nwsl") ||
            norm.contains("liga f")
    }

    private fun matchesExactOrPrefixed(norm: String, exactValues: Set<String>, prefixedValues: List<String> = emptyList()): Boolean {
        if (norm in exactValues) return true
        return prefixedValues.any { norm.contains(it) }
    }

    fun rankOf(competitionName: String): Int {
        val norm = competitionName.trim().lowercase(Locale.US)
        if (norm.isEmpty()) return 999

        if (isWomenCompetition(norm)) {
            return when {
                norm.contains("women's champions league") || norm.contains("womens champions league") -> 20
                norm.contains("women's super league") || norm.contains("womens super league") -> 21
                norm.contains("nwsl") -> 22
                norm.contains("liga f") -> 23
                norm.contains("frauen-bundesliga") || norm.contains("première ligue") || norm.contains("premiere ligue") -> 24
                else -> 30
            }
        }

        return when {
            norm == "uefa champions league" || norm == "champions league" -> 1
            norm == "english premier league" || norm == "premier league" -> 2
            norm == "spanish laliga" || norm == "la liga" || norm == "laliga" -> 3
            norm == "italian serie a" || norm == "serie a" -> 4
            norm == "german bundesliga" || norm == "bundesliga" -> 5
            norm == "french ligue 1" || norm == "ligue 1" -> 6
            norm == "uefa europa league" || norm == "europa league" -> 7
            norm.contains("conference league") -> 8
            norm == "fa cup" || norm == "english fa cup" -> 9
            matchesExactOrPrefixed(norm, setOf("efl cup", "carabao cup", "league cup"), listOf("efl cup", "carabao cup")) -> 10
            norm.contains("saudi pro league") || norm.contains("saudi professional") -> 11
            norm == "mls" || norm.contains("major league soccer") -> 12
            norm == "efl championship" || norm.contains("english league championship") -> 13
            norm == "eredivisie" || norm == "dutch eredivisie" -> 14
            norm == "primeira liga" || norm == "portuguese liga" -> 15
            norm.contains("süper lig") || norm.contains("super lig") || norm.contains("turkish super") -> 16
            norm.contains("brasileirão") || norm.contains("brasileirao") || norm == "brazilian serie a" -> 17
            norm == "liga profesional" || norm.contains("argentine liga profesional") -> 18
            norm == "uefa nations league" -> 19
            norm == "caf champions league" -> 25
            norm == "afc champions league" -> 26
            norm == "copa libertadores" -> 27
            norm == "fifa world cup" -> 28
            norm == "international friendly" || norm.contains("international friendly") -> 29
            else -> 999
        }
    }

    fun isTopLeague(competitionName: String): Boolean = rankOf(competitionName) <= 8
}
