package com.waterall.ui

import android.content.Context
import android.content.SharedPreferences
import com.waterall.domain.model.GroundTruthReport
import com.waterall.domain.model.TapFlowStatus

/**
 * Abstraction for preference storage allowing pure JVM testing without Android SDK mocks.
 */
interface PreferenceStorage {
    fun getString(key: String, defaultValue: String): String
    fun putString(key: String, value: String)
    fun getInt(key: String, defaultValue: Int): Int
    fun putInt(key: String, value: Int)
}

/**
 * Android SharedPreferences implementation of [PreferenceStorage].
 */
class SharedPreferencesStorage(private val sharedPreferences: SharedPreferences) : PreferenceStorage {
    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    override fun getString(key: String, defaultValue: String): String =
        sharedPreferences.getString(key, defaultValue) ?: defaultValue

    override fun putString(key: String, value: String) {
        sharedPreferences.edit().putString(key, value).apply()
    }

    override fun getInt(key: String, defaultValue: Int): Int =
        sharedPreferences.getInt(key, defaultValue)

    override fun putInt(key: String, value: Int) {
        sharedPreferences.edit().putInt(key, value).apply()
    }

    companion object {
        const val PREFS_NAME = "waterall_user_preferences"
    }
}

/**
 * Lightweight persistence for user selections across app launches using SharedPreferences.
 * Retains container counts (enforcing Law 3 non-negative quantization) and selected Barangay zone.
 */
class UserPreferences(private val storage: PreferenceStorage) {

    constructor(context: Context) : this(SharedPreferencesStorage(context))

    var selectedZoneId: String
        get() = storage.getString(KEY_SELECTED_ZONE_ID, DEFAULT_ZONE_ID)
        set(value) = storage.putString(KEY_SELECTED_ZONE_ID, value)

    var drums200LCount: Int
        get() = storage.getInt(KEY_DRUMS_200L, DEFAULT_DRUMS)
        set(value) = storage.putInt(KEY_DRUMS_200L, maxOf(0, value))

    var tanks1000LCount: Int
        get() = storage.getInt(KEY_TANKS_1000L, DEFAULT_TANKS)
        set(value) = storage.putInt(KEY_TANKS_1000L, maxOf(0, value))

    var gallons20LCount: Int
        get() = storage.getInt(KEY_GALLONS_20L, DEFAULT_GALLONS)
        set(value) = storage.putInt(KEY_GALLONS_20L, maxOf(0, value))

    var fillPercentage: Double
        get() = storage.getString(KEY_FILL_PERCENTAGE, DEFAULT_FILL_PERCENTAGE.toString())
            .toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: DEFAULT_FILL_PERCENTAGE
        set(value) = storage.putString(KEY_FILL_PERCENTAGE, value.coerceIn(0.0, 100.0).toString())

    var dailyConsumption: Double
        get() = storage.getString(KEY_DAILY_CONSUMPTION, DEFAULT_DAILY_CONSUMPTION.toString())
            .toDoubleOrNull()?.coerceAtLeast(0.0) ?: DEFAULT_DAILY_CONSUMPTION
        set(value) = storage.putString(KEY_DAILY_CONSUMPTION, maxOf(0.0, value).toString())

    var adultCount: Int
        get() = storage.getInt(KEY_ADULT_COUNT, DEFAULT_MEMBER_COUNT).coerceAtLeast(0)
        set(value) = storage.putInt(KEY_ADULT_COUNT, maxOf(0, value))

    var childrenCount: Int
        get() = storage.getInt(KEY_CHILDREN_COUNT, DEFAULT_MEMBER_COUNT).coerceAtLeast(0)
        set(value) = storage.putInt(KEY_CHILDREN_COUNT, maxOf(0, value))

    var petCount: Int
        get() = storage.getInt(KEY_PET_COUNT, DEFAULT_MEMBER_COUNT).coerceAtLeast(0)
        set(value) = storage.putInt(KEY_PET_COUNT, maxOf(0, value))

    /**
     * Persists all household member counts simultaneously, clamping negatives to zero.
     */
    fun saveHouseholdCounts(adults: Int, children: Int, pets: Int) {
        adultCount = adults
        childrenCount = children
        petCount = pets
    }

    /**
     * Persists user's dark mode selection. Defaults to false (Light Mode) on fresh install.
     */
    var isDarkMode: Boolean
        get() = storage.getInt(KEY_DARK_MODE, if (DEFAULT_DARK_MODE) 1 else 0) != 0
        set(value) = storage.putInt(KEY_DARK_MODE, if (value) 1 else 0)

    /**
     * Persists all discrete container counts simultaneously enforcing Law 3 invariants.
     */
    fun saveContainerCounts(drums: Int, tanks: Int, gallons: Int) {
        drums200LCount = drums
        tanks1000LCount = tanks
        gallons20LCount = gallons
    }

    /**
     * Serializes submitted ground truth reports into preference storage.
     * Sanitizes tabs, newlines, and carriage returns to prevent line splitting and data truncation.
     */
    fun saveReports(reports: List<GroundTruthReport>) {
        val serialized = reports.joinToString("\n") { report ->
            val sanitizedNotes = report.notes
                .replace("\r\n", " ")
                .replace(Regex("[\r\n\t]"), " ")
            "${report.id}\t${report.zoneId}\t${report.zoneName}\t${report.status.name}\t${report.timestamp}\t$sanitizedNotes\t${report.uid}"
        }
        storage.putString(KEY_SUBMITTED_REPORTS, serialized)
    }

    /** Deserializes submitted ground truth reports from preference storage. */
    fun getReports(): List<GroundTruthReport> {
        val raw = storage.getString(KEY_SUBMITTED_REPORTS, "")
        if (raw.isBlank()) return emptyList()
        return raw.replace("\r\n", "\n").split("\n").mapNotNull { line ->
            val parts = line.takeIf { it.isNotBlank() }?.split("\t")?.takeIf { it.size >= 5 } ?: return@mapNotNull null
            val status = runCatching { TapFlowStatus.valueOf(parts[3]) }.getOrNull() ?: return@mapNotNull null
            val timestamp = parts[4].toLongOrNull() ?: return@mapNotNull null
            // Saved notes never contain tabs; entries written before uid existed have no 7th field
            val notes = parts.getOrElse(5) { "" }
            val uid = parts.getOrElse(6) { "" }
            runCatching { GroundTruthReport(parts[0], parts[1], parts[2], status, notes, timestamp, uid) }.getOrNull()
        }
    }

    companion object {
        const val KEY_SELECTED_ZONE_ID = "selected_zone_id"
        const val KEY_DRUMS_200L = "drums_200l_count"
        const val KEY_TANKS_1000L = "tanks_1000l_count"
        const val KEY_GALLONS_20L = "gallons_20l_count"
        const val KEY_FILL_PERCENTAGE = "fill_percentage"
        const val KEY_DAILY_CONSUMPTION = "daily_consumption"
        const val KEY_ADULT_COUNT = "household_adults_count"
        const val KEY_CHILDREN_COUNT = "household_children_count"
        const val KEY_PET_COUNT = "household_pets_count"
        const val KEY_SUBMITTED_REPORTS = "submitted_reports"
        const val KEY_DARK_MODE = "dark_mode"

        const val DEFAULT_ZONE_ID = "brgy4"
        const val DEFAULT_DRUMS = 0
        const val DEFAULT_TANKS = 0
        const val DEFAULT_GALLONS = 0
        const val DEFAULT_FILL_PERCENTAGE = 0.0
        const val DEFAULT_DAILY_CONSUMPTION = 0.0
        const val DEFAULT_MEMBER_COUNT = 0
        const val DEFAULT_DARK_MODE = false
    }
}
