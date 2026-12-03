package com.waterall.ui

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Unit test verifying lightweight preference persistence and Law 3 quantization invariants.
 */
class UserPreferencesTest {

    private class InMemoryPreferenceStorage : PreferenceStorage {
        private val stringMap = mutableMapOf<String, String>()
        private val intMap = mutableMapOf<String, Int>()

        override fun getString(key: String, defaultValue: String): String =
            stringMap[key] ?: defaultValue

        override fun putString(key: String, value: String) {
            stringMap[key] = value
        }

        override fun getInt(key: String, defaultValue: Int): Int =
            intMap[key] ?: defaultValue

        override fun putInt(key: String, value: Int) {
            intMap[key] = value
        }
    }

    private lateinit var storage: InMemoryPreferenceStorage
    private lateinit var preferences: UserPreferences

    @Before
    fun setUp() {
        storage = InMemoryPreferenceStorage()
        preferences = UserPreferences(storage)
    }

    @Test
    fun testDefaultValuesMatchSpecification() {
        assertEquals(UserPreferences.DEFAULT_ZONE_ID, preferences.selectedZoneId)
        assertEquals(0, preferences.drums200LCount)
        assertEquals(0, preferences.tanks1000LCount)
        assertEquals(0, preferences.gallons20LCount)
        assertEquals(0.0, preferences.fillPercentage, 0.001)
        assertEquals(0.0, preferences.dailyConsumption, 0.001)
        assertEquals(0, preferences.adultCount)
        assertEquals(0, preferences.childrenCount)
        assertEquals(0, preferences.petCount)
        assertEquals(false, preferences.isDarkMode)
        assertEquals(0, preferences.getReports().size)
    }

    @Test
    fun testPersistAndRetrieveZone() {
        preferences.selectedZoneId = "brgy7"
        assertEquals("brgy7", preferences.selectedZoneId)
    }

    @Test
    fun testPersistAndRetrieveContainerCounts() {
        preferences.saveContainerCounts(drums = 5, tanks = 2, gallons = 10)
        assertEquals(5, preferences.drums200LCount)
        assertEquals(2, preferences.tanks1000LCount)
        assertEquals(10, preferences.gallons20LCount)
    }

    @Test
    fun testNonNegativeContainerClampingPerLaw3() {
        preferences.drums200LCount = -3
        preferences.tanks1000LCount = -1
        preferences.gallons20LCount = -10

        assertEquals(0, preferences.drums200LCount)
        assertEquals(0, preferences.tanks1000LCount)
        assertEquals(0, preferences.gallons20LCount)
    }

    @Test
    fun testPersistAndRetrieveFillPercentage() {
        preferences.fillPercentage = 75.0
        assertEquals(75.0, preferences.fillPercentage, 0.001)

        preferences.fillPercentage = 150.0
        assertEquals(100.0, preferences.fillPercentage, 0.001)

        preferences.fillPercentage = -20.0
        assertEquals(0.0, preferences.fillPercentage, 0.001)
    }

    @Test
    fun testPersistAndRetrieveDailyConsumption() {
        preferences.dailyConsumption = 120.5
        assertEquals(120.5, preferences.dailyConsumption, 0.001)

        preferences.dailyConsumption = -50.0
        assertEquals(0.0, preferences.dailyConsumption, 0.001)
    }

    @Test
    fun testPersistAndRetrieveDarkModeDefaultsToLight() {
        assertEquals(false, preferences.isDarkMode)

        preferences.isDarkMode = true
        assertEquals(true, preferences.isDarkMode)

        preferences.isDarkMode = false
        assertEquals(false, preferences.isDarkMode)
    }

    @Test
    fun testPersistAndClampHouseholdMemberCounts() {
        preferences.saveHouseholdCounts(adults = 2, children = 3, pets = 1)
        assertEquals(2, preferences.adultCount)
        assertEquals(3, preferences.childrenCount)
        assertEquals(1, preferences.petCount)

        preferences.saveHouseholdCounts(adults = -1, children = -2, pets = -3)
        assertEquals(0, preferences.adultCount)
        assertEquals(0, preferences.childrenCount)
        assertEquals(0, preferences.petCount)
    }

    @Test
    fun testPersistAndRetrieveReports() {
        val now = 1_700_000_000_000L
        val reports = listOf(
            com.waterall.domain.model.GroundTruthReport(
                id = "rep-1",
                zoneId = "brgy4",
                zoneName = "Zone 4",
                status = com.waterall.domain.model.TapFlowStatus.RUNNING,
                notes = "Good flow",
                timestamp = now - 5000L
            ),
            com.waterall.domain.model.GroundTruthReport(
                id = "rep-2",
                zoneId = "brgy1",
                zoneName = "Zone 1",
                status = com.waterall.domain.model.TapFlowStatus.DRY,
                notes = "No water\nMain pipe shut",
                timestamp = now - 2000L
            )
        )

        preferences.saveReports(reports)
        val loaded = preferences.getReports()

        assertEquals(2, loaded.size)
        assertEquals("rep-1", loaded[0].id)
        assertEquals("brgy4", loaded[0].zoneId)
        assertEquals(com.waterall.domain.model.TapFlowStatus.RUNNING, loaded[0].status)
        assertEquals("Good flow", loaded[0].notes)
        assertEquals(now - 5000L, loaded[0].timestamp)

        assertEquals("rep-2", loaded[1].id)
        assertEquals("brgy1", loaded[1].zoneId)
        assertEquals(com.waterall.domain.model.TapFlowStatus.DRY, loaded[1].status)
        assertEquals("No water Main pipe shut", loaded[1].notes)
        assertEquals(now - 2000L, loaded[1].timestamp)
    }

    @Test
    fun testPersistedReportsKeepReporterUidWithAndWithoutNotes() {
        val now = System.currentTimeMillis() - 5000L
        val status = com.waterall.domain.model.TapFlowStatus.DRY
        val reports = listOf(
            com.waterall.domain.model.GroundTruthReport("rep-a", "brgy4", "Zone 4", status, "Dry tap", now, "user-a"),
            com.waterall.domain.model.GroundTruthReport("rep-b", "brgy4", "Zone 4", status, "", now, "user-b")
        )

        preferences.saveReports(reports)

        assertEquals(reports, preferences.getReports())
    }

    @Test
    fun testPersistAndRetrieveReportsWithCarriageReturnsAndTabs() {
        val now = 1_700_000_000_000L
        val reports = listOf(
            com.waterall.domain.model.GroundTruthReport(
                id = "rep-cr-1",
                zoneId = "brgy4",
                zoneName = "Zone 4",
                status = com.waterall.domain.model.TapFlowStatus.RUNNING,
                notes = "Line 1\rLine 2\r\nLine 3\tTabbed detail",
                timestamp = now - 3000L
            ),
            com.waterall.domain.model.GroundTruthReport(
                id = "rep-cr-2",
                zoneId = "brgy7",
                zoneName = "Zone 7",
                status = com.waterall.domain.model.TapFlowStatus.LOW_PRESSURE,
                notes = "Second report\r\nWith carriage returns\rand tabs\there",
                timestamp = now - 1000L
            )
        )

        preferences.saveReports(reports)
        val loaded = preferences.getReports()

        assertEquals(2, loaded.size)
        assertEquals("rep-cr-1", loaded[0].id)
        assertEquals("Line 1 Line 2 Line 3 Tabbed detail", loaded[0].notes)
        assertEquals("rep-cr-2", loaded[1].id)
        assertEquals("Second report With carriage returns and tabs here", loaded[1].notes)
    }

    @Test
    fun testLegacyReportWithCarriageReturnInStorageDoesNotCorruptSubsequentLines() {
        val pastTime1 = System.currentTimeMillis() - 5000L
        val pastTime2 = System.currentTimeMillis() - 2000L

        // A legacy report serialized with a carriage return inside the note, followed by another report
        val rawSerialized = "rep-legacy\tbrgy4\tZone 4\tRUNNING\t$pastTime1\tFirst line\rSecond line\n" +
                "rep-next\tbrgy1\tZone 1\tDRY\t$pastTime2\tNext report valid"
        storage.putString(UserPreferences.KEY_SUBMITTED_REPORTS, rawSerialized)

        val loaded = preferences.getReports()
        assertEquals(2, loaded.size)
        assertEquals("rep-legacy", loaded[0].id)
        assertEquals("rep-next", loaded[1].id)
    }

    @Test
    fun testSkippingFutureSkewedReportsWhenClockShiftsBackward() {
        val now = System.currentTimeMillis()
        val futureTime = now + 100_000L // 100s in the future (e.g. clock stepped backward)
        val pastTime = now - 10_000L

        // Store two reports: one valid past report, one future-skewed report
        val rawSerialized = "rep-future\tbrgy4\tZone 4\tRUNNING\t$futureTime\tFuture note\n" +
                "rep-valid\tbrgy1\tZone 1\tDRY\t$pastTime\tValid note"
        storage.putString(UserPreferences.KEY_SUBMITTED_REPORTS, rawSerialized)

        // getReports should not throw IllegalArgumentException, and should skip the future report
        val loaded = preferences.getReports()
        assertEquals(1, loaded.size)
        assertEquals("rep-valid", loaded[0].id)
        assertEquals("brgy1", loaded[0].zoneId)
        assertEquals(com.waterall.domain.model.TapFlowStatus.DRY, loaded[0].status)
    }

    @Test
    fun testSkippingCorruptedOrInvalidStoredReports() {
        val pastTime = System.currentTimeMillis() - 5000L
        // One entry with blank zoneId (violates Law 4), one valid entry
        val rawSerialized = "rep-blank-zone\t   \tBlank Zone\tRUNNING\t$pastTime\tNote\n" +
                "rep-valid\tbrgy4\tZone 4\tRUNNING\t$pastTime\tValid"
        storage.putString(UserPreferences.KEY_SUBMITTED_REPORTS, rawSerialized)

        val loaded = preferences.getReports()
        assertEquals(1, loaded.size)
        assertEquals("rep-valid", loaded[0].id)
    }

    @Test
    fun testMixedValidAndInvalidEntriesSkippedGracefully() {
        val now = System.currentTimeMillis()
        val futureTime = now + 50_000L
        val pastTime1 = now - 60_000L
        val pastTime2 = now - 120_000L

        val raw = listOf(
            "rep-1\tbrgy4\tZone 4\tRUNNING\t$pastTime1\tFirst valid",
            "rep-future\tbrgy4\tZone 4\tDRY\t$futureTime\tFuture skew",
            "rep-corrupt\t\t\tINVALID_STATUS\tnot-a-number\tMalformed",
            "rep-blank-zone\t  \tBlank Zone\tLOW_PRESSURE\t$pastTime1\tBlank",
            "rep-2\tbrgy1\tZone 1\tLOW_PRESSURE\t$pastTime2\tSecond valid"
        ).joinToString("\n")

        storage.putString(UserPreferences.KEY_SUBMITTED_REPORTS, raw)

        val loaded = preferences.getReports()
        assertEquals(2, loaded.size)
        assertEquals("rep-1", loaded[0].id)
        assertEquals("rep-2", loaded[1].id)
    }
}
