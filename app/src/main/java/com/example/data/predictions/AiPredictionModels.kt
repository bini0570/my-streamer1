package com.example.data.predictions

import com.example.data.local.entities.AiPredictionEntity
import com.example.data.sports.EventStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

enum class AiPredictionsTab {
    YESTERDAY,
    TODAY
}

enum class PredictedWinner(val wireValue: String) {
    HOME("HOME"),
    DRAW("DRAW"),
    AWAY("AWAY");

    companion object {
        fun fromWire(value: String): PredictedWinner {
            return entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) }
                ?: HOME
        }
    }
}

enum class PredictionCategoryOutcome {
    CORRECT,
    INCORRECT,
    PENDING
}

@Serializable
data class StoredFormEntry(
    val result: String, // "W", "D", "L"
    val opponent: String,
    val score: String,
    val isHome: Boolean = true,
    val dateLabel: String? = null
)

@Serializable
data class StoredH2HMatch(
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: String,
    val awayScore: String,
    val competition: String? = null,
    val dateLabel: String? = null
)

data class MarketOutcomeOption(
    val label: String,
    val percent: Int,
    val isPicked: Boolean
)

data class PredictionMarketEvaluation(
    val key: String,
    val title: String,
    val pickedLabel: String,
    val options: List<MarketOutcomeOption>,
    val outcome: PredictionCategoryOutcome
)

data class MatchPredictionEvaluation(
    val matchWinner: PredictionMarketEvaluation,
    val exactScore: PredictionMarketEvaluation,
    val btts: PredictionMarketEvaluation,
    val over15: PredictionMarketEvaluation,
    val over25: PredictionMarketEvaluation,
    val over35: PredictionMarketEvaluation,
    val under25: PredictionMarketEvaluation,
    val under35: PredictionMarketEvaluation
) {
    val allCategories: List<PredictionMarketEvaluation>
        get() = listOf(matchWinner, exactScore, btts, over15, over25, over35, under25, under35)

    val goalAndBttsCategories: List<PredictionMarketEvaluation>
        get() = listOf(btts, over15, over25, over35, under25, under35)

    val correctCount: Int
        get() = allCategories.count { it.outcome == PredictionCategoryOutcome.CORRECT }

    val gradedCount: Int
        get() = allCategories.count { it.outcome != PredictionCategoryOutcome.PENDING }
}

data class MatchPrediction(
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
    val kickoffUtc: Instant,
    val generatedAtUtc: Instant,
    val predictedWinner: PredictedWinner,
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
    val homeForm: List<StoredFormEntry>,
    val awayForm: List<StoredFormEntry>,
    val headToHead: List<StoredH2HMatch>,
    val analysisText: String,
    val priorityScore: Int,
    val actualStatus: EventStatus,
    val actualStatusDetail: String,
    val actualHomeScore: Int?,
    val actualAwayScore: Int?,
    val resultUpdatedAtUtc: Instant?
) {
    val predictedScoreDisplay: String
        get() = "$predictedHomeGoals – $predictedAwayGoals"

    val actualScoreDisplay: String?
        get() = if (actualHomeScore != null && actualAwayScore != null) {
            "$actualHomeScore – $actualAwayScore"
        } else {
            null
        }

    val isFinishedWithScore: Boolean
        get() = actualStatus == EventStatus.FINISHED && actualHomeScore != null && actualAwayScore != null
}

data class AiPredictionsUiState(
    val todayDateEat: String = "",
    val yesterdayDateEat: String = "",
    val isGeneratingToday: Boolean = false,
    val isSyncingResults: Boolean = false,
    val todayErrorMessage: String? = null,
    val yesterdayErrorMessage: String? = null
)

object PredictionJsonCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun encodeForm(items: List<StoredFormEntry>): String =
        runCatching { json.encodeToString(items) }.getOrDefault("[]")

    fun decodeForm(raw: String): List<StoredFormEntry> =
        runCatching { json.decodeFromString<List<StoredFormEntry>>(raw) }.getOrDefault(emptyList())

    fun encodeH2H(items: List<StoredH2HMatch>): String =
        runCatching { json.encodeToString(items) }.getOrDefault("[]")

    fun decodeH2H(raw: String): List<StoredH2HMatch> =
        runCatching { json.decodeFromString<List<StoredH2HMatch>>(raw) }.getOrDefault(emptyList())
}

fun AiPredictionEntity.toDomain(): MatchPrediction {
    val parsedStatus = runCatching { EventStatus.valueOf(actualStatus) }.getOrDefault(EventStatus.UPCOMING)
    return MatchPrediction(
        id = id,
        predictionDateEat = predictionDateEat,
        eventId = eventId,
        leagueSlug = leagueSlug,
        competitionName = competitionName,
        homeTeamId = homeTeamId,
        homeTeamName = homeTeamName,
        homeTeamShortName = homeTeamShortName,
        homeTeamLogoUrl = homeTeamLogoUrl,
        awayTeamId = awayTeamId,
        awayTeamName = awayTeamName,
        awayTeamShortName = awayTeamShortName,
        awayTeamLogoUrl = awayTeamLogoUrl,
        kickoffUtc = Instant.ofEpochMilli(kickoffEpochMs),
        generatedAtUtc = Instant.ofEpochMilli(generatedAtEpochMs),
        predictedWinner = PredictedWinner.fromWire(predictedWinner),
        predictedHomeGoals = predictedHomeGoals,
        predictedAwayGoals = predictedAwayGoals,
        homeWinProb = homeWinProb,
        drawProb = drawProb,
        awayWinProb = awayWinProb,
        bttsYesProb = bttsYesProb,
        bttsNoProb = bttsNoProb,
        over15Prob = over15Prob,
        under15Prob = under15Prob,
        over25Prob = over25Prob,
        under25Prob = under25Prob,
        over35Prob = over35Prob,
        under35Prob = under35Prob,
        confidencePercent = confidencePercent,
        homeForm = PredictionJsonCodec.decodeForm(homeFormJson),
        awayForm = PredictionJsonCodec.decodeForm(awayFormJson),
        headToHead = PredictionJsonCodec.decodeH2H(h2hSummaryJson),
        analysisText = analysisText,
        priorityScore = priorityScore,
        actualStatus = parsedStatus,
        actualStatusDetail = actualStatusDetail,
        actualHomeScore = actualHomeScore,
        actualAwayScore = actualAwayScore,
        resultUpdatedAtUtc = resultUpdatedAtEpochMs?.let { Instant.ofEpochMilli(it) }
    )
}

/**
 * Pure, deterministic evaluator that grades EVERY prediction category independently once a match
 * has finished with official final scores. Never modifies the original prediction.
 */
object AiPredictionEvaluator {

    fun evaluate(prediction: MatchPrediction): MatchPredictionEvaluation {
        val finished = prediction.isFinishedWithScore
        val actualHome = prediction.actualHomeScore ?: 0
        val actualAway = prediction.actualAwayScore ?: 0
        val totalGoals = actualHome + actualAway

        val actualWinner = when {
            actualHome > actualAway -> PredictedWinner.HOME
            actualHome < actualAway -> PredictedWinner.AWAY
            else -> PredictedWinner.DRAW
        }

        val winnerPickLabel = when (prediction.predictedWinner) {
            PredictedWinner.HOME -> "${prediction.homeTeamShortName} Win"
            PredictedWinner.DRAW -> "Draw"
            PredictedWinner.AWAY -> "${prediction.awayTeamShortName} Win"
        }

        val winnerEval = PredictionMarketEvaluation(
            key = "winner",
            title = "Match Winner",
            pickedLabel = winnerPickLabel,
            options = listOf(
                MarketOutcomeOption(
                    label = prediction.homeTeamShortName,
                    percent = prediction.homeWinProb,
                    isPicked = prediction.predictedWinner == PredictedWinner.HOME
                ),
                MarketOutcomeOption(
                    label = "Draw",
                    percent = prediction.drawProb,
                    isPicked = prediction.predictedWinner == PredictedWinner.DRAW
                ),
                MarketOutcomeOption(
                    label = prediction.awayTeamShortName,
                    percent = prediction.awayWinProb,
                    isPicked = prediction.predictedWinner == PredictedWinner.AWAY
                )
            ),
            outcome = if (!finished) {
                PredictionCategoryOutcome.PENDING
            } else if (prediction.predictedWinner == actualWinner) {
                PredictionCategoryOutcome.CORRECT
            } else {
                PredictionCategoryOutcome.INCORRECT
            }
        )

        val exactScoreEval = PredictionMarketEvaluation(
            key = "exact_score",
            title = "Exact Score",
            pickedLabel = prediction.predictedScoreDisplay,
            options = listOf(
                MarketOutcomeOption(
                    label = prediction.predictedScoreDisplay,
                    percent = prediction.confidencePercent,
                    isPicked = true
                )
            ),
            outcome = if (!finished) {
                PredictionCategoryOutcome.PENDING
            } else if (prediction.predictedHomeGoals == actualHome && prediction.predictedAwayGoals == actualAway) {
                PredictionCategoryOutcome.CORRECT
            } else {
                PredictionCategoryOutcome.INCORRECT
            }
        )

        val bttsPickYes = prediction.bttsYesProb >= prediction.bttsNoProb
        val actualBtts = actualHome > 0 && actualAway > 0
        val bttsEval = PredictionMarketEvaluation(
            key = "btts",
            title = "Both Teams to Score",
            pickedLabel = if (bttsPickYes) "Yes" else "No",
            options = listOf(
                MarketOutcomeOption("Yes", prediction.bttsYesProb, bttsPickYes),
                MarketOutcomeOption("No", prediction.bttsNoProb, !bttsPickYes)
            ),
            outcome = gradeBoolean(finished, bttsPickYes, actualBtts)
        )

        val over15PickYes = prediction.over15Prob >= prediction.under15Prob
        val over15Eval = PredictionMarketEvaluation(
            key = "over_1_5",
            title = "Over 1.5 Goals",
            pickedLabel = if (over15PickYes) "Over 1.5" else "Under 1.5",
            options = listOf(
                MarketOutcomeOption("Over 1.5", prediction.over15Prob, over15PickYes),
                MarketOutcomeOption("Under 1.5", prediction.under15Prob, !over15PickYes)
            ),
            outcome = gradeBoolean(finished, over15PickYes, totalGoals >= 2)
        )

        val over25PickYes = prediction.over25Prob >= prediction.under25Prob
        val over25Eval = PredictionMarketEvaluation(
            key = "over_2_5",
            title = "Over 2.5 Goals",
            pickedLabel = if (over25PickYes) "Over 2.5" else "Under 2.5",
            options = listOf(
                MarketOutcomeOption("Over 2.5", prediction.over25Prob, over25PickYes),
                MarketOutcomeOption("Under 2.5", prediction.under25Prob, !over25PickYes)
            ),
            outcome = gradeBoolean(finished, over25PickYes, totalGoals >= 3)
        )

        val over35PickYes = prediction.over35Prob >= prediction.under35Prob
        val over35Eval = PredictionMarketEvaluation(
            key = "over_3_5",
            title = "Over 3.5 Goals",
            pickedLabel = if (over35PickYes) "Over 3.5" else "Under 3.5",
            options = listOf(
                MarketOutcomeOption("Over 3.5", prediction.over35Prob, over35PickYes),
                MarketOutcomeOption("Under 3.5", prediction.under35Prob, !over35PickYes)
            ),
            outcome = gradeBoolean(finished, over35PickYes, totalGoals >= 4)
        )

        val under25PickYes = prediction.under25Prob >= prediction.over25Prob
        val under25Eval = PredictionMarketEvaluation(
            key = "under_2_5",
            title = "Under 2.5 Goals",
            pickedLabel = if (under25PickYes) "Under 2.5" else "Over 2.5",
            options = listOf(
                MarketOutcomeOption("Under 2.5", prediction.under25Prob, under25PickYes),
                MarketOutcomeOption("Over 2.5", prediction.over25Prob, !under25PickYes)
            ),
            outcome = gradeBoolean(finished, under25PickYes, totalGoals <= 2)
        )

        val under35PickYes = prediction.under35Prob >= prediction.over35Prob
        val under35Eval = PredictionMarketEvaluation(
            key = "under_3_5",
            title = "Under 3.5 Goals",
            pickedLabel = if (under35PickYes) "Under 3.5" else "Over 3.5",
            options = listOf(
                MarketOutcomeOption("Under 3.5", prediction.under35Prob, under35PickYes),
                MarketOutcomeOption("Over 3.5", prediction.over35Prob, !under35PickYes)
            ),
            outcome = gradeBoolean(finished, under35PickYes, totalGoals <= 3)
        )

        return MatchPredictionEvaluation(
            matchWinner = winnerEval,
            exactScore = exactScoreEval,
            btts = bttsEval,
            over15 = over15Eval,
            over25 = over25Eval,
            over35 = over35Eval,
            under25 = under25Eval,
            under35 = under35Eval
        )
    }

    private fun gradeBoolean(
        finished: Boolean,
        pickedTrue: Boolean,
        actualTrue: Boolean
    ): PredictionCategoryOutcome {
        if (!finished) return PredictionCategoryOutcome.PENDING
        return if (pickedTrue == actualTrue) {
            PredictionCategoryOutcome.CORRECT
        } else {
            PredictionCategoryOutcome.INCORRECT
        }
    }
}
