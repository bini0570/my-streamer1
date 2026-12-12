package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.ai.AiChannelMapper
import com.example.data.epg.EpgRepository
import com.example.data.local.AppDatabase
import com.example.data.playlist.PlaylistRepository
import com.example.data.predictions.AiPredictionRepository
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.sports.PrecomputedCoverageRepository
import com.example.data.sports.SportsRefreshManager
import com.example.data.sports.SportsRepository
import com.example.data.sports.providers.CloudflareVerificationManager
import com.example.data.sports.providers.EspnScoreboardClient
import com.example.data.sports.providers.FootballProvider
import com.example.data.sports.providers.LiveSoccerTvClient
import com.example.notifications.KickoffReminderScheduler
import com.example.notifications.MatchEventNotificationTracker
import com.example.notifications.SportSkyNotificationManager
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    val notificationManager: SportSkyNotificationManager = SportSkyNotificationManager(application)
    val reminderScheduler: KickoffReminderScheduler = KickoffReminderScheduler(application)
    val matchNotificationTracker: MatchEventNotificationTracker = MatchEventNotificationTracker(
        context = application,
        notificationManager = notificationManager
    )

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            }
        )
        .connectionPool(okhttp3.ConnectionPool(16, 5, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    val imageHttpClient: OkHttpClient = httpClient.newBuilder()
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 10
            }
        )
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val database: AppDatabase = AppDatabase.getInstance(application)
    val preferencesRepository: AppPreferencesRepository = AppPreferencesRepository(application)
    val aiChannelMapper: AiChannelMapper = AiChannelMapper(application)
    val playlistRepository: PlaylistRepository = PlaylistRepository(
        database = database,
        httpClient = httpClient,
        context = application
    )

    private val espnClient = EspnScoreboardClient(httpClient)
    val cloudflareVerificationManager = CloudflareVerificationManager()
    private val liveSoccerTvClient = LiveSoccerTvClient(
        httpClient = httpClient,
        context = application,
        verificationManager = cloudflareVerificationManager
    )
    val precomputedCoverageRepository: PrecomputedCoverageRepository = PrecomputedCoverageRepository(
        context = application
    )
    val sportsRepository: SportsRepository = SportsRepository(
        context = application,
        providers = listOf(
            FootballProvider(espnClient)
        ),
        espnClient = espnClient,
        liveSoccerTvClient = liveSoccerTvClient,
        cloudflareVerificationManager = cloudflareVerificationManager,
        precomputedCoverageRepository = precomputedCoverageRepository
    )
    val sportsRefreshManager: SportsRefreshManager = SportsRefreshManager(
        context = application,
        repository = sportsRepository
    )
    val epgRepository: EpgRepository = EpgRepository(
        context = application,
        httpClient = httpClient
    )
    val aiPredictionRepository: AiPredictionRepository = AiPredictionRepository(
        dao = database.aiPredictionDao(),
        sportsRepository = sportsRepository
    )
}

class SportSkyApplication : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.imageHttpClient)
            .components {
                add(SvgDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(filesDir.resolve("permanent_icon_vault"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }
}
