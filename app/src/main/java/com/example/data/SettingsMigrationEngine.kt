package com.example.data

import com.example.model.AppSettings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Versioned schema migration runner for Paperly user preferences.
 *
 * Key guarantees:
 * 1. Step-by-step upgrades never overwrite existing user choices.
 * 2. Unknown JSON keys (e.g., from newer app releases) are preserved rather than dropped.
 * 3. Newly introduced settings receive safe defaults without disturbing counters, recents, or stars.
 */
object SettingsMigrationEngine {

    const val CURRENT_SCHEMA_VERSION = 11

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    data class MigrationResult(
        val settings: AppSettings,
        val migratedRawJson: String,
        val migratedFromVersion: Int,
        val didMigrate: Boolean
    )

    fun migrateRawSettings(rawJson: String?): MigrationResult {
        if (rawJson.isNullOrBlank()) {
            val defaults = AppSettings(schemaVersion = CURRENT_SCHEMA_VERSION)
            return MigrationResult(
                settings = defaults,
                migratedRawJson = json.encodeToString(defaults),
                migratedFromVersion = CURRENT_SCHEMA_VERSION,
                didMigrate = false
            )
        }

        val parsedObj = runCatching {
            json.parseToJsonElement(rawJson).jsonObject
        }.getOrNull()

        if (parsedObj == null) {
            val defaults = AppSettings(schemaVersion = CURRENT_SCHEMA_VERSION)
            return MigrationResult(
                settings = defaults,
                migratedRawJson = json.encodeToString(defaults),
                migratedFromVersion = 0,
                didMigrate = true
            )
        }

        val originalVersion = runCatching {
            parsedObj["schemaVersion"]?.jsonPrimitive?.intOrNull
        }.getOrNull() ?: 1

        val mutable = parsedObj.toMutableMap()
        var currentVersion = originalVersion
        var didChange = false

        // v0 / v1 -> v2: Introduce schemaVersion + updater defaults while preserving all legacy fields
        if (currentVersion < 2) {
            mutable.putIfAbsent("composerPositionStepPx", JsonPrimitive(5))
            mutable.putIfAbsent("hasSeenPdfEditCoachMark", JsonPrimitive(false))
            mutable.putIfAbsent("lastHomeFilterCategory", JsonPrimitive("ALL"))
            mutable.putIfAbsent("autoCheckUpdatesOnLaunch", JsonPrimitive(false))
            mutable.putIfAbsent("downloadUpdatesOnWifiOnly", JsonPrimitive(true))
            mutable.putIfAbsent("lastUpdateCheckMs", JsonPrimitive(0L))
            mutable.putIfAbsent("lastSeenChangelogVersionCode", JsonPrimitive(0))
            mutable["schemaVersion"] = JsonPrimitive(2)
            currentVersion = 2
            didChange = true
        }

        // v2 -> v3: Add Home update speech bubble toggle defaulting to true
        if (currentVersion < 3) {
            mutable.putIfAbsent("showUpdateBubbleOnHome", JsonPrimitive(true))
            mutable["schemaVersion"] = JsonPrimitive(3)
            currentVersion = 3
            didChange = true
        }

        // v3 -> v4: Add privacy flag defaulting to true for protected PDFs in recents & screenshots
        if (currentVersion < 4) {
            mutable.putIfAbsent("hideProtectedPdfsInRecentsAndScreenshots", JsonPrimitive(true))
            mutable["schemaVersion"] = JsonPrimitive(4)
            currentVersion = 4
            didChange = true
        }

        // v4 -> v5: Add wallpaper color matching flag for update indicators defaulting to true
        if (currentVersion < 5) {
            mutable.putIfAbsent("matchWallpaperUpdateColors", JsonPrimitive(true))
            mutable["schemaVersion"] = JsonPrimitive(5)
            currentVersion = 5
            didChange = true
        }

        // v5 -> v6: Add scanner preferences (optional Google ML Kit scanner toggle off by default + last mode/filter/flash/auto-capture)
        if (currentVersion < 6) {
            mutable.putIfAbsent("scannerUseGoogleScanner", JsonPrimitive(false))
            mutable.putIfAbsent("scannerLastCategoryMode", JsonPrimitive("AUTO"))
            mutable.putIfAbsent("scannerLastFilterType", JsonPrimitive("AUTO_ENHANCE"))
            mutable.putIfAbsent("scannerLastFlashMode", JsonPrimitive("OFF"))
            mutable.putIfAbsent("scannerAutoCaptureEnabled", JsonPrimitive(false))
            mutable["schemaVersion"] = JsonPrimitive(6)
            currentVersion = 6
            didChange = true
        }

        // v6 -> v7: Add one-time Google scanner disclosure confirmation flag
        if (currentVersion < 7) {
            mutable.putIfAbsent("hasSeenGoogleScannerDisclosure", JsonPrimitive(false))
            mutable["schemaVersion"] = JsonPrimitive(7)
            currentVersion = 7
            didChange = true
        }

        // v7 -> v8: Track whether user has explicitly chosen scanner engine after camera permission
        if (currentVersion < 8) {
            val alreadyPickedGoogle = (mutable["scannerUseGoogleScanner"]?.jsonPrimitive?.content == "true") ||
                (mutable["hasSeenGoogleScannerDisclosure"]?.jsonPrimitive?.content == "true")
            mutable.putIfAbsent("hasChosenScannerEngine", JsonPrimitive(alreadyPickedGoogle))
            mutable["schemaVersion"] = JsonPrimitive(8)
            currentVersion = 8
            didChange = true
        }

        // v8 -> v9: Add automatic seasonal & festival Home card effects settings
        if (currentVersion < 9) {
            mutable.putIfAbsent("homeEffectMode", JsonPrimitive("AUTO"))
            mutable.putIfAbsent("homePinnedThemeId", JsonPrimitive(""))
            mutable.putIfAbsent("homeEffectSeasonsEnabled", JsonPrimitive(true))
            mutable.putIfAbsent("homeEffectNationalDaysEnabled", JsonPrimitive(true))
            mutable.putIfAbsent("homeEffectFestivalsEnabled", JsonPrimitive(true))
            mutable.putIfAbsent("homeEffectMoreFestivalsEnabled", JsonPrimitive(false))
            mutable.putIfAbsent("homeEffectGreetingEnabled", JsonPrimitive(true))
            mutable.putIfAbsent("homeEffectQuality", JsonPrimitive("AUTO"))
            mutable["schemaVersion"] = JsonPrimitive(9)
            currentVersion = 9
            didChange = true
        }

        // v9 -> v10: Add app notification preferences (default Off until user opts in)
        if (currentVersion < 10) {
            mutable.putIfAbsent("notificationsEnabled", JsonPrimitive(false))
            mutable.putIfAbsent("notificationsNewVersionEnabled", JsonPrimitive(true))
            mutable.putIfAbsent("notificationsWhatsNewEnabled", JsonPrimitive(true))
            mutable.putIfAbsent("notificationsFeatureTipsEnabled", JsonPrimitive(false))
            mutable.putIfAbsent("quietHoursStartMinute", JsonPrimitive(22 * 60))
            mutable.putIfAbsent("quietHoursEndMinute", JsonPrimitive(8 * 60))
            mutable.putIfAbsent("backgroundUpdateCheckEnabled", JsonPrimitive(false))
            mutable.putIfAbsent("backgroundUpdateIntervalHours", JsonPrimitive(12))
            mutable.putIfAbsent("backgroundUpdateWifiOnly", JsonPrimitive(true))
            mutable["schemaVersion"] = JsonPrimitive(10)
            currentVersion = 10
            didChange = true
        }

        // v10 -> v11: Turn on App Updates toggles once automatically starting from next update
        if (currentVersion < 11) {
            mutable["autoCheckUpdatesOnLaunch"] = JsonPrimitive(true)
            mutable["backgroundUpdateCheckEnabled"] = JsonPrimitive(true)
            mutable["downloadUpdatesOnWifiOnly"] = JsonPrimitive(true)
            mutable["backgroundUpdateWifiOnly"] = JsonPrimitive(true)
            mutable["showUpdateBubbleOnHome"] = JsonPrimitive(true)
            mutable["schemaVersion"] = JsonPrimitive(11)
            currentVersion = 11
            didChange = true
        }

        // Future step-by-step migrations go cleanly here (e.g., if (currentVersion < 12) { ... })
        val effectiveVersion = maxOf(currentVersion, CURRENT_SCHEMA_VERSION)
        val mergedJsonObj = JsonObject(mutable)
        val decoded = runCatching {
            json.decodeFromString<AppSettings>(mergedJsonObj.toString())
        }.getOrDefault(AppSettings(schemaVersion = effectiveVersion))

        // Clamp bounds cleanly without altering user intent
        val normalized = decoded.copy(
            schemaVersion = maxOf(decoded.schemaVersion, CURRENT_SCHEMA_VERSION),
            composerPositionStepPx = decoded.composerPositionStepPx.coerceIn(1, 30),
            quietHoursStartMinute = decoded.quietHoursStartMinute.coerceIn(0, 24 * 60 - 1),
            quietHoursEndMinute = decoded.quietHoursEndMinute.coerceIn(0, 24 * 60 - 1),
            backgroundUpdateIntervalHours = when (decoded.backgroundUpdateIntervalHours) {
                12, 24, 168 -> decoded.backgroundUpdateIntervalHours
                else -> decoded.backgroundUpdateIntervalHours.coerceIn(6, 168)
            }
        )

        val finalJson = mergePreservingUnknownKeys(
            settings = normalized,
            existingObj = mergedJsonObj
        )

        return MigrationResult(
            settings = normalized,
            migratedRawJson = finalJson.toString(),
            migratedFromVersion = originalVersion,
            didMigrate = didChange || originalVersion < CURRENT_SCHEMA_VERSION
        )
    }

    /**
     * Serializes updated [settings] back to JSON while preserving any unknown keys present
     * in [existingRawJson] so future-schema keys are never lost.
     */
    fun encodePreservingUnknownKeys(settings: AppSettings, existingRawJson: String?): String {
        val existingObj = if (!existingRawJson.isNullOrBlank()) {
            runCatching { json.parseToJsonElement(existingRawJson).jsonObject }.getOrNull()
        } else {
            null
        }
        val normalized = settings.copy(schemaVersion = maxOf(settings.schemaVersion, CURRENT_SCHEMA_VERSION))
        return mergePreservingUnknownKeys(normalized, existingObj).toString()
    }

    fun mergePreservingUnknownKeys(
        settings: AppSettings,
        existingObj: JsonObject?
    ): JsonObject {
        val freshObj = json.parseToJsonElement(json.encodeToString(settings)).jsonObject
        if (existingObj == null) return freshObj
        val combined = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>()
        // Keep existing keys first (including any unknown future keys)
        existingObj.forEach { (k, v) -> combined[k] = v }
        // Apply current AppSettings keys on top
        freshObj.forEach { (k, v) -> combined[k] = v }
        return JsonObject(combined)
    }
}
