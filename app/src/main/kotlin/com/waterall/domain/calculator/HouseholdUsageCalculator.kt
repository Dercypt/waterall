package com.waterall.domain.calculator

/**
 * Estimates daily household water consumption (in liters) from household member counts.
 * Uses a realistic water-rationing domestic baseline for drinking, cooking, hygiene, and cleaning.
 */
object HouseholdUsageCalculator {

    const val ADULT_DAILY_LITERS = 80.0
    const val CHILD_DAILY_LITERS = 50.0
    const val PET_DAILY_LITERS = 10.0

    /**
     * Calculates total estimated daily water consumption in liters.
     * Negative counts are clamped to zero to preserve Law 1 non-negative consumption.
     */
    fun calculateDailyLiters(adults: Int, children: Int, pets: Int): Double {
        val safeAdults = maxOf(0, adults)
        val safeChildren = maxOf(0, children)
        val safePets = maxOf(0, pets)
        return (safeAdults * ADULT_DAILY_LITERS) +
            (safeChildren * CHILD_DAILY_LITERS) +
            (safePets * PET_DAILY_LITERS)
    }
}
