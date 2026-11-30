package com.waterall.domain.calculator

import com.waterall.domain.model.StorageInventory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for [HouseholdUsageCalculator] and its integration with [RunoutEstimator].
 */
class HouseholdUsageCalculatorTest {

    @Test
    fun testZeroHouseholdYieldsZeroDailyLiters() {
        assertEquals(0.0, HouseholdUsageCalculator.calculateDailyLiters(0, 0, 0), 0.001)
    }

    @Test
    fun testMixedHouseholdCalculatesAccurateDailyLiters() {
        // 2 adults (160L) + 2 children (100L) + 1 pet (10L) = 270L/day
        val total = HouseholdUsageCalculator.calculateDailyLiters(adults = 2, children = 2, pets = 1)
        assertEquals(270.0, total, 0.001)
    }

    @Test
    fun testNegativeMemberCountsAreClampedToZero() {
        val total = HouseholdUsageCalculator.calculateDailyLiters(adults = -2, children = 1, pets = -5)
        assertEquals(50.0, total, 0.001)
    }

    @Test
    fun testHouseholdUsageDrivesRunoutRiskAndSurplusAccurately() {
        val inventory = StorageInventory(
            blueDrums200L = 1,
            overheadTanks1000L = 0,
            gallons20L = 0,
            fillPercentage = 100.0
        ) // 200L stored

        // 1 adult (80 L/day) over 48 hours = 160L needed -> Surplus
        val smallHouseholdBurn = HouseholdUsageCalculator.calculateDailyLiters(adults = 1, children = 0, pets = 0)
        val surplusResult = RunoutEstimator.calculate(inventory, smallHouseholdBurn, hoursUntilNextSupply = 48.0)
        assertFalse(surplusResult.isDepletedBeforeNextSupply)
        assertEquals(0.0, surplusResult.deficitLiters, 0.001)

        // 2 adults + 1 child (210 L/day) over 48 hours = 420L needed -> Risk (shortfall 220L)
        val largeHouseholdBurn = HouseholdUsageCalculator.calculateDailyLiters(adults = 2, children = 1, pets = 0)
        val riskResult = RunoutEstimator.calculate(inventory, largeHouseholdBurn, hoursUntilNextSupply = 48.0)
        assertTrue(riskResult.isDepletedBeforeNextSupply)
        assertEquals(220.0, riskResult.deficitLiters, 0.001)
    }
}
