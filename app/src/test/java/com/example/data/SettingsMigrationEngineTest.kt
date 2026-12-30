package com.example.data

import com.example.model.CompressionMode
import com.example.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsMigrationEngineTest {

    @Test
    fun migrateRawSettings_upgradesV1PreservingUserPrefsAndUnknownKeys() {
        val legacyJson = """
            {
              "themeMode": "DARK",
              "defaultCompression": "STRONG",
              "askFileNameBeforeSaving": false,
              "watermarkScansAndCollages": false,
              "customFuturePluginFlag": "keep_me_safe"
            }
        """.trimIndent()

        val result = SettingsMigrationEngine.migrateRawSettings(legacyJson)
        assertTrue(result.didMigrate)
        assertEquals(1, result.migratedFromVersion)
        assertEquals(SettingsMigrationEngine.CURRENT_SCHEMA_VERSION, result.settings.schemaVersion)
        assertEquals(ThemeMode.DARK, result.settings.themeMode)
        assertEquals(CompressionMode.STRONG, result.settings.defaultCompression)
        assertFalse(result.settings.askFileNameBeforeSaving)
        assertFalse(result.settings.watermarkScansAndCollages)
        assertTrue(result.settings.autoCheckUpdatesOnLaunch)
        assertTrue(result.settings.downloadUpdatesOnWifiOnly)
        assertFalse(result.settings.scannerUseGoogleScanner)
        assertFalse(result.settings.hasSeenGoogleScannerDisclosure)
        assertEquals("AUTO", result.settings.scannerLastCategoryMode)
        assertEquals("AUTO_ENHANCE", result.settings.scannerLastFilterType)
        assertEquals("OFF", result.settings.scannerLastFlashMode)
        assertFalse(result.settings.scannerAutoCaptureEnabled)

        val reEncoded = SettingsMigrationEngine.encodePreservingUnknownKeys(
            settings = result.settings.copy(autoCheckUpdatesOnLaunch = true),
            existingRawJson = result.migratedRawJson
        )
        assertTrue(reEncoded.contains("\"customFuturePluginFlag\":\"keep_me_safe\""))
        assertTrue(reEncoded.contains("\"autoCheckUpdatesOnLaunch\":true"))
        assertFalse(result.settings.hasChosenScannerEngine)
        assertTrue(result.settings.backgroundUpdateCheckEnabled)
        assertTrue(result.settings.backgroundUpdateWifiOnly)
        assertTrue(result.settings.showUpdateBubbleOnHome)

        val v11UserOff = """
            {
              "schemaVersion": 11,
              "autoCheckUpdatesOnLaunch": false,
              "backgroundUpdateCheckEnabled": false,
              "downloadUpdatesOnWifiOnly": false,
              "backgroundUpdateWifiOnly": false,
              "showUpdateBubbleOnHome": false
            }
        """.trimIndent()
        val persisted = SettingsMigrationEngine.migrateRawSettings(v11UserOff)
        assertFalse(persisted.didMigrate)
        assertFalse(persisted.settings.autoCheckUpdatesOnLaunch)
        assertFalse(persisted.settings.backgroundUpdateCheckEnabled)
        assertFalse(persisted.settings.downloadUpdatesOnWifiOnly)
        assertFalse(persisted.settings.showUpdateBubbleOnHome)
    }

    @Test
    fun migrateRawSettings_v7ToV8SetsHasChosenScannerEngineBasedOnPriorGoogleUsage() {
        val freshV7Json = """
            {
              "schemaVersion": 7,
              "scannerUseGoogleScanner": false,
              "hasSeenGoogleScannerDisclosure": false
            }
        """.trimIndent()
        val freshResult = SettingsMigrationEngine.migrateRawSettings(freshV7Json)
        assertTrue(freshResult.didMigrate)
        assertEquals(SettingsMigrationEngine.CURRENT_SCHEMA_VERSION, freshResult.settings.schemaVersion)
        assertFalse(freshResult.settings.hasChosenScannerEngine)

        val googleV7Json = """
            {
              "schemaVersion": 7,
              "scannerUseGoogleScanner": true,
              "hasSeenGoogleScannerDisclosure": true
            }
        """.trimIndent()
        val googleResult = SettingsMigrationEngine.migrateRawSettings(googleV7Json)
        assertTrue(googleResult.didMigrate)
        assertEquals(SettingsMigrationEngine.CURRENT_SCHEMA_VERSION, googleResult.settings.schemaVersion)
        assertTrue(googleResult.settings.hasChosenScannerEngine)
    }

    @Test
    fun migrateRawSettings_v8ToV9SetsHomeCardEffectsDefaults() {
        val v8Json = """
            {
              "schemaVersion": 8,
              "themeMode": "LIGHT",
              "hasChosenScannerEngine": true
            }
        """.trimIndent()
        val result = SettingsMigrationEngine.migrateRawSettings(v8Json)
        assertTrue(result.didMigrate)
        assertEquals(SettingsMigrationEngine.CURRENT_SCHEMA_VERSION, result.settings.schemaVersion)
        assertEquals(ThemeMode.LIGHT, result.settings.themeMode)
        assertEquals(com.example.model.HomeEffectMode.AUTO, result.settings.homeEffectMode)
        assertTrue(result.settings.homeEffectSeasonsEnabled)
        assertTrue(result.settings.homeEffectNationalDaysEnabled)
        assertTrue(result.settings.homeEffectFestivalsEnabled)
        assertFalse(result.settings.homeEffectMoreFestivalsEnabled)
        assertTrue(result.settings.homeEffectGreetingEnabled)
        assertEquals(com.example.model.HomeEffectQuality.AUTO, result.settings.homeEffectQuality)
    }

    @Test
    fun appSettings_newUserDefaultsRequirePostPermissionScannerEngineChoice() {
        val defaults = com.example.model.AppSettings()
        assertFalse(defaults.hasChosenScannerEngine)
        assertFalse(defaults.scannerUseGoogleScanner)
        assertFalse(defaults.hasSeenGoogleScannerDisclosure)
    }
}
