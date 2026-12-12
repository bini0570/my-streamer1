package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.entities.AiPredictionEntity
import com.example.data.local.entities.ChannelEntity
import com.example.data.local.entities.PlaylistEntity

@Database(
    entities = [
        PlaylistEntity::class,
        ChannelEntity::class,
        AiPredictionEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun channelDao(): ChannelDao
    abstract fun aiPredictionDao(): AiPredictionDao

    companion object {
        const val DB_NAME = "sportsky_channels.db"

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_predictions` (
                        `id` TEXT NOT NULL,
                        `predictionDateEat` TEXT NOT NULL,
                        `eventId` TEXT NOT NULL,
                        `leagueSlug` TEXT,
                        `competitionName` TEXT NOT NULL,
                        `homeTeamId` TEXT,
                        `homeTeamName` TEXT NOT NULL,
                        `homeTeamShortName` TEXT NOT NULL,
                        `homeTeamLogoUrl` TEXT,
                        `awayTeamId` TEXT,
                        `awayTeamName` TEXT NOT NULL,
                        `awayTeamShortName` TEXT NOT NULL,
                        `awayTeamLogoUrl` TEXT,
                        `kickoffEpochMs` INTEGER NOT NULL,
                        `generatedAtEpochMs` INTEGER NOT NULL,
                        `predictedWinner` TEXT NOT NULL,
                        `predictedHomeGoals` INTEGER NOT NULL,
                        `predictedAwayGoals` INTEGER NOT NULL,
                        `homeWinProb` INTEGER NOT NULL,
                        `drawProb` INTEGER NOT NULL,
                        `awayWinProb` INTEGER NOT NULL,
                        `bttsYesProb` INTEGER NOT NULL,
                        `bttsNoProb` INTEGER NOT NULL,
                        `over15Prob` INTEGER NOT NULL,
                        `under15Prob` INTEGER NOT NULL,
                        `over25Prob` INTEGER NOT NULL,
                        `under25Prob` INTEGER NOT NULL,
                        `over35Prob` INTEGER NOT NULL,
                        `under35Prob` INTEGER NOT NULL,
                        `confidencePercent` INTEGER NOT NULL,
                        `homeFormJson` TEXT NOT NULL,
                        `awayFormJson` TEXT NOT NULL,
                        `h2hSummaryJson` TEXT NOT NULL,
                        `analysisText` TEXT NOT NULL,
                        `priorityScore` INTEGER NOT NULL,
                        `actualStatus` TEXT NOT NULL,
                        `actualStatusDetail` TEXT NOT NULL,
                        `actualHomeScore` INTEGER,
                        `actualAwayScore` INTEGER,
                        `resultUpdatedAtEpochMs` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ai_predictions_predictionDateEat` ON `ai_predictions` (`predictionDateEat`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ai_predictions_eventId` ON `ai_predictions` (`eventId`)"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
