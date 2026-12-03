package com.waterall.domain.calculator

import com.waterall.domain.model.GroundTruthReport
import com.waterall.domain.model.TapFlowStatus

/**
 * Encapsulates aggregated crowdsourced consensus for a specific Barangay zone.
 */
data class ZoneConsensus(
    val zoneId: String,
    val zoneName: String,
    val totalReports: Int,
    val statusCounts: Map<TapFlowStatus, Int>,
    val statusPercentages: Map<TapFlowStatus, Int>,
    val dominantStatus: TapFlowStatus?,
    val summaryText: String,
    val latestReport: GroundTruthReport?,
    val formattedRelativeTime: String?
)

/**
 * Pure domain calculator aggregating crowdsourced ground truth reports for a zone
 * and enforcing Law 4 invariants (closed enum states, non-future timestamps, zone integrity).
 */
object ZoneConsensusCalculator {

    const val REPORT_EXPIRATION_WINDOW_MS = 24 * 60 * 60 * 1000L

    fun formatRelativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String =
        GroundTruthReport.formatRelativeTimestamp(timestamp, now)

    fun calculate(
        zoneId: String,
        zoneName: String,
        reports: List<GroundTruthReport>,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): ZoneConsensus {
        // Enforce Law 4 temporal integrity on all provided reports
        reports.forEach { report ->
            require(report.timestamp <= currentTimeMillis + GroundTruthReport.CLOCK_SKEW_TOLERANCE_MS) {
                "Law 4 violation: Report timestamp cannot be in the future (timestamp=${report.timestamp}, now=$currentTimeMillis)."
            }
            require(report.zoneId.isNotBlank()) {
                "Law 4 violation: Zone ID must not be blank."
            }
        }

        // Filter reports specifically for this zone (Law 4: Zone Integrity) and within 24-hour expiration window
        // Only each reporter's latest report counts; reports without a uid stay individual
        val zoneReports = reports.filter {
            it.zoneId == zoneId && (currentTimeMillis - it.timestamp) <= REPORT_EXPIRATION_WINDOW_MS
        }
            .sortedByDescending { it.timestamp }
            .distinctBy { if (it.uid.isBlank()) it else it.uid }
        val totalReports = zoneReports.size

        val shortZoneName = zoneName.substringBefore("—").substringBefore("-").trim().ifBlank { zoneName }

        if (totalReports == 0) {
            return ZoneConsensus(
                zoneId = zoneId,
                zoneName = zoneName,
                totalReports = 0,
                statusCounts = emptyMap(),
                statusPercentages = emptyMap(),
                dominantStatus = null,
                summaryText = "$shortZoneName: No verified reports today",
                latestReport = null,
                formattedRelativeTime = null
            )
        }

        val activeCounts = zoneReports.groupingBy { it.status }.eachCount()
        val percentages = calculatePercentages(activeCounts, totalReports)
        val sortedActive = activeCounts.entries.sortedWith(
            compareByDescending<Map.Entry<TapFlowStatus, Int>> { it.value }.thenBy { it.key.ordinal }
        )

        val dominantStatus = sortedActive.firstOrNull()?.key
        val breakdownText = sortedActive.joinToString(", ") { (status, _) ->
            "${percentages[status] ?: 0}% ${status.consensusLabel()}"
        }
        val reportPlural = if (totalReports == 1) "report" else "reports"
        val latestReport = zoneReports.maxByOrNull { it.timestamp }

        return ZoneConsensus(
            zoneId = zoneId,
            zoneName = zoneName,
            totalReports = totalReports,
            statusCounts = activeCounts,
            statusPercentages = percentages,
            dominantStatus = dominantStatus,
            summaryText = "$shortZoneName: $totalReports verified $reportPlural today — $breakdownText",
            latestReport = latestReport,
            formattedRelativeTime = latestReport?.let { formatRelativeTime(it.timestamp, currentTimeMillis) }
        )
    }

    private fun calculatePercentages(
        activeCounts: Map<TapFlowStatus, Int>,
        total: Int
    ): Map<TapFlowStatus, Int> {
        if (total == 0 || activeCounts.isEmpty()) return emptyMap()

        // Largest Remainder Method (Hamilton/Hare) guarantees discrete percentages sum to exactly 100%
        val rawMap = activeCounts.mapValues { (_, count) -> (count * 100.0) / total }
        val floorMap = rawMap.mapValues { (_, raw) -> raw.toInt() }.toMutableMap()
        val remainderMap = rawMap.mapValues { (k, raw) -> raw - floorMap.getValue(k) }

        var remainderSum = 100 - floorMap.values.sum()
        val sortedRemainders = remainderMap.entries.sortedByDescending { it.value }
        for (entry in sortedRemainders) {
            if (remainderSum <= 0) break
            floorMap[entry.key] = floorMap.getValue(entry.key) + 1
            remainderSum--
        }

        return floorMap
    }

    private fun TapFlowStatus.consensusLabel(): String = when (this) {
        TapFlowStatus.RUNNING -> "Running"
        TapFlowStatus.LOW_PRESSURE -> "Low Pressure"
        TapFlowStatus.DRY -> "Dry"
    }
}
