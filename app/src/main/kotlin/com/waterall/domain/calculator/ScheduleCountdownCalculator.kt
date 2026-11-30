package com.waterall.domain.calculator

import com.waterall.domain.model.BarangayZone
import com.waterall.domain.model.SupplyWindow
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

/**
 * Closed enum representing physical supply window state.
 */
enum class ScheduleFlowState(val badgeLabel: String) {
    FLOW_ACTIVE("FLOW ACTIVE"),
    RATIONING_ACTIVE("RATIONING ACTIVE")
}

/**
 * Immutable result for deterministic schedule countdown calculation.
 * Satisfies Law 2 (Rationing Window Chronology, Disjoint Intervals, and Monotonic Countdown).
 *
 * @param flowState Current state: FLOW_ACTIVE or RATIONING_ACTIVE
 * @param remainingSeconds Non-negative remaining countdown time in seconds
 * @param targetDateTime The target timestamp counted down towards (closure or opening)
 * @param activeWindow The active supply window if flow is active, null otherwise
 * @param nextWindow The next supply window to open
 * @param hoursUntilNextOpening Dedicated hours until the next rationing window opening (for reserve estimation)
 */
data class CountdownCalculationResult(
    val flowState: ScheduleFlowState,
    val remainingSeconds: Long,
    val targetDateTime: LocalDateTime?,
    val activeWindow: SupplyWindow?,
    val nextWindow: SupplyWindow?,
    val hoursUntilNextOpening: Double = remainingSeconds / 3600.0
) {
    init {
        require(remainingSeconds >= 0L) {
            "Law 2 violation: Countdown seconds must be strictly non-negative."
        }
        require(hoursUntilNextOpening >= 0.0) {
            "Hours until next opening must be non-negative."
        }
    }

    val remainingHours: Double
        get() = remainingSeconds / 3600.0

    /**
     * Formats remaining countdown time into standard two-digit padded representation HH:MM:SS.
     * Guaranteed minimum 2 digits for hours (e.g., 02:47:13, 26:00:00).
     */
    val formattedCountdown: String
        get() {
            val hrs = remainingSeconds / 3600
            val mins = (remainingSeconds % 3600) / 60
            val secs = remainingSeconds % 60
            return String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
        }
}

/**
 * Pure domain calculator for supply schedule countdown and flow window detection.
 * Enforces Law 2 Invariants:
 * 1. Positive duration intervals
 * 2. Temporal non-overlap within a schedule
 * 3. Monotonic non-negative countdown toward window closure (active) or valve opening (dry rationing)
 */
object ScheduleCountdownCalculator {

    /**
     * Calculates countdown result for a given zone using its schedule.
     */
    fun calculate(
        zone: BarangayZone,
        currentTime: LocalDateTime = LocalDateTime.now()
    ): CountdownCalculationResult {
        return calculate(zone.schedules, currentTime)
    }

    private fun emptyRationingResult() = CountdownCalculationResult(
        flowState = ScheduleFlowState.RATIONING_ACTIVE,
        remainingSeconds = 0L,
        targetDateTime = null,
        activeWindow = null,
        nextWindow = null,
        hoursUntilNextOpening = 0.0
    )

    fun calculate(
        schedules: List<SupplyWindow>,
        currentTime: LocalDateTime = LocalDateTime.now()
    ): CountdownCalculationResult {
        if (schedules.isEmpty()) return emptyRationingResult()

        // Validate Law 2 Invariant 2 (temporal non-overlap)
        validateNonOverlapping(schedules)

        val currentDay = currentTime.dayOfWeek
        val currentTimeOfDay = currentTime.toLocalTime()

        val activeWindow = schedules.firstOrNull { window ->
            window.dayOfWeek == currentDay &&
                !currentTimeOfDay.isBefore(LocalTime.of(window.startHour, window.startMinute)) &&
                currentTimeOfDay.isBefore(LocalTime.of(window.endHour, window.endMinute))
        }

        if (activeWindow != null) {
            val targetDateTime = currentTime.toLocalDate().atTime(activeWindow.endHour, activeWindow.endMinute)
            val diffSeconds = maxOf(0L, Duration.between(currentTime, targetDateTime).seconds)
            val nextOccurrence = findNearestFutureWindow(schedules, targetDateTime)
            val hoursUntilNextOpening = nextOccurrence?.second?.let {
                maxOf(0L, Duration.between(currentTime, it).seconds) / 3600.0
            } ?: 0.0

            return CountdownCalculationResult(
                flowState = ScheduleFlowState.FLOW_ACTIVE,
                remainingSeconds = diffSeconds,
                targetDateTime = targetDateTime,
                activeWindow = activeWindow,
                nextWindow = nextOccurrence?.first,
                hoursUntilNextOpening = hoursUntilNextOpening
            )
        }

        val (nextWindow, nextStartDateTime) = findNearestFutureWindow(schedules, currentTime)
            ?: return emptyRationingResult()
        val diffSeconds = maxOf(0L, Duration.between(currentTime, nextStartDateTime).seconds)

        return CountdownCalculationResult(
            flowState = ScheduleFlowState.RATIONING_ACTIVE,
            remainingSeconds = diffSeconds,
            targetDateTime = nextStartDateTime,
            activeWindow = null,
            nextWindow = nextWindow,
            hoursUntilNextOpening = diffSeconds / 3600.0
        )
    }

    /**
     * Enforces Law 2 Invariant 2: No two supply windows in the schedule may overlap in time.
     */
    fun validateNonOverlapping(windows: List<SupplyWindow>) {
        val grouped = windows.groupBy { it.dayOfWeek }
        for ((day, dayWindows) in grouped) {
            val sorted = dayWindows.sortedBy { it.startHour * 60 + it.startMinute }
            for (i in 0 until sorted.size - 1) {
                val current = sorted[i]
                val next = sorted[i + 1]
                val currentEnd = current.endHour * 60 + current.endMinute
                val nextStart = next.startHour * 60 + next.startMinute
                require(nextStart >= currentEnd) {
                    "Law 2 violation: Supply windows overlap on $day (${current.formattedRange} vs ${next.formattedRange})."
                }
            }
        }
    }

    /**
     * Finds the nearest upcoming supply window start time on or after [referenceTime].
     */
    fun findNearestFutureWindow(
        schedules: List<SupplyWindow>,
        referenceTime: LocalDateTime
    ): Pair<SupplyWindow, LocalDateTime>? {
        val currentDayVal = referenceTime.dayOfWeek.value
        val referenceLocalTime = referenceTime.toLocalTime()
        return schedules.map { window ->
            val daysAhead = (window.dayOfWeek.value - currentDayVal + 7) % 7
            val windowStartTime = LocalTime.of(window.startHour, window.startMinute)
            val offsetDays = if (daysAhead == 0 && !referenceLocalTime.isBefore(windowStartTime)) 7L else daysAhead.toLong()
            window to referenceTime.toLocalDate().plusDays(offsetDays).atTime(windowStartTime)
        }.minByOrNull { it.second }
    }
}
