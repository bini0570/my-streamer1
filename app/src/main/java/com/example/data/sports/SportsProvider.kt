package com.example.data.sports

import java.time.LocalDate

data class ProviderFetchResult(
    val sportType: SportType,
    val events: List<SportEvent>,
    val isSuccess: Boolean,
    val errorMessage: String? = null
)

interface SportsProvider {
    val sportType: SportType
    val providerName: String
    suspend fun fetchQuickTodayEvents(
        todayEat: LocalDate,
        onPartialEvents: (suspend (List<SportEvent>) -> Unit)? = null
    ): ProviderFetchResult? = null
    suspend fun fetchEventsForDate(
        todayEat: LocalDate,
        includeFutureDays: Boolean = true,
        futureOnly: Boolean = false
    ): ProviderFetchResult
}
