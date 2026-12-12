package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Permanently stored daily AI football match prediction anchored to Ethiopia time (GMT+3).
 *
 * Original prediction columns (predictedWinner, predictedHomeGoals, predictedAwayGoals,
 * all probabilities, confidencePercent, form/H2H snapshots, analysisText, generatedAtEpochMs)
 * are written once before kickoff via OnConflictStrategy.IGNORE and are NEVER overwritten.
 * Only actualStatus / actualStatusDetail / actualHomeScore / actualAwayScore / resultUpdatedAtEpochMs
 * are updated when live or final ESPN results arrive.
 */
@Entity(
    tableName = "ai_predictions",
    indices = [
        Index(value = ["predictionDateEat"]),
        Index(value = ["eventId"])
    ]
)
data class AiPredictionEntity(
    @PrimaryKey
    val id: String,
    val predictionDateEat: String,
    val eventId: String,
    val leagueSlug: String?,
    val competitionName: String,
    val homeTeamId: String?,
    val homeTeamName: String,
    val homeTeamShortName: String,
    val homeTeamLogoUrl: String?,
    val awayTeamId: String?,
    val awayTeamName: String,
    val awayTeamShortName: String,
    val awayTeamLogoUrl: String?,
    val kickoffEpochMs: Long,
    val generatedAtEpochMs: Long,
    val predictedWinner: String,
    val predictedHomeGoals: Int,
    val predictedAwayGoals: Int,
    val homeWinProb: Int,
    val drawProb: Int,
    val awayWinProb: Int,
    val bttsYesProb: Int,
    val bttsNoProb: Int,
    val over15Prob: Int,
    val under15Prob: Int,
    val over25Prob: Int,
    val under25Prob: Int,
    val over35Prob: Int,
    val under35Prob: Int,
    val confidencePercent: Int,
    val homeFormJson: String,
    val awayFormJson: String,
    val h2hSummaryJson: String,
    val analysisText: String,
    val priorityScore: Int,
    val actualStatus: String,
    val actualStatusDetail: String,
    val actualHomeScore: Int?,
    val actualAwayScore: Int?,
    val resultUpdatedAtEpochMs: Long?
)
