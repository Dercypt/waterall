package com.waterall.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.waterall.data.FirebaseAuthRepository
import com.waterall.data.FirestoreReportRepository
import com.waterall.domain.calculator.HouseholdUsageCalculator
import com.waterall.domain.model.AuthUser
import com.waterall.domain.model.BarangayZone
import com.waterall.domain.model.GroundTruthReport
import com.waterall.domain.model.SupplyWindow
import com.waterall.domain.model.TapFlowStatus
import com.waterall.domain.repository.AuthRepository
import com.waterall.domain.repository.InMemoryReportRepository
import com.waterall.domain.repository.ReportRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.DayOfWeek

/**
 * Top-level application navigation tabs.
 */
enum class Tab {
    CALENDAR,
    RESERVES,
    REPORT
}

/**
 * ViewModel managing UI state, container inventories, custom supply-hour overrides, and the crowdsourced
 * report repository across Activity configuration changes (e.g. screen rotation).
 */
class MainViewModel(
    val reportRepository: ReportRepository = FirestoreReportRepository(),
    val authRepository: AuthRepository = FirebaseAuthRepository(),
    initialZone: BarangayZone = DEFAULT_ZONES[0],
    initialFillPercentage: Double = 0.0,
    initialDailyConsumption: Double = 0.0,
    initialTab: Tab = Tab.CALENDAR,
    initialDrums200L: Int = 0,
    initialTanks1000L: Int = 0,
    initialGallons20L: Int = 0,
    initialCustomSupplyHours: Double? = null
) : ViewModel() {

    /**
     * Tracks whether this ViewModel instance has been hydrated with persistent user preferences.
     * Survives configuration changes in ViewModelStore, but resets to false on brand-new instantiation
     * (e.g. initial launch or process death recreation), ensuring UserPreferences always restores data.
     */
    var isInitialized: Boolean = false

    private val _selectedZone = MutableStateFlow(initialZone)
    val selectedZone: StateFlow<BarangayZone> = _selectedZone.asStateFlow()

    private val _selectedFillPercentage = MutableStateFlow(initialFillPercentage)
    val selectedFillPercentage: StateFlow<Double> = _selectedFillPercentage.asStateFlow()

    private val _dailyConsumption = MutableStateFlow(initialDailyConsumption)
    val dailyConsumption: StateFlow<Double> = _dailyConsumption.asStateFlow()

    private val _currentTab = MutableStateFlow(initialTab)
    val currentTab: StateFlow<Tab> = _currentTab.asStateFlow()

    private val _drums200L = MutableStateFlow(initialDrums200L.coerceAtLeast(0))
    val drums200L: StateFlow<Int> = _drums200L.asStateFlow()

    private val _tanks1000L = MutableStateFlow(initialTanks1000L.coerceAtLeast(0))
    val tanks1000L: StateFlow<Int> = _tanks1000L.asStateFlow()

    private val _gallons20L = MutableStateFlow(initialGallons20L.coerceAtLeast(0))
    val gallons20L: StateFlow<Int> = _gallons20L.asStateFlow()

    private val _adultCount = MutableStateFlow(0)
    val adultCount: StateFlow<Int> = _adultCount.asStateFlow()

    private val _childrenCount = MutableStateFlow(0)
    val childrenCount: StateFlow<Int> = _childrenCount.asStateFlow()

    private val _petCount = MutableStateFlow(0)
    val petCount: StateFlow<Int> = _petCount.asStateFlow()

    private val _customSupplyHours = MutableStateFlow(initialCustomSupplyHours?.coerceAtLeast(0.0))
    val customSupplyHours: StateFlow<Double?> = _customSupplyHours.asStateFlow()

    val reportSyncVersion: StateFlow<Long> =
        (reportRepository as? FirestoreReportRepository)?.syncVersion ?: MutableStateFlow(0L).asStateFlow()

    val currentUser: StateFlow<AuthUser?> = authRepository.currentUser

    /** Builds a report for the selected zone, attributed to the signed-in user. */
    fun createReport(status: TapFlowStatus, notes: String): GroundTruthReport {
        val zone = selectedZone.value
        return GroundTruthReport(
            id = GroundTruthReport.newId(),
            zoneId = zone.id,
            zoneName = zone.name,
            status = status,
            notes = notes,
            uid = currentUser.value?.uid.orEmpty()
        )
    }

    fun signOut() {
        authRepository.signOut()
    }

    fun startReportSync() {
        (reportRepository as? FirestoreReportRepository)?.startListening()
    }

    override fun onCleared() {
        super.onCleared()
        (reportRepository as? FirestoreReportRepository)?.stopListening()
    }

    fun setSelectedZone(zone: BarangayZone) { _selectedZone.value = zone }

    fun setSelectedFillPercentage(percentage: Double) { _selectedFillPercentage.value = percentage.coerceIn(0.0, 100.0) }

    fun setDailyConsumption(consumption: Double) { _dailyConsumption.value = consumption.coerceAtLeast(0.0) }

    fun setCurrentTab(tab: Tab) { _currentTab.value = tab }

    fun setDrums200L(count: Int) { _drums200L.value = maxOf(0, count) }

    fun setTanks1000L(count: Int) { _tanks1000L.value = maxOf(0, count) }

    fun setGallons20L(count: Int) { _gallons20L.value = maxOf(0, count) }

    fun setContainerCounts(drums: Int, tanks: Int, gallons: Int) {
        setDrums200L(drums)
        setTanks1000L(tanks)
        setGallons20L(gallons)
    }

    fun setAdultCount(count: Int) {
        _adultCount.value = maxOf(0, count)
        recalculateHouseholdDailyUse()
    }

    fun setChildrenCount(count: Int) {
        _childrenCount.value = maxOf(0, count)
        recalculateHouseholdDailyUse()
    }

    fun setPetCount(count: Int) {
        _petCount.value = maxOf(0, count)
        recalculateHouseholdDailyUse()
    }

    fun setHouseholdCounts(adults: Int, children: Int, pets: Int) {
        _adultCount.value = maxOf(0, adults)
        _childrenCount.value = maxOf(0, children)
        _petCount.value = maxOf(0, pets)
        recalculateHouseholdDailyUse()
    }

    private fun recalculateHouseholdDailyUse() {
        _dailyConsumption.value = HouseholdUsageCalculator.calculateDailyLiters(
            adults = _adultCount.value,
            children = _childrenCount.value,
            pets = _petCount.value
        )
    }

    fun setCustomSupplyHours(hours: Double?) { _customSupplyHours.value = hours?.coerceAtLeast(0.0) }

    /** Hydrates this ViewModel with persistent state from [UserPreferences] and marks [isInitialized]. */
    fun hydrateFromPreferences(userPreferences: UserPreferences, zones: List<BarangayZone> = DEFAULT_ZONES) {
        setSelectedZone(zones.firstOrNull { it.id == userPreferences.selectedZoneId } ?: zones[0])
        setSelectedFillPercentage(userPreferences.fillPercentage)
        val adults = userPreferences.adultCount
        val children = userPreferences.childrenCount
        val pets = userPreferences.petCount
        if (adults > 0 || children > 0 || pets > 0) {
            setHouseholdCounts(adults, children, pets)
        } else {
            setDailyConsumption(userPreferences.dailyConsumption)
        }
        setContainerCounts(userPreferences.drums200LCount, userPreferences.tanks1000LCount, userPreferences.gallons20LCount)
        if (reportRepository.getAllReports().isEmpty()) {
            userPreferences.getReports().reversed().forEach { runCatching { reportRepository.addReport(it) } }
        }
        isInitialized = true
    }

    /**
     * Seeds the report repository with realistic sample reports across zones.
     * Enables live multi-report crowdsourced consensus demonstration when offline.
     */
    fun loadSampleReports(nowMillis: Long = System.currentTimeMillis()) {
        if (reportRepository is InMemoryReportRepository) {
            reportRepository.seedSampleReports(nowMillis)
        } else {
            InMemoryReportRepository.getSampleReports(nowMillis).forEach { report ->
                reportRepository.addReport(report)
            }
        }
    }

    companion object {
        // Mock Baguio Water District Rotation Data
        val DEFAULT_ZONES = listOf(
            BarangayZone(
                id = "brgy4",
                name = "Zone 4 — Brgy. San Isidro",
                schedules = listOf(
                    SupplyWindow(DayOfWeek.MONDAY, 6, 0, 10, 0),
                    SupplyWindow(DayOfWeek.WEDNESDAY, 5, 0, 9, 0),
                    SupplyWindow(DayOfWeek.FRIDAY, 6, 0, 11, 0)
                )
            ),
            BarangayZone(
                id = "brgy1",
                name = "Zone 1 — Brgy. Cabinet Hill",
                schedules = listOf(
                    SupplyWindow(DayOfWeek.TUESDAY, 5, 30, 9, 30),
                    SupplyWindow(DayOfWeek.THURSDAY, 5, 30, 9, 30),
                    SupplyWindow(DayOfWeek.SATURDAY, 6, 0, 12, 0)
                )
            ),
            BarangayZone(
                id = "brgy7",
                name = "Zone 7 — Brgy. Trancoville",
                schedules = listOf(
                    SupplyWindow(DayOfWeek.WEDNESDAY, 6, 0, 10, 30),
                    SupplyWindow(DayOfWeek.SATURDAY, 5, 0, 10, 0)
                )
            )
        )

        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
                    return MainViewModel() as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
