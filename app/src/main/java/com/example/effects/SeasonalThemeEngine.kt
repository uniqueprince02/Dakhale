package com.example.effects

import android.content.Context
import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import com.example.model.SeasonScheduleMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

@Serializable
data class FestivalCalendarEntry(
    val id: String,
    val name: String,
    val name_kn: String = "",
    val name_hi: String = "",
    val festivalDate: String,
    val startDate: String,
    val endDate: String,
    val priority: Int = 20,
    val category: String = "festival",
    val themeId: String,
    val moreFestivalsOnly: Boolean = false
)

@Serializable
data class FestivalCalendarDocument(
    val version: Int = 1,
    val startYear: Int = 2026,
    val endYear: Int = 2035,
    val festivals: List<FestivalCalendarEntry> = emptyList()
)

interface ClockProvider {
    fun today(): LocalDate
    fun currentHour(): Int
    fun currentTimeMillis(): Long = System.currentTimeMillis()
}

object SystemClockProvider : ClockProvider {
    override fun today(): LocalDate = LocalDate.now()
    override fun currentHour(): Int = LocalDateTime.now().hour
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
}

data class ResolvedHomeTheme(
    val theme: SeasonalTheme?,
    val calendarEntry: FestivalCalendarEntry? = null,
    val greetingText: String? = null,
    val isPreview: Boolean = false
)

class FestivalCalendarRepository(
    private val entries: List<FestivalCalendarEntry>
) {
    fun allEntries(): List<FestivalCalendarEntry> = entries

    fun activeEntriesOn(date: LocalDate): List<FestivalCalendarEntry> {
        val targetIso = date.toString()
        return entries.filter { entry ->
            targetIso >= entry.startDate && targetIso <= entry.endDate
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile
        private var cachedFromAssets: FestivalCalendarRepository? = null

        fun fromJsonString(rawJson: String): FestivalCalendarRepository {
            val doc = runCatching {
                json.decodeFromString<FestivalCalendarDocument>(rawJson)
            }.getOrDefault(FestivalCalendarDocument())
            return FestivalCalendarRepository(doc.festivals)
        }

        fun fromInputStream(stream: InputStream): FestivalCalendarRepository =
            stream.bufferedReader(Charsets.UTF_8).use { fromJsonString(it.readText()) }

        fun fromAssets(context: Context): FestivalCalendarRepository {
            cachedFromAssets?.let { return it }
            val loaded = runCatching {
                context.assets.open("festivals.json").use { fromInputStream(it) }
            }.getOrElse { FestivalCalendarRepository(emptyList()) }
            cachedFromAssets = loaded
            return loaded
        }
    }
}

object SeasonalThemeEngine {

    /** Active automatic Home card effects run for up to 3 hours per calendar day. */
    const val DAILY_EFFECT_DURATION_MS: Long = 3L * 60L * 60L * 1000L

    fun isWithinDailyWindow(
        activeDate: LocalDate,
        windowDateIso: String,
        windowStartEpochMs: Long,
        nowEpochMs: Long,
        durationMs: Long = DAILY_EFFECT_DURATION_MS
    ): Boolean {
        val targetIso = activeDate.toString()
        if (windowDateIso.isBlank() || windowDateIso != targetIso || windowStartEpochMs <= 0L || nowEpochMs <= 0L) {
            return true
        }
        if (nowEpochMs < windowStartEpochMs) {
            return true
        }
        return (nowEpochMs - windowStartEpochMs) < durationMs
    }

    /**
     * Northern Hemisphere India meteorological/traditional seasons:
     * - Spring / Vasant: Feb 15 – Apr 14
     * - Summer / Grishma: Apr 15 – Jun 14
     * - Monsoon / Varsha: Jun 15 – Sep 14
     * - Autumn / Sharad: Sep 15 – Nov 14
     * - Winter / Hemant-Shishir: Nov 15 – Feb 14
     */
    fun resolveSeasonTheme(date: LocalDate): SeasonalTheme {
        val m = date.monthValue
        val d = date.dayOfMonth
        val md = m * 100 + d
        val themeId = when {
            md in 215..414 -> "season_spring"
            md in 415..614 -> "season_summer"
            md in 615..914 -> "season_monsoon"
            md in 915..1114 -> "season_autumn"
            else -> "season_winter"
        }
        return requireNotNull(SeasonalThemeCatalog.findById(themeId))
    }

    /**
     * Resolves the active season theme according to the user's configured schedule:
     * - CALENDAR: Meteorological/traditional calendar seasons (default).
     * - ROTATE_DAILY: Cycles smoothly through Winter → Summer → Monsoon → Autumn each day.
     * - ROTATE_HOURLY: Cycles smoothly through Winter → Summer → Monsoon → Autumn each hour.
     */
    fun resolveSeasonTheme(
        date: LocalDate,
        hourOfDay: Int,
        scheduleMode: SeasonScheduleMode
    ): SeasonalTheme {
        if (scheduleMode == SeasonScheduleMode.CALENDAR) {
            return resolveSeasonTheme(date)
        }
        val fourSeasons = SeasonId.entries
        val index = when (scheduleMode) {
            SeasonScheduleMode.ROTATE_DAILY -> Math.floorMod(date.toEpochDay(), fourSeasons.size.toLong()).toInt()
            SeasonScheduleMode.ROTATE_HOURLY -> Math.floorMod(hourOfDay, fourSeasons.size)
            SeasonScheduleMode.CALENDAR -> 0
        }
        return requireNotNull(SeasonalThemeCatalog.findById(fourSeasons[index].themeId))
    }

    fun resolveTheme(
        date: LocalDate,
        hourOfDay: Int,
        settings: AppSettings,
        calendarRepository: FestivalCalendarRepository,
        previewThemeId: String? = null,
        languageCode: String = Locale.getDefault().language,
        windowDateIso: String = "",
        windowStartEpochMs: Long = 0L,
        nowEpochMs: Long = 0L
    ): ResolvedHomeTheme {
        if (!previewThemeId.isNullOrBlank()) {
            val previewTheme = SeasonalThemeCatalog.findById(previewThemeId)
            if (previewTheme != null) {
                val greeting = buildGreeting(previewTheme, settings, null, languageCode)
                return ResolvedHomeTheme(
                    theme = previewTheme,
                    calendarEntry = null,
                    greetingText = greeting,
                    isPreview = true
                )
            }
        }

        if (settings.homeEffectMode == HomeEffectMode.OFF) {
            return ResolvedHomeTheme(theme = null)
        }

        if (settings.homeEffectMode == HomeEffectMode.PINNED) {
            val pinned = SeasonalThemeCatalog.findById(settings.homePinnedThemeId)
            if (pinned != null) {
                return ResolvedHomeTheme(
                    theme = pinned,
                    calendarEntry = null,
                    greetingText = buildGreeting(pinned, settings, null, languageCode),
                    isPreview = false
                )
            }
        }

        // AUTO mode: limit calendar effect visibility to a few hours per day so it does not keep running all day
        if (!isWithinDailyWindow(date, windowDateIso, windowStartEpochMs, nowEpochMs)) {
            return ResolvedHomeTheme(theme = null)
        }

        val activeToday = calendarRepository.activeEntriesOn(date)
            .filter { entry ->
                val isNational = entry.category.equals("national", ignoreCase = true)
                when {
                    isNational -> settings.homeEffectNationalDaysEnabled
                    entry.moreFestivalsOnly ->
                        settings.homeEffectFestivalsEnabled && settings.homeEffectMoreFestivalsEnabled
                    else -> settings.homeEffectFestivalsEnabled
                }
            }
            .filter { SeasonalThemeCatalog.findById(it.themeId) != null }

        if (activeToday.isNotEmpty()) {
            // Tier priority: festival (2) > national (1)
            val maxCategoryTier = activeToday.maxOf { entryTier(it) }
            val topTierEntries = activeToday.filter { entryTier(it) == maxCategoryTier }

            // Among top tier, if any festival is on its exact peak day today, focus on exact-day matches first
            val dateIso = date.toString()
            val exactDayEntries = topTierEntries.filter { it.festivalDate == dateIso }
            val pool = exactDayEntries.ifEmpty { topTierEntries }
                .sortedWith(compareByDescending<FestivalCalendarEntry> { it.priority }.thenBy { it.id })

            val highestPriority = pool.first().priority
            val highestPriorityPool = pool.filter { it.priority == highestPriority }

            val pickedIndex = if (highestPriorityPool.size == 1) {
                0
            } else {
                Math.floorMod(hourOfDay, highestPriorityPool.size)
            }
            val chosenEntry = highestPriorityPool[pickedIndex]
            val chosenTheme = SeasonalThemeCatalog.findById(chosenEntry.themeId)
            if (chosenTheme != null) {
                return ResolvedHomeTheme(
                    theme = chosenTheme,
                    calendarEntry = chosenEntry,
                    greetingText = buildGreeting(chosenTheme, settings, chosenEntry, languageCode),
                    isPreview = false
                )
            }
        }

        // Annual August 1st Developer Birthday celebration (works every year including beyond 2035)
        if (settings.homeEffectFestivalsEnabled && date.monthValue == 8 && date.dayOfMonth == 1) {
            val devBday = SeasonalThemeCatalog.findById("developer_birthday")
            if (devBday != null) {
                return ResolvedHomeTheme(
                    theme = devBday,
                    calendarEntry = null,
                    greetingText = buildGreeting(devBday, settings, null, languageCode),
                    isPreview = false
                )
            }
        }

        if (!settings.homeEffectSeasonsEnabled) {
            return ResolvedHomeTheme(theme = null)
        }

        val seasonTheme = resolveSeasonTheme(date, hourOfDay, settings.homeSeasonScheduleMode)
        return ResolvedHomeTheme(
            theme = seasonTheme,
            calendarEntry = null,
            greetingText = null,
            isPreview = false
        )
    }

    private fun entryTier(entry: FestivalCalendarEntry): Int =
        if (entry.category.equals("national", ignoreCase = true)) 1 else 2

    private fun buildGreeting(
        theme: SeasonalTheme,
        settings: AppSettings,
        entry: FestivalCalendarEntry?,
        languageCode: String
    ): String? {
        if (!settings.homeEffectGreetingEnabled) return null
        if (theme.category == ThemeCategory.SEASON) return null
        val localizedThemeGreeting = theme.greetingForLanguage(languageCode)
        if (localizedThemeGreeting.isNotBlank()) return localizedThemeGreeting
        val lang = languageCode.lowercase().substringBefore('-').substringBefore('_')
        return when (lang) {
            "kn" -> entry?.name_kn?.ifBlank { entry.name }
            "hi" -> entry?.name_hi?.ifBlank { entry.name }
            else -> entry?.name
        }?.takeIf { it.isNotBlank() }
    }
}
