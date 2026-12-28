package com.example.micronotes.data

import android.content.Context
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroPreset
import com.example.micronotes.model.PrinterCalibrationProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Stores only user presets, printer calibration profiles, cost-per-sheet, and last-used options.
 * Never persists any user PDF files or file names.
 */
class MicroNotesStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadLastConfig(): MicroNotesConfig {
        val raw = prefs.getString(KEY_LAST_CONFIG, null) ?: return MicroNotesConfig()
        return runCatching { json.decodeFromString<MicroNotesConfig>(raw) }.getOrDefault(MicroNotesConfig())
    }

    fun saveLastConfig(config: MicroNotesConfig) {
        runCatching {
            prefs.edit().putString(KEY_LAST_CONFIG, json.encodeToString(config)).apply()
        }
    }

    fun loadUserPresets(): List<MicroPreset> {
        val raw = prefs.getString(KEY_USER_PRESETS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<MicroPreset>>(raw) }.getOrDefault(emptyList())
    }

    fun saveUserPresets(presets: List<MicroPreset>) {
        runCatching {
            prefs.edit().putString(KEY_USER_PRESETS, json.encodeToString(presets)).apply()
        }
    }

    fun loadPrinterProfiles(): List<PrinterCalibrationProfile> {
        val raw = prefs.getString(KEY_PRINTER_PROFILES, null) ?: return listOf(PrinterCalibrationProfile())
        val decoded = runCatching { json.decodeFromString<List<PrinterCalibrationProfile>>(raw) }
            .getOrDefault(listOf(PrinterCalibrationProfile()))
        return decoded.ifEmpty { listOf(PrinterCalibrationProfile()) }
    }

    fun savePrinterProfiles(profiles: List<PrinterCalibrationProfile>) {
        runCatching {
            prefs.edit().putString(KEY_PRINTER_PROFILES, json.encodeToString(profiles)).apply()
        }
    }

    fun loadCostPerSheet(): Double {
        return prefs.getString(KEY_COST_PER_SHEET, null)?.toDoubleOrNull() ?: 0.0
    }

    fun saveCostPerSheet(cost: Double) {
        prefs.edit().putString(KEY_COST_PER_SHEET, cost.coerceAtLeast(0.0).toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "dakhale_micro_notes_prefs"
        private const val KEY_LAST_CONFIG = "last_config_json"
        private const val KEY_USER_PRESETS = "user_presets_json"
        private const val KEY_PRINTER_PROFILES = "printer_profiles_json"
        private const val KEY_COST_PER_SHEET = "cost_per_sheet"
    }
}
