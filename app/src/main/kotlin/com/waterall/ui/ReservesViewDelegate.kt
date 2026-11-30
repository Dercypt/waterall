package com.waterall.ui

import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.waterall.R
import com.waterall.databinding.ActivityMainBinding
import com.waterall.domain.calculator.RunoutEstimator
import com.waterall.domain.calculator.ScheduleCountdownCalculator
import com.waterall.domain.calculator.ScheduleFlowState
import com.waterall.domain.model.StorageInventory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.util.Locale

/**
 * Screen delegate handling Drum Reserve & Supply Runout Estimator UI (SDG 6 Exclusive).
 *
 * Encapsulates container inventory management (Law 3 quantization), discrete fill presets,
 * daily consumption tracking, real-time runout buffer estimation, dynamic conservation target
 * recommendations, and preference persistence.
 */
class ReservesViewDelegate(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val viewModel: MainViewModel,
    private val userPreferences: UserPreferences
) : ViewDelegate {

    private var isAutoPopulatingScheduleHours = false

    private val fillPresets by lazy {
        listOf(
            Triple(binding.btnFillEmpty, 0.0, "Empty / dry" to "0% · EMPTY"),
            Triple(binding.btnFillQuarter, 25.0, "Quarter full (quarter-line mark)" to "25% · 1/4 FULL"),
            Triple(binding.btnFillHalf, 50.0, "Half full (middle ridge line)" to "50% · 1/2 FULL"),
            Triple(binding.btnFillThreeQuarter, 75.0, "Three quarters full (upper ring)" to "75% · 3/4 FULL"),
            Triple(binding.btnFillFull, 100.0, "Full to the brim / top rim" to "100% · FULL")
        )
    }

    override fun setup() {
        bindContainerControl(binding.etDrums200L, binding.btnDecrementDrums200L, binding.btnIncrementDrums200L, viewModel.drums200L, viewModel::setDrums200L)
        bindContainerControl(binding.etTanks1000L, binding.btnDecrementTanks1000L, binding.btnIncrementTanks1000L, viewModel.tanks1000L, viewModel::setTanks1000L)
        bindContainerControl(binding.etGallons20L, binding.btnDecrementGallons20L, binding.btnIncrementGallons20L, viewModel.gallons20L, viewModel::setGallons20L)

        bindContainerControl(binding.etAdults, binding.btnDecrementAdults, binding.btnIncrementAdults, viewModel.adultCount, viewModel::setAdultCount)
        bindContainerControl(binding.etChildren, binding.btnDecrementChildren, binding.btnIncrementChildren, viewModel.childrenCount, viewModel::setChildrenCount)
        bindContainerControl(binding.etPets, binding.btnDecrementPets, binding.btnIncrementPets, viewModel.petCount, viewModel::setPetCount)

        binding.etHoursUntilNextSupply.doAfterTextChanged { text ->
            if (!isAutoPopulatingScheduleHours) {
                val raw = text?.toString()?.trim()
                val hours = if (raw.isNullOrEmpty()) 0.0 else raw.toDoubleOrNull() ?: 0.0
                if (viewModel.customSupplyHours.value != hours) viewModel.setCustomSupplyHours(hours)
                binding.tvScheduleSyncStatus.text = "Manual override"
            }
        }

        binding.etAdults.bindCursorDismissOnEnter(binding.viewReserves)
        binding.etChildren.bindCursorDismissOnEnter(binding.viewReserves)
        binding.etPets.bindCursorDismissOnEnter(binding.viewReserves)
        binding.etHoursUntilNextSupply.bindCursorDismissOnEnter(binding.viewReserves)

        binding.btnSyncScheduleHours.setOnClickListener {
            autoPopulateScheduleHours()
            Toast.makeText(activity, activity.getString(R.string.schedule_synced_toast), Toast.LENGTH_SHORT).show()
        }

        setupFillLevelPresets()

        val customHours = viewModel.customSupplyHours.value
        if (customHours != null) {
            setSupplyHoursText(customHours)
            binding.tvScheduleSyncStatus.text = "Manual override"
        } else if (binding.etHoursUntilNextSupply.text.isNullOrBlank()) {
            autoPopulateScheduleHours()
        }
    }

    private fun bindContainerControl(
        editText: EditText,
        decBtn: View,
        incBtn: View,
        flow: kotlinx.coroutines.flow.StateFlow<Int>,
        setter: (Int) -> Unit
    ) {
        editText.setTextKeepingEndCursor(flow.value.toString())
        decBtn.setOnClickListener { setter(maxOf(0, flow.value - 1)) }
        incBtn.setOnClickListener { setter(flow.value + 1) }
        editText.doAfterTextChanged { text ->
            val count = (text?.toString()?.toIntOrNull() ?: 0).coerceAtLeast(0)
            if (flow.value != count) setter(count)
        }
    }

    private fun setSupplyHoursText(hours: Double) {
        isAutoPopulatingScheduleHours = true
        try {
            binding.etHoursUntilNextSupply.setTextKeepingEndCursor(String.format(Locale.US, "%.1f", hours))
        } finally {
            isAutoPopulatingScheduleHours = false
        }
    }

    override fun observeState(scope: CoroutineScope) {
        scope.launch { viewModel.selectedFillPercentage.collect(::updateFillLevelUi) }
        scope.launch { viewModel.dailyConsumption.collect(::updateDailyConsumptionUi) }
        listOf(
            viewModel.drums200L to binding.etDrums200L,
            viewModel.tanks1000L to binding.etTanks1000L,
            viewModel.gallons20L to binding.etGallons20L
        ).forEach { (flow, editText) ->
            scope.launch {
                flow.collect { count ->
                    updateContainerCountUi(editText, count)
                    persistContainerCounts()
                }
            }
        }
        listOf(
            viewModel.adultCount to binding.etAdults,
            viewModel.childrenCount to binding.etChildren,
            viewModel.petCount to binding.etPets
        ).forEach { (flow, editText) ->
            scope.launch {
                flow.collect { count ->
                    updateContainerCountUi(editText, count)
                    persistHouseholdCounts()
                }
            }
        }
        scope.launch {
            viewModel.customSupplyHours.collect { hours ->
                if (hours != null) {
                    if (InputSyncHelper.shouldUpdateSupplyHours(binding.etHoursUntilNextSupply.text, hours)) {
                        setSupplyHoursText(hours)
                    }
                    binding.tvScheduleSyncStatus.text = "Manual override"
                }
            }
        }
        scope.launch {
            combine(
                viewModel.selectedZone,
                combine(viewModel.drums200L, viewModel.tanks1000L, viewModel.gallons20L) { d, t, g -> Triple(d, t, g) },
                combine(viewModel.selectedFillPercentage, viewModel.dailyConsumption, viewModel.customSupplyHours) { f, c, h -> Triple(f, c, h) }
            ) { _, _, _ -> Unit }.collect { recalculateRunoutBuffer() }
        }
    }

    override fun setVisible(visible: Boolean) {
        binding.viewReserves.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun onTabSelected() {
        if (viewModel.customSupplyHours.value == null && binding.etHoursUntilNextSupply.text.isNullOrBlank()) {
            autoPopulateScheduleHours()
        }
    }

    fun autoPopulateScheduleHours() {
        val countdown = ScheduleCountdownCalculator.calculate(viewModel.selectedZone.value, LocalDateTime.now())
        viewModel.setCustomSupplyHours(null)
        setSupplyHoursText(countdown.hoursUntilNextOpening)
        binding.tvScheduleSyncStatus.text = String.format(
            Locale.US,
            "Synced · %.1f hrs · %s",
            countdown.hoursUntilNextOpening,
            countdown.flowState.badgeLabel
        )
    }

    fun recalculateRunoutBuffer() {
        val drumsCount = viewModel.drums200L.value
        val overheadCount = viewModel.tanks1000L.value
        val gallonsCount = viewModel.gallons20L.value
        val fillPercent = viewModel.selectedFillPercentage.value.coerceIn(0.0, 100.0)

        val dailyBurn = viewModel.dailyConsumption.value.coerceAtLeast(0.0)

        val countdown = ScheduleCountdownCalculator.calculate(
            zone = viewModel.selectedZone.value,
            currentTime = LocalDateTime.now()
        )
        val isSupplyHoursBlank = binding.etHoursUntilNextSupply.text.isNullOrBlank()
        val nextSupplyHours = if (isSupplyHoursBlank) {
            0.0
        } else {
            (viewModel.customSupplyHours.value ?: countdown.hoursUntilNextOpening).coerceAtLeast(0.0)
        }

        val inventory = StorageInventory(
            blueDrums200L = drumsCount,
            overheadTanks1000L = overheadCount,
            gallons20L = gallonsCount,
            fillPercentage = fillPercent
        )

        val result = RunoutEstimator.calculate(
            inventory = inventory,
            dailyBurnRateLiters = dailyBurn,
            hoursUntilNextSupply = nextSupplyHours
        )

        binding.tvStoredTotalCapacity.text = String.format(Locale.US, "%.0f L", result.totalCapacityLiters)
        binding.tvStoredCurrentVolume.text = String.format(Locale.US, "%.0f L", result.currentStoredLiters)
        binding.tvRunoutHoursValue.text = if (result.runoutHours.isInfinite()) "∞" else String.format(Locale.US, "%.1f hrs", result.runoutHours)

        if (result.isDepletedBeforeNextSupply) {
            // Deficit Risk (Rose)
            binding.cardRunoutStatus.setBackgroundResource(R.drawable.bg_card_danger)
            binding.tvRunoutStatusBadge.text = "Risk"
            binding.tvRunoutStatusBadge.setTextColor(activity.getColor(R.color.status_alert))
            binding.tvRunoutStatusTitle.text = String.format(Locale.US, "%.0f L short", result.deficitLiters)
            binding.tvRunoutStatusTitle.setTextColor(activity.getColor(R.color.status_alert))
            binding.tvRunoutStatusMessage.text = String.format(
                Locale.US,
                "Reserves run dry %.1f hrs before the next supply window, leaving a %.0f L shortfall.",
                -result.safetyBufferHours,
                result.deficitLiters
            )
        } else {
            // Surplus Buffer (Emerald)
            binding.cardRunoutStatus.setBackgroundResource(R.drawable.bg_card_safe)
            binding.tvRunoutStatusBadge.text = "Surplus"
            binding.tvRunoutStatusBadge.setTextColor(activity.getColor(R.color.status_ok))
            val bufferLabel = if (result.safetyBufferHours.isInfinite()) "Indefinite" else String.format(Locale.US, "+%.1f hrs", result.safetyBufferHours)
            binding.tvRunoutStatusTitle.text = bufferLabel
            binding.tvRunoutStatusTitle.setTextColor(activity.getColor(R.color.status_ok))
            binding.tvRunoutStatusMessage.text = if (result.safetyBufferHours.isInfinite()) {
                "No consumption set. Stored water lasts indefinitely."
            } else {
                String.format(
                    Locale.US,
                    "Stored water outlasts the next supply window by %.1f hrs.",
                    result.safetyBufferHours
                )
            }
        }

        val effectiveFlowState = if (viewModel.customSupplyHours.value != null || isSupplyHoursBlank) {
            ScheduleFlowState.RATIONING_ACTIVE
        } else {
            countdown.flowState
        }

        val targetUi = TargetRecommendationFormatter.format(
            result = result,
            flowState = effectiveFlowState,
            hoursUntilNextSupply = nextSupplyHours
        )

        if (targetUi.isDeficitRisk) {
            binding.cardRecommendedTarget.setBackgroundResource(R.drawable.bg_target_box_danger)
            binding.tvTargetLabel.setTextColor(activity.getColor(R.color.status_alert))
            binding.tvRecommendedTargetValue.text = targetUi.targetValueText
            binding.tvRecommendedTargetValue.setTextColor(activity.getColor(R.color.status_alert))
            binding.tvRecommendedTargetSubtext.text = targetUi.subtext
        } else {
            binding.cardRecommendedTarget.setBackgroundResource(R.drawable.bg_target_box_safe)
            binding.tvTargetLabel.setTextColor(activity.getColor(R.color.ink_muted))
            binding.tvRecommendedTargetValue.text = targetUi.targetValueText
            val valueColor = if (nextSupplyHours <= 0.0 && effectiveFlowState == ScheduleFlowState.RATIONING_ACTIVE) {
                activity.getColor(R.color.ink_muted)
            } else {
                activity.getColor(R.color.status_ok)
            }
            binding.tvRecommendedTargetValue.setTextColor(valueColor)
            binding.tvRecommendedTargetSubtext.text = targetUi.subtext
        }
    }

    private fun setupFillLevelPresets() {
        fillPresets.forEach { (btn, percent, _) ->
            btn.setOnClickListener {
                viewModel.setSelectedFillPercentage(percent)
                userPreferences.fillPercentage = percent
            }
        }
        binding.btnFillLevelInfo.setOnClickListener {
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.fill_level_info_title)
                .setMessage(R.string.fill_level_info_message)
                .setPositiveButton(R.string.dialog_ok, null)
                .show()
        }
        updateFillLevelUi(viewModel.selectedFillPercentage.value)
    }

    private fun updateFillLevelUi(percent: Double) {
        val activeColor = activity.getColor(R.color.on_ink)
        val inactiveColor = activity.getColor(R.color.ink_soft)
        var selectedLabels = "Empty / dry" to "100% · FULL"
        fillPresets.forEach { (btn, p, labels) ->
            val selected = p == percent
            btn.setBackgroundResource(if (selected) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
            btn.setTextColor(if (selected) activeColor else inactiveColor)
            if (selected) selectedLabels = labels
        }
        binding.tvFillPercentageDisplay.text = if (percent == 0.0 || percent == 25.0 || percent == 50.0 || percent == 75.0) {
            selectedLabels.second
        } else {
            "100% · FULL"
        }
        binding.tvFillLevelHint.text = selectedLabels.first
    }

    private fun formatConsumption(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    internal fun updateDailyConsumptionUi(consumption: Double) {
        binding.tvHouseholdDailySummary.text = String.format(
            Locale.US,
            "Estimated daily use: %s L / day",
            formatConsumption(consumption)
        )
    }

    internal fun updateContainerCountUi(editText: EditText, count: Int) {
        if (InputSyncHelper.shouldUpdateContainerCount(editText.text, count)) {
            editText.setTextKeepingEndCursor(count.toString())
        }
    }

    fun persistContainerCounts() {
        if (!viewModel.isInitialized) return
        userPreferences.saveContainerCounts(
            drums = viewModel.drums200L.value,
            tanks = viewModel.tanks1000L.value,
            gallons = viewModel.gallons20L.value
        )
    }

    fun persistHouseholdCounts() {
        if (!viewModel.isInitialized) return
        userPreferences.saveHouseholdCounts(
            adults = viewModel.adultCount.value,
            children = viewModel.childrenCount.value,
            pets = viewModel.petCount.value
        )
    }

    fun persistPreferences() {
        if (!viewModel.isInitialized) return
        persistContainerCounts()
        persistHouseholdCounts()
        userPreferences.fillPercentage = viewModel.selectedFillPercentage.value
        userPreferences.dailyConsumption = viewModel.dailyConsumption.value
    }
}
