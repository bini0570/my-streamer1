package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entities.AiPredictionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AiPredictionDao {

    @Query(
        "SELECT * FROM ai_predictions WHERE predictionDateEat = :dateEat " +
            "ORDER BY priorityScore ASC, kickoffEpochMs ASC, eventId ASC"
    )
    fun observeByDate(dateEat: String): Flow<List<AiPredictionEntity>>

    @Query(
        "SELECT * FROM ai_predictions WHERE predictionDateEat = :dateEat " +
            "ORDER BY priorityScore ASC, kickoffEpochMs ASC, eventId ASC"
    )
    suspend fun getByDate(dateEat: String): List<AiPredictionEntity>

    @Query("SELECT * FROM ai_predictions WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<AiPredictionEntity?>

    @Query("SELECT * FROM ai_predictions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AiPredictionEntity?

    @Query("SELECT COUNT(*) FROM ai_predictions WHERE predictionDateEat = :dateEat")
    suspend fun countByDate(dateEat: String): Int

    /**
     * Uses IGNORE so previously locked predictions for the same EAT date & event
     * are NEVER overwritten or regenerated.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<AiPredictionEntity>)

    /**
     * Updates ONLY actual match status and scores. Never touches original prediction fields.
     */
    @Query(
        "UPDATE ai_predictions SET " +
            "actualStatus = :actualStatus, " +
            "actualStatusDetail = :actualStatusDetail, " +
            "actualHomeScore = :actualHomeScore, " +
            "actualAwayScore = :actualAwayScore, " +
            "resultUpdatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE id = :id"
    )
    suspend fun updateActualResult(
        id: String,
        actualStatus: String,
        actualStatusDetail: String,
        actualHomeScore: Int?,
        actualAwayScore: Int?,
        updatedAtEpochMs: Long
    )
}
