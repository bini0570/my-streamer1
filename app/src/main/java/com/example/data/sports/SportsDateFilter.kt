package com.example.data.sports

import com.example.data.preferences.TimezoneMode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class FilteredSportsFeed(
    val yesterdayGames: List<SportEvent> = emptyList(),
    val liveNow: List<SportEvent>,
    val upcomingToday: List<SportEvent>,
    val incomingGames: List<SportEvent> = emptyList(),
    val finishedToday: List<SportEvent> = emptyList()
)

object SportsDateFilter {
    val ETHIOPIA_ZONE: ZoneId = ZoneId.of("Africa/Addis_Ababa")

    private val queryDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    private val localTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    private val dayAndTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm", Locale.US)

    private val shortDayTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE · HH:mm", Locale.US)

    private val dateBannerFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

    private val compactDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

    private val updatedTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

    fun resolveZone(mode: TimezoneMode): ZoneId = when (mode) {
        TimezoneMode.DEVICE -> ZoneId.systemDefault()
        TimezoneMode.ADDIS_ABABA -> ETHIOPIA_ZONE
    }

    fun zoneShortLabel(zone: ZoneId): String {
        if (zone == ETHIOPIA_ZONE) return "EAT"
        return runCatching {
            zone.getDisplayName(TextStyle.SHORT, Locale.US)
        }.getOrDefault(zone.id)
    }

    fun todayInZone(zone: ZoneId, clock: Clock = Clock.systemUTC()): LocalDate =
        LocalDate.now(clock.withZone(zone))

    fun todayEthiopianDate(clock: Clock = Clock.systemUTC()): LocalDate =
        LocalDate.now(clock.withZone(ETHIOPIA_ZONE))

    fun toEthiopianDateTime(utcInstant: Instant): ZonedDateTime =
        utcInstant.atZone(ETHIOPIA_ZONE)

    fun isOnEthiopianDate(utcInstant: Instant, targetDate: LocalDate): Boolean =
        toEthiopianDateTime(utcInstant).toLocalDate() == targetDate

    fun isOnDateInZone(utcInstant: Instant, targetDate: LocalDate, zone: ZoneId): Boolean =
        utcInstant.atZone(zone).toLocalDate() == targetDate

    /**
     * Query single-day YYYYMMDD endpoints (avoiding HTTP 400 from hyphenated ranges on
     * site.api.espn.com v2). Because ESPN indexes dates in US Eastern time, covering
     * today-2 through today+1 (and today+2 for Tomorrow hydration) guarantees complete
     * Yesterday, Today, and Tomorrow fixtures in every timezone.
     */
    fun espnSingleDateParams(todayDate: LocalDate, includeFutureDays: Boolean = true): List<String> =
        if (includeFutureDays) {
            listOf(
                todayDate.minusDays(2).format(queryDateFormatter),
                todayDate.minusDays(1).format(queryDateFormatter),
                todayDate.format(queryDateFormatter),
                todayDate.plusDays(1).format(queryDateFormatter),
                todayDate.plusDays(2).format(queryDateFormatter)
            )
        } else {
            listOf(
                todayDate.minusDays(2).format(queryDateFormatter),
                todayDate.minusDays(1).format(queryDateFormatter),
                todayDate.format(queryDateFormatter),
                todayDate.plusDays(1).format(queryDateFormatter)
            )
        }

    /**
     * Additional future date token beyond the initial (-2, -1, 0, +1) window so
     * cold-start hydration completes Tomorrow fixtures in eastern timezones without re-fetching.
     */
    fun espnFutureOnlyDateParams(todayDate: LocalDate): List<String> = listOf(
        todayDate.plusDays(2).format(queryDateFormatter)
    )

    /**
     * Minimal 2-day query window (today-1 and today in EST/EDT) for instant first paint
     * covering Today and Live fixtures across global timezones.
     */
    fun espnQuickTodayDateParams(todayDate: LocalDate): List<String> = listOf(
        todayDate.minusDays(1).format(queryDateFormatter),
        todayDate.format(queryDateFormatter)
    )

    fun formatEthiopianTime(utcInstant: Instant): String =
        "${toEthiopianDateTime(utcInstant).format(localTimeFormatter)} EAT"

    fun formatEthiopianDayAndTime(utcInstant: Instant): String =
        "${toEthiopianDateTime(utcInstant).format(dayAndTimeFormatter)} EAT"

    fun formatTime(utcInstant: Instant, zone: ZoneId, includeZoneSuffix: Boolean = false): String {
        val formatted = utcInstant.atZone(zone).format(localTimeFormatter)
        return if (includeZoneSuffix) "$formatted ${zoneShortLabel(zone)}" else formatted
    }

    fun formatCompactDayAndTime(utcInstant: Instant, zone: ZoneId): String =
        utcInstant.atZone(zone).format(shortDayTimeFormatter)

    fun formatDayAndTime(utcInstant: Instant, zone: ZoneId, includeZoneSuffix: Boolean = false): String {
        val formatted = utcInstant.atZone(zone).format(dayAndTimeFormatter)
        return if (includeZoneSuffix) "$formatted ${zoneShortLabel(zone)}" else formatted
    }

    fun formatDateBanner(date: LocalDate): String =
        date.format(dateBannerFormatter)

    fun formatCompactDate(date: LocalDate): String =
        date.format(compactDateFormatter)

    fun formatCurrentEthiopianClock(clock: Clock = Clock.systemUTC()): String =
        ZonedDateTime.now(clock.withZone(ETHIOPIA_ZONE)).format(updatedTimeFormatter)

    fun formatUpdatedClock(epochMs: Long, zone: ZoneId = ETHIOPIA_ZONE): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).format(updatedTimeFormatter)

    /**
     * Partitions events using the active timezone's local date and official provider status:
     * - yesterdayGames: all played/live/scheduled matches on yesterday's local date
     * - liveNow: confirmed LIVE events (never promoted from UPCOMING just by clock time)
     * - upcomingToday: UPCOMING events occurring on today's date
     * - finishedToday: FINISHED events occurring on today's date (always shown, never removed)
     * - incomingGames: matches scheduled on tomorrow's local date
     */
    fun filterForLiveCenter(
        events: List<SportEvent>,
        todayEat: LocalDate,
        sportFilter: SportType? = null,
        zone: ZoneId = ETHIOPIA_ZONE
    ): FilteredSportsFeed {
        val matchingSport = if (sportFilter == null) events else events.filter { it.sportType == sportFilter }
        val yesterdayDate = todayEat.minusDays(1)
        val tomorrowDate = todayEat.plusDays(1)

        val yesterdayGames = matchingSport
            .filter { event ->
                (event.status == EventStatus.FINISHED ||
                    event.status == EventStatus.LIVE ||
                    event.status == EventStatus.UPCOMING) &&
                    isOnDateInZone(event.startTimeUtc, yesterdayDate, zone)
            }
            .sortedWith(compareByDescending<SportEvent> { it.startTimeUtc }.thenBy { it.sportType.ordinal })

        val live = matchingSport
            .filter { event ->
                event.status == EventStatus.LIVE &&
                    !event.startTimeUtc.atZone(zone).toLocalDate().isBefore(yesterdayDate)
            }
            .sortedWith(compareBy<SportEvent> { it.sportType.ordinal }.thenBy { it.startTimeUtc })

        val upcomingToday = matchingSport
            .filter { event ->
                event.status == EventStatus.UPCOMING &&
                    isOnDateInZone(event.startTimeUtc, todayEat, zone)
            }
            .sortedWith(compareBy<SportEvent> { it.startTimeUtc }.thenBy { it.sportType.ordinal })

        val tomorrowGames = matchingSport
            .filter { event ->
                (event.status == EventStatus.UPCOMING ||
                    event.status == EventStatus.LIVE ||
                    event.status == EventStatus.FINISHED) &&
                    isOnDateInZone(event.startTimeUtc, tomorrowDate, zone)
            }
            .sortedWith(compareBy<SportEvent> { it.startTimeUtc }.thenBy { it.sportType.ordinal })

        val finishedToday = matchingSport
            .filter { event ->
                event.status == EventStatus.FINISHED &&
                    isOnDateInZone(event.startTimeUtc, todayEat, zone)
            }
            .sortedWith(compareByDescending<SportEvent> { it.startTimeUtc }.thenBy { it.sportType.ordinal })

        return FilteredSportsFeed(
            yesterdayGames = yesterdayGames,
            liveNow = live,
            upcomingToday = upcomingToday,
            incomingGames = tomorrowGames,
            finishedToday = finishedToday
        )
    }
}
