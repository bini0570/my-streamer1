package com.example.data.predictions

import android.util.Log
import com.example.data.local.AiPredictionDao
import com.example.data.local.entities.AiPredictionEntity
import com.example.data.sports.EventStatus
import com.example.data.sports.LeaguePriority
import com.example.data.sports.MatchSummaryDetails
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsFeedSnapshot
import com.example.data.sports.SportsRepository
import com.example.data.sports.TeamFormSummary
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Automatic daily AI Football Prediction engine backed by real ESPN fixtures/stats,
 * Firebase AI Logic (Gemini), and permanent Room storage anchored to Ethiopia Time (GMT+3).
 *
 * Guarantees:
 * - Runs automatically once per EAT day with zero manual "Generate" button.
 * - Selects 3 to 20 top real upcoming fixtures deterministically (never invents matches or stats).
 * - Uses temperature = 0.0 and deterministic prompt ordering so all users get consistent daily picks.
 * - Locks original predictions permanently via OnConflictStrategy.IGNORE; never regenerates on reopen
 *   and never mutates original predictions when actual results arrive.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AiPredictionRepository(
    private val dao: AiPredictionDao,
    private val sportsRepository: SportsRepository
) {
    private val generationMutex = Mutex()
    private val syncMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    @Volatile
    private var lastBackgroundResultSyncMs: Long = 0L

    private val _activeTodayEat = MutableStateFlow(currentTodayEat())

    private val _uiState = MutableStateFlow(
        AiPredictionsUiState(
            todayDateEat = _activeTodayEat.value.toString(),
            yesterdayDateEat = _activeTodayEat.value.minusDays(1).toString()
        )
    )
    val uiState: StateFlow<AiPredictionsUiState> = _uiState.asStateFlow()

    val todayPredictions: Flow<List<MatchPrediction>> = _activeTodayEat
        .flatMapLatest { today ->
            dao.observeByDate(today.toString())
        }
        .map { entities -> entities.map { it.toDomain() } }

    val yesterdayPredictions: Flow<List<MatchPrediction>> = _activeTodayEat
        .flatMapLatest { today ->
            dao.observeByDate(today.minusDays(1).toString())
        }
        .map { entities -> entities.map { it.toDomain() } }

    fun observePredictionById(id: String): Flow<MatchPrediction?> =
        dao.observeById(id).map { it?.toDomain() }

    private val predictionSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "predictions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "eventId" to Schema.string(
                                description = "Exact eventId from the input fixture list"
                            ),
                            "predictedWinner" to Schema.enumeration(
                                values = listOf("HOME", "DRAW", "AWAY"),
                                description = "Predicted 90-minute match winner"
                            ),
                            "predictedHomeGoals" to Schema.integer(
                                description = "Predicted full-time goals scored by home team (0-6)"
                            ),
                            "predictedAwayGoals" to Schema.integer(
                                description = "Predicted full-time goals scored by away team (0-6)"
                            ),
                            "homeWinProb" to Schema.integer(
                                description = "Home win probability percentage (0-100)"
                            ),
                            "drawProb" to Schema.integer(
                                description = "Draw probability percentage (0-100)"
                            ),
                            "awayWinProb" to Schema.integer(
                                description = "Away win probability percentage (0-100)"
                            ),
                            "bttsYesProb" to Schema.integer(
                                description = "Both Teams to Score YES probability percentage (0-100)"
                            ),
                            "over15Prob" to Schema.integer(
                                description = "Over 1.5 total goals probability percentage (0-100)"
                            ),
                            "over25Prob" to Schema.integer(
                                description = "Over 2.5 total goals probability percentage (0-100)"
                            ),
                            "over35Prob" to Schema.integer(
                                description = "Over 3.5 total goals probability percentage (0-100)"
                            ),
                            "confidencePercent" to Schema.integer(
                                description = "Overall AI prediction confidence percentage (40-95)"
                            ),
                            "analysisText" to Schema.string(
                                description = "Concise 2-3 sentence football tactical & statistical match analysis referencing only real provided data"
                            )
                        )
                    ),
                    description = "One prediction entry for each input fixture"
                )
            )
        )
    }

    private val systemInstruction by lazy {
        content {
            text(
                "You are an elite deterministic football statistical analyst. " +
                    "Analyze each real upcoming football match using ONLY the provided competition, team names, standings, recent form, and head-to-head data. " +
                    "Never invent players, injuries, scores, or historical matches not present in the input. " +
                    "Ensure mathematical consistency: homeWinProb + drawProb + awayWinProb must equal 100; " +
                    "over15Prob >= over25Prob >= over35Prob; predictedWinner must align with predictedHomeGoals vs predictedAwayGoals " +
                    "(if HOME then predictedHomeGoals > predictedAwayGoals; if AWAY then predictedAwayGoals > predictedHomeGoals; if DRAW then equal). " +
                    "Return valid JSON strictly matching the response schema for every provided eventId."
            )
        }
    }

    private fun createGenerationConfig(level: ThinkingLevel) = generationConfig {
        temperature = 0.0f
        responseMimeType = "application/json"
        responseSchema = predictionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Primary free-tier Gemini model (requires ThinkingLevel.LOW; MINIMAL returns HTTP 400)
    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = systemInstruction
        )
    }

    // Automatic fallback model for transient 429/503/504/timeout spikes
    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemInstruction
        )
    }

    /**
     * Checks Ethiopia time (GMT+3) date rollover, automatically generates today's locked
     * predictions once if not yet stored in Room, and syncs live/final ESPN results for
     * both Today and Yesterday.
     */
    suspend fun ensureDailyPredictionsAndSync(forceRetryOnError: Boolean = false) =
        withContext(Dispatchers.IO) {
            val today = currentTodayEat()
            val yesterday = today.minusDays(1)
            refreshActiveDate(today)

            // 1. Ensure Today's predictions exist (strictly once per EAT date, completely silent)
            var hadExistingToday = false
            generationMutex.withLock {
                val todayIso = today.toString()
                val existingToday = dao.getByDate(todayIso)
                if (existingToday.isEmpty()) {
                    generateDailyPredictionsLocked(today)
                } else {
                    hadExistingToday = true
                    if (forceRetryOnError) {
                        _uiState.update { it.copy(todayErrorMessage = null) }
                    }
                }
            }

            // 2. Sync actual live & final scores silently in background (never reloads UI or alters predictions)
            val nowMs = System.currentTimeMillis()
            if (!hadExistingToday || forceRetryOnError || (nowMs - lastBackgroundResultSyncMs) >= SILENT_RESULT_SYNC_INTERVAL_MS) {
                lastBackgroundResultSyncMs = nowMs
                syncActualResultsForDate(yesterday)
                syncActualResultsForDate(today)
            }
        }

    /**
     * Fast in-memory sync whenever SportsRepository emits fresh live/finished match scores.
     * Only updates actual result columns in Room; never touches original predictions.
     */
    suspend fun syncFromSnapshot(snapshot: SportsFeedSnapshot) = withContext(Dispatchers.IO) {
        val today = currentTodayEat()
        refreshActiveDate(today)
        val yesterday = today.minusDays(1)

        val snapshotEvents = (
            snapshot.liveNow +
                snapshot.upcomingToday +
                snapshot.finishedToday +
                snapshot.yesterdayGames
            ).filter { !it.isStaleCache }
            .associateBy { it.id }

        if (snapshotEvents.isEmpty()) return@withContext

        val nowMs = System.currentTimeMillis()
        for (date in listOf(today, yesterday)) {
            val stored = dao.getByDate(date.toString())
            for (entity in stored) {
                val live = snapshotEvents[entity.eventId] ?: continue
                updateEntityResultIfChanged(entity, live, nowMs)
            }
        }
    }

    /**
     * Fetches official ESPN results for [dateEat] and updates ONLY actual result columns
     * for saved predictions on that date.
     */
    suspend fun syncActualResultsForDate(dateEat: LocalDate) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val dateIso = dateEat.toString()
            val stored = dao.getByDate(dateIso)
            if (stored.isEmpty()) return@withLock

            // Skip network call if every saved match on this past date is already FINISHED with scores
            val isPastDate = dateEat.isBefore(currentTodayEat())
            val allFinalized = stored.all {
                it.actualStatus == EventStatus.FINISHED.name &&
                    it.actualHomeScore != null &&
                    it.actualAwayScore != null
            }
            if (isPastDate && allFinalized) return@withLock

            // Sync silently in the background without toggling visible loading indicators
            try {
                val fetchedResult = sportsRepository.fetchEventsForExactEatDate(dateEat)
                val fetchedById = fetchedResult.getOrNull()?.associateBy { it.id }.orEmpty()

                val snapshot = sportsRepository.snapshot.value
                val snapById = (
                    snapshot.liveNow +
                        snapshot.upcomingToday +
                        snapshot.finishedToday +
                        snapshot.yesterdayGames
                    ).filter { !it.isStaleCache }
                    .associateBy { it.id }

                val nowMs = System.currentTimeMillis()
                for (entity in stored) {
                    val latest = fetchedById[entity.eventId] ?: snapById[entity.eventId] ?: continue
                    updateEntityResultIfChanged(entity, latest, nowMs)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep settled predictions calm and undisturbed if background score sync fails
            }
        }
    }

    private suspend fun updateEntityResultIfChanged(
        entity: AiPredictionEntity,
        event: SportEvent,
        nowMs: Long
    ) {
        val newStatus = event.status.name
        val newDetail = event.statusDetail.ifBlank { event.clockDisplay.orEmpty() }
        val newHome = event.homeTeam?.score?.trim()?.toIntOrNull()
        val newAway = event.awayTeam?.score?.trim()?.toIntOrNull()

        val changed = entity.actualStatus != newStatus ||
            entity.actualStatusDetail != newDetail ||
            entity.actualHomeScore != newHome ||
            entity.actualAwayScore != newAway

        if (changed) {
            dao.updateActualResult(
                id = entity.id,
                actualStatus = newStatus,
                actualStatusDetail = newDetail,
                actualHomeScore = newHome,
                actualAwayScore = newAway,
                updatedAtEpochMs = nowMs
            )
        }
    }

    private suspend fun generateDailyPredictionsLocked(todayEat: LocalDate) {
        _uiState.update {
            it.copy(
                isGeneratingToday = true,
                todayErrorMessage = null
            )
        }

        try {
            val todayIso = todayEat.toString()

            // Gather real today fixtures from ESPN for exact EAT date
            val fetchedResult = sportsRepository.fetchEventsForExactEatDate(todayEat)
            val fetchedEvents = fetchedResult.getOrNull().orEmpty()

            // Merge with fresh snapshot today fixtures if needed
            val snap = sportsRepository.snapshot.value
            val snapToday = if (!snap.isStale) {
                (snap.upcomingToday + snap.liveNow + snap.finishedToday).filter { ev ->
                    ev.startTimeUtc.atZone(EAT_ZONE).toLocalDate() == todayEat
                }
            } else {
                emptyList()
            }

            val allTodayRealEvents = (fetchedEvents + snapToday)
                .filter { it.homeTeam != null && it.awayTeam != null }
                .distinctBy { it.id }

            if (allTodayRealEvents.isEmpty()) {
                if (fetchedResult.isFailure) {
                    _uiState.update {
                        it.copy(
                            todayErrorMessage = "Unable to load today's football fixtures. Check your connection and try again."
                        )
                    }
                }
                return
            }

            // Strictly lock pre-match predictions BEFORE matches begin
            val preMatchCandidates = selectTopDailyFixtures(allTodayRealEvents)
            if (preMatchCandidates.isEmpty()) {
                // Real matches existed today, but all have already kicked off / finished.
                // Never invent fake matches or retroactively predict finished games.
                return
            }

            // Enrich selected matches with real ESPN recent form, standings, and head-to-head
            val enriched = enrichMatchesWithEspnContext(preMatchCandidates)

            // Run Gemini AI prediction in deterministic batches (max 10 per call -> crisp JSON)
            val generatedAtMs = System.currentTimeMillis()
            val batches = enriched.chunked(AI_BATCH_SIZE)
            var savedCount = 0

            for ((batchIdx, batch) in batches.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (batchIdx > 0) {
                    delay(BATCH_PACING_DELAY_MS)
                }
                val parsedBatch = generateBatchWithGemini(batch)
                val byEventId = parsedBatch.associateBy { it.eventId }
                val batchEntities = ArrayList<AiPredictionEntity>(batch.size)

                for (ctx in batch) {
                    val aiPick = byEventId[ctx.event.id] ?: continue
                    batchEntities.add(
                        buildEntity(
                            todayIso = todayIso,
                            ctx = ctx,
                            ai = aiPick,
                            generatedAtMs = generatedAtMs
                        )
                    )
                }
                if (batchEntities.isNotEmpty()) {
                    dao.insertAllIgnore(batchEntities)
                    savedCount += batchEntities.size
                    _uiState.update { it.copy(todayErrorMessage = null) }
                }
            }

            if (savedCount == 0) {
                _uiState.update {
                    it.copy(
                        todayErrorMessage = "Predictions are temporarily unavailable. Please try again shortly."
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Daily AI prediction generation failed: ${e.message}", e)
            _uiState.update {
                it.copy(
                    todayErrorMessage = "Unable to load today's predictions right now."
                )
            }
        } finally {
            _uiState.update { it.copy(isGeneratingToday = false) }
        }
    }

    /**
     * Deterministically selects up to [MAX_DAILY_MATCHES] (20) real upcoming fixtures
     * ordered by competition prestige, data completeness (known ESPN league slug),
     * kickoff time, and eventId so every user receives the exact same daily slate.
     */
    internal fun selectTopDailyFixtures(events: List<SportEvent>): List<SportEvent> {
        val upcoming = events.filter {
            it.status == EventStatus.UPCOMING &&
                it.homeTeam != null &&
                it.awayTeam != null
        }

        val sorted = upcoming.sortedWith(
            compareBy<SportEvent>(
                { LeaguePriority.rankOf(it.competitionName) },
                { if (!it.leagueSlug.isNullOrBlank()) 0 else 1 },
                { it.startTimeUtc.toEpochMilli() },
                { it.id }
            )
        )
        return sorted.take(MAX_DAILY_MATCHES)
    }

    private data class EnrichedMatchContext(
        val event: SportEvent,
        val priorityRank: Int,
        val homeForm: List<StoredFormEntry>,
        val awayForm: List<StoredFormEntry>,
        val headToHead: List<StoredH2HMatch>,
        val homeStandingLine: String?,
        val awayStandingLine: String?
    )

    private suspend fun enrichMatchesWithEspnContext(
        events: List<SportEvent>
    ): List<EnrichedMatchContext> = coroutineScope {
        val gate = Semaphore(ENRICH_CONCURRENCY)
        events.mapIndexed { idx, event ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val summary = withTimeoutOrNull(PER_MATCH_CONTEXT_TIMEOUT_MS) {
                        sportsRepository.fetchMatchSummary(event, forceRefresh = false).getOrNull()
                    }
                    toEnrichedContext(event = event, priorityRank = idx, summary = summary)
                }
            }
        }.awaitAll()
    }

    private fun toEnrichedContext(
        event: SportEvent,
        priorityRank: Int,
        summary: MatchSummaryDetails?
    ): EnrichedMatchContext {
        val homeForm = extractFormEntries(summary?.homeForm)
        val awayForm = extractFormEntries(summary?.awayForm)
        val h2h = summary?.headToHead.orEmpty().take(5).map { item ->
            StoredH2HMatch(
                homeTeam = item.homeTeamName,
                awayTeam = item.awayTeamName,
                homeScore = item.homeScore,
                awayScore = item.awayScore,
                competition = item.competitionName,
                dateLabel = item.dateLabel
            )
        }

        val allRows = summary?.standingsGroups.orEmpty().flatMap { it.rows }
        val homeId = event.homeTeam?.id
        val awayId = event.awayTeam?.id
        val homeRow = allRows.firstOrNull { row ->
            (homeId != null && row.teamId == homeId) ||
                row.teamName.equals(event.homeTeam?.name, ignoreCase = true)
        }
        val awayRow = allRows.firstOrNull { row ->
            (awayId != null && row.teamId == awayId) ||
                row.teamName.equals(event.awayTeam?.name, ignoreCase = true)
        }

        val homeStandingLine = homeRow?.let {
            "Pos ${it.rank} | P:${it.played} W:${it.wins} D:${it.draws ?: "0"} L:${it.losses} GF:${it.goalsFor ?: "-"} GA:${it.goalsAgainst ?: "-"} GD:${it.goalDiff ?: "-"} Pts:${it.points}"
        }
        val awayStandingLine = awayRow?.let {
            "Pos ${it.rank} | P:${it.played} W:${it.wins} D:${it.draws ?: "0"} L:${it.losses} GF:${it.goalsFor ?: "-"} GA:${it.goalsAgainst ?: "-"} GD:${it.goalDiff ?: "-"} Pts:${it.points}"
        }

        return EnrichedMatchContext(
            event = event,
            priorityRank = priorityRank,
            homeForm = homeForm,
            awayForm = awayForm,
            headToHead = h2h,
            homeStandingLine = homeStandingLine,
            awayStandingLine = awayStandingLine
        )
    }

    private fun extractFormEntries(form: TeamFormSummary?): List<StoredFormEntry> {
        if (form == null) return emptyList()
        if (form.recentMatches.isNotEmpty()) {
            return form.recentMatches.take(5).map { m ->
                StoredFormEntry(
                    result = m.result.uppercase(Locale.US).take(1),
                    opponent = m.opponentShortName.ifBlank { m.opponentName },
                    score = m.score,
                    isHome = m.isHome,
                    dateLabel = m.dateLabel
                )
            }
        }
        return form.fallbackFormLetters.take(5).map { letter ->
            StoredFormEntry(
                result = letter.uppercase(Locale.US).take(1),
                opponent = "",
                score = "",
                isHome = true,
                dateLabel = null
            )
        }
    }

    private data class RawAiPrediction(
        val eventId: String,
        val predictedWinner: PredictedWinner,
        val predictedHomeGoals: Int,
        val predictedAwayGoals: Int,
        val homeWinProb: Int,
        val drawProb: Int,
        val awayWinProb: Int,
        val bttsYesProb: Int,
        val over15Prob: Int,
        val over25Prob: Int,
        val over35Prob: Int,
        val confidencePercent: Int,
        val analysisText: String
    )

    private suspend fun generateBatchWithGemini(
        batch: List<EnrichedMatchContext>
    ): List<RawAiPrediction> {
        val prompt = buildBatchPrompt(batch)
        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        return parsePredictionsJson(rawJson, batch.map { it.event.id }.toSet())
    }

    private fun buildBatchPrompt(batch: List<EnrichedMatchContext>): String = buildString {
        appendLine("Analyze the following ${batch.size} real upcoming football matches and return one structured JSON prediction per eventId.")
        appendLine("Base probabilities strictly on real team strength, competition context, standings, recent form, and head-to-head provided below.")
        appendLine()
        for (ctx in batch) {
            val ev = ctx.event
            val home = ev.homeTeam ?: continue
            val away = ev.awayTeam ?: continue
            val kickoffEat = ev.startTimeUtc.atZone(EAT_ZONE).format(KICKOFF_FORMATTER)

            appendLine("MATCH eventId=${ev.id}")
            appendLine("  Competition: ${ev.competitionName}")
            appendLine("  Fixture: ${home.name} (Home) vs ${away.name} (Away)")
            appendLine("  Kickoff (EAT): $kickoffEat")
            if (!ctx.homeStandingLine.isNullOrBlank()) {
                appendLine("  Home Standing: ${ctx.homeStandingLine}")
            }
            if (!ctx.awayStandingLine.isNullOrBlank()) {
                appendLine("  Away Standing: ${ctx.awayStandingLine}")
            }
            if (ctx.homeForm.isNotEmpty()) {
                val formStr = ctx.homeForm.joinToString(", ") { f ->
                    if (f.opponent.isNotBlank() && f.score.isNotBlank()) "${f.result}(${f.score} vs ${f.opponent})" else f.result
                }
                appendLine("  Home Recent Form: $formStr")
            } else {
                appendLine("  Home Recent Form: Unavailable")
            }
            if (ctx.awayForm.isNotEmpty()) {
                val formStr = ctx.awayForm.joinToString(", ") { f ->
                    if (f.opponent.isNotBlank() && f.score.isNotBlank()) "${f.result}(${f.score} vs ${f.opponent})" else f.result
                }
                appendLine("  Away Recent Form: $formStr")
            } else {
                appendLine("  Away Recent Form: Unavailable")
            }
            if (ctx.headToHead.isNotEmpty()) {
                val h2hStr = ctx.headToHead.joinToString("; ") { h ->
                    "${h.homeTeam} ${h.homeScore}-${h.awayScore} ${h.awayTeam}"
                }
                appendLine("  Head-to-Head: $h2hStr")
            } else {
                appendLine("  Head-to-Head: Unavailable")
            }
            appendLine()
        }
    }

    private fun parsePredictionsJson(
        rawJson: String,
        allowedEventIds: Set<String>
    ): List<RawAiPrediction> {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = runCatching { json.parseToJsonElement(cleaned) as? JsonObject }.getOrNull()
            ?: return emptyList()
        val array = root["predictions"] as? JsonArray ?: return emptyList()
        val out = ArrayList<RawAiPrediction>(array.size)

        for (el in array) {
            val obj = el as? JsonObject ?: continue
            val eventId = (obj["eventId"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (eventId.isBlank() || eventId !in allowedEventIds) continue

            val rawHomeProb = ((obj["homeWinProb"] as? JsonPrimitive)?.intOrNull ?: 40).coerceIn(5, 90)
            val rawDrawProb = ((obj["drawProb"] as? JsonPrimitive)?.intOrNull ?: 25).coerceIn(5, 80)
            val rawAwayProb = ((obj["awayWinProb"] as? JsonPrimitive)?.intOrNull ?: 35).coerceIn(5, 90)

            val (normHome, normDraw, normAway) = normalizeTriple(rawHomeProb, rawDrawProb, rawAwayProb)

            val rawWinnerStr = (obj["predictedWinner"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val winner = when {
                rawWinnerStr.equals("HOME", ignoreCase = true) -> PredictedWinner.HOME
                rawWinnerStr.equals("DRAW", ignoreCase = true) -> PredictedWinner.DRAW
                rawWinnerStr.equals("AWAY", ignoreCase = true) -> PredictedWinner.AWAY
                normHome >= normDraw && normHome >= normAway -> PredictedWinner.HOME
                normAway >= normDraw && normAway > normHome -> PredictedWinner.AWAY
                else -> PredictedWinner.DRAW
            }

            var predHomeGoals = ((obj["predictedHomeGoals"] as? JsonPrimitive)?.intOrNull ?: 1).coerceIn(0, 6)
            var predAwayGoals = ((obj["predictedAwayGoals"] as? JsonPrimitive)?.intOrNull ?: 1).coerceIn(0, 6)

            // Guarantee exact score aligns cleanly with predictedWinner
            when (winner) {
                PredictedWinner.HOME -> if (predHomeGoals <= predAwayGoals) {
                    predHomeGoals = (predAwayGoals + 1).coerceAtMost(5)
                }
                PredictedWinner.AWAY -> if (predAwayGoals <= predHomeGoals) {
                    predAwayGoals = (predHomeGoals + 1).coerceAtMost(5)
                }
                PredictedWinner.DRAW -> {
                    val avg = ((predHomeGoals + predAwayGoals) / 2.0).roundToInt().coerceIn(0, 3)
                    predHomeGoals = avg
                    predAwayGoals = avg
                }
            }

            val bttsYes = ((obj["bttsYesProb"] as? JsonPrimitive)?.intOrNull ?: 52).coerceIn(10, 90)
            val over15 = ((obj["over15Prob"] as? JsonPrimitive)?.intOrNull ?: 72).coerceIn(20, 95)
            val over25 = ((obj["over25Prob"] as? JsonPrimitive)?.intOrNull ?: 52).coerceIn(10, over15)
            val over35 = ((obj["over35Prob"] as? JsonPrimitive)?.intOrNull ?: 28).coerceIn(5, over25)

            val confidence = ((obj["confidencePercent"] as? JsonPrimitive)?.intOrNull
                ?: maxOf(normHome, normDraw, normAway).coerceIn(48, 86))
                .coerceIn(40, 95)

            val analysis = (obj["analysisText"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                .ifBlank {
                    "Statistical projection based on competition profile, current form, and expected goal distribution."
                }

            out.add(
                RawAiPrediction(
                    eventId = eventId,
                    predictedWinner = winner,
                    predictedHomeGoals = predHomeGoals,
                    predictedAwayGoals = predAwayGoals,
                    homeWinProb = normHome,
                    drawProb = normDraw,
                    awayWinProb = normAway,
                    bttsYesProb = bttsYes,
                    over15Prob = over15,
                    over25Prob = over25,
                    over35Prob = over35,
                    confidencePercent = confidence,
                    analysisText = analysis
                )
            )
        }
        return out
    }

    private fun buildEntity(
        todayIso: String,
        ctx: EnrichedMatchContext,
        ai: RawAiPrediction,
        generatedAtMs: Long
    ): AiPredictionEntity {
        val ev = ctx.event
        val home = ev.homeTeam!!
        val away = ev.awayTeam!!
        return AiPredictionEntity(
            id = "${todayIso}_${ev.id}",
            predictionDateEat = todayIso,
            eventId = ev.id,
            leagueSlug = ev.leagueSlug,
            competitionName = ev.competitionName,
            homeTeamId = home.id,
            homeTeamName = home.name,
            homeTeamShortName = home.shortName.ifBlank { home.name },
            homeTeamLogoUrl = home.logoUrl,
            awayTeamId = away.id,
            awayTeamName = away.name,
            awayTeamShortName = away.shortName.ifBlank { away.name },
            awayTeamLogoUrl = away.logoUrl,
            kickoffEpochMs = ev.startTimeUtc.toEpochMilli(),
            generatedAtEpochMs = generatedAtMs,
            predictedWinner = ai.predictedWinner.wireValue,
            predictedHomeGoals = ai.predictedHomeGoals,
            predictedAwayGoals = ai.predictedAwayGoals,
            homeWinProb = ai.homeWinProb,
            drawProb = ai.drawProb,
            awayWinProb = ai.awayWinProb,
            bttsYesProb = ai.bttsYesProb,
            bttsNoProb = 100 - ai.bttsYesProb,
            over15Prob = ai.over15Prob,
            under15Prob = 100 - ai.over15Prob,
            over25Prob = ai.over25Prob,
            under25Prob = 100 - ai.over25Prob,
            over35Prob = ai.over35Prob,
            under35Prob = 100 - ai.over35Prob,
            confidencePercent = ai.confidencePercent,
            homeFormJson = PredictionJsonCodec.encodeForm(ctx.homeForm),
            awayFormJson = PredictionJsonCodec.encodeForm(ctx.awayForm),
            h2hSummaryJson = PredictionJsonCodec.encodeH2H(ctx.headToHead),
            analysisText = ai.analysisText,
            priorityScore = ctx.priorityRank,
            actualStatus = ev.status.name,
            actualStatusDetail = ev.statusDetail,
            actualHomeScore = home.score?.trim()?.toIntOrNull(),
            actualAwayScore = away.score?.trim()?.toIntOrNull(),
            resultUpdatedAtEpochMs = null
        )
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error (${e.message}); falling back to gemini-3.5-flash-lite")
        }

        delay(RETRY_BACKOFF_FIRST_MS)
        currentCoroutineContext().ensureActive()

        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            delay(RETRY_BACKOFF_SECOND_MS)
            currentCoroutineContext().ensureActive()
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Fallback model hit transient error (${e.message}); retrying once after backoff")
            delay(RETRY_BACKOFF_SECOND_MS)
            currentCoroutineContext().ensureActive()
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        val message = e.message.orEmpty().lowercase(Locale.US)
        if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException || e is UnknownException) {
            return true
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun refreshActiveDate(today: LocalDate) {
        if (_activeTodayEat.value != today) {
            _activeTodayEat.value = today
        }
        _uiState.update {
            it.copy(
                todayDateEat = today.toString(),
                yesterdayDateEat = today.minusDays(1).toString()
            )
        }
    }

    companion object {
        private const val TAG = "AiPredictionRepository"
        val EAT_ZONE: ZoneId = ZoneId.of("Africa/Addis_Ababa")
        private val KICKOFF_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

        const val MIN_DAILY_MATCHES = 3
        const val MAX_DAILY_MATCHES = 20
        private const val AI_BATCH_SIZE = 10
        private const val ENRICH_CONCURRENCY = 4
        private const val PER_MATCH_CONTEXT_TIMEOUT_MS = 4_000L
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val RETRY_BACKOFF_FIRST_MS = 1_200L
        private const val RETRY_BACKOFF_SECOND_MS = 2_500L
        private const val BATCH_PACING_DELAY_MS = 800L
        private const val SILENT_RESULT_SYNC_INTERVAL_MS = 180_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
            "try again"
        )

        fun currentTodayEat(): LocalDate = LocalDate.now(EAT_ZONE)

        internal fun normalizeTriple(a: Int, b: Int, c: Int): Triple<Int, Int, Int> {
            val sum = (a + b + c).coerceAtLeast(1)
            val normA = ((a * 100.0) / sum).roundToInt().coerceIn(1, 98)
            val normB = ((b * 100.0) / sum).roundToInt().coerceIn(1, 98 - normA)
            val normC = (100 - normA - normB).coerceAtLeast(1)
            return Triple(normA, normB, normC)
        }
    }
}
