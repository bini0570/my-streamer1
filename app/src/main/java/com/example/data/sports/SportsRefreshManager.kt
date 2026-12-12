package com.example.data.sports

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Manages active-screen-only adaptive periodic polling (tightens to 15s during live games,
 * 25s near kickoff, relaxes to 60s when idle), calendar midnight rollover,
 * and automatic refresh on network reconnection.
 */
class SportsRefreshManager(
    context: Context,
    private val repository: SportsRepository
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private var pollingJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastObservedDate: String = SportsDateFilter.todayEthiopianDate().toString()

    fun startPolling(
        scope: CoroutineScope,
        intervalSecondsProvider: () -> Int,
        zoneProvider: () -> java.time.ZoneId = { java.time.ZoneId.systemDefault() }
    ) {
        if (pollingJob?.isActive == true) return
        stopPolling()

        pollingJob = scope.launch {
            val zone = zoneProvider()
            repository.updateZone(zone)
            repository.loadTodayCacheIfPresent()
            lastObservedDate = SportsDateFilter.todayInZone(zone).toString()
            if (!repository.hasFreshSnapshotWithin(10_000L)) {
                repository.refresh(forceShowLoading = repository.snapshot.value.fetchedAtEpochMs == null)
            }

            while (isActive) {
                val baseIntervalSec = intervalSecondsProvider().coerceIn(15, 60)
                val snap = repository.snapshot.value
                val intervalSec = computeAdaptiveIntervalSeconds(
                    baseIntervalSec = baseIntervalSec,
                    liveCount = snap.liveNow.size,
                    nextKickoffInMinutes = findMinutesUntilNextKickoff(snap.upcomingToday)
                )
                // Check date rollover in 5s slices so midnight transitions refresh promptly
                var elapsed = 0
                while (elapsed < intervalSec && isActive) {
                    val step = minOf(5, intervalSec - elapsed)
                    delay(step * 1000L)
                    elapsed += step
                    val currentZone = zoneProvider()
                    repository.updateZone(currentZone)
                    val currentDate = SportsDateFilter.todayInZone(currentZone).toString()
                    if (currentDate != lastObservedDate) {
                        lastObservedDate = currentDate
                        break
                    }
                }
                if (isActive) {
                    repository.refresh(forceShowLoading = false)
                }
            }
        }

        registerNetworkReconnectCallback(scope)
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        unregisterNetworkCallback()
    }

    private fun registerNetworkReconnectCallback(scope: CoroutineScope) {
        val cm = connectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var hadLoss = false
            override fun onLost(network: Network) {
                hadLoss = true
            }

            override fun onAvailable(network: Network) {
                if (hadLoss || repository.snapshot.value.isStale || repository.snapshot.value.errorMessage != null) {
                    hadLoss = false
                    scope.launch { repository.refresh(forceShowLoading = false) }
                }
            }
        }
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
        }
    }

    private fun unregisterNetworkCallback() {
        val callback = networkCallback ?: return
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
        networkCallback = null
    }

    companion object {
        internal const val LIVE_POLL_INTERVAL_SECONDS = 15
        internal const val NEAR_KICKOFF_POLL_INTERVAL_SECONDS = 25
        internal const val IDLE_POLL_INTERVAL_SECONDS = 60
        private const val NEAR_KICKOFF_LOOKAHEAD_MINUTES = 15L
        private const val NEAR_KICKOFF_GRACE_PAST_MINUTES = -5L

        internal fun findMinutesUntilNextKickoff(
            upcomingEvents: List<SportEvent>,
            nowEpochMs: Long = Instant.now().toEpochMilli()
        ): Long? {
            if (upcomingEvents.isEmpty()) return null
            var closestMinutes: Long? = null
            for (ev in upcomingEvents) {
                val deltaMin = (ev.startTimeUtc.toEpochMilli() - nowEpochMs) / 60_000L
                if (deltaMin >= NEAR_KICKOFF_GRACE_PAST_MINUTES) {
                    if (closestMinutes == null || deltaMin < closestMinutes) {
                        closestMinutes = deltaMin
                    }
                }
            }
            return closestMinutes
        }

        internal fun computeAdaptiveIntervalSeconds(
            baseIntervalSec: Int,
            liveCount: Int,
            nextKickoffInMinutes: Long?
        ): Int {
            val clampedBase = baseIntervalSec.coerceIn(LIVE_POLL_INTERVAL_SECONDS, IDLE_POLL_INTERVAL_SECONDS)
            return when {
                liveCount > 0 -> minOf(clampedBase, LIVE_POLL_INTERVAL_SECONDS)
                nextKickoffInMinutes != null &&
                    nextKickoffInMinutes in NEAR_KICKOFF_GRACE_PAST_MINUTES..NEAR_KICKOFF_LOOKAHEAD_MINUTES ->
                    minOf(clampedBase, NEAR_KICKOFF_POLL_INTERVAL_SECONDS)
                else -> maxOf(clampedBase, IDLE_POLL_INTERVAL_SECONDS)
            }
        }
    }
}
