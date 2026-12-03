package com.waterall.domain.repository

import com.waterall.domain.calculator.ZoneConsensus
import com.waterall.domain.calculator.ZoneConsensusCalculator
import com.waterall.domain.model.GroundTruthReport
import com.waterall.domain.model.TapFlowStatus

/**
 * Lightweight in-memory implementation of ReportRepository.
 * Manages verified crowdsourced reports across zones and enforces Law 4 invariants.
 */
class InMemoryReportRepository(
    initialReports: List<GroundTruthReport> = emptyList()
) : ReportRepository {

    private val reports = mutableListOf<GroundTruthReport>()

    init {
        reports.addAll(initialReports.distinctBy { it.id })
    }

    /**
     * Adds a verified report to the repository.
     * Deduplicates by report ID before insertion so that repeated submissions or sample re-seeding
     * replace existing entries rather than duplicating records indefinitely.
     */
    override fun addReport(report: GroundTruthReport, onResult: (Result<Unit>) -> Unit) {
        require(report.timestamp <= System.currentTimeMillis() + GroundTruthReport.CLOCK_SKEW_TOLERANCE_MS) {
            "Law 4 violation: Report timestamp cannot be in the future."
        }
        reports.removeAll { it.id == report.id }
        reports.add(0, report)
        onResult(Result.success(Unit))
    }

    override fun getReportsForZone(zoneId: String): List<GroundTruthReport> {
        return reports.filter { it.zoneId == zoneId }
    }

    override fun getAllReports(): List<GroundTruthReport> {
        return reports.toList()
    }

    override fun getConsensus(
        zoneId: String,
        zoneName: String,
        currentTimeMillis: Long
    ): ZoneConsensus {
        // Gracefully filter out reports with expired or future-skewed timestamps
        // when device clock adjusts backward, matching UserPreferences.getReports
        val validReports = reports.filter { report ->
            report.timestamp in (currentTimeMillis - ZoneConsensusCalculator.REPORT_EXPIRATION_WINDOW_MS)..(currentTimeMillis + GroundTruthReport.CLOCK_SKEW_TOLERANCE_MS)
        }
        return ZoneConsensusCalculator.calculate(
            zoneId = zoneId,
            zoneName = zoneName,
            reports = validReports,
            currentTimeMillis = currentTimeMillis
        )
    }

    override fun clear() {
        reports.clear()
    }

    /**
     * Seeds the repository with realistic multi-report crowdsourced sample data.
     */
    fun seedSampleReports(nowMillis: Long = System.currentTimeMillis()) {
        val sampleReports = getSampleReports(nowMillis)
        sampleReports.forEach { addReport(it) }
    }

    companion object {
        /**
         * Creates an empty in-memory repository by default.
         * Reports are only populated when the user or peers submit verified reports.
         */
        fun createDefault(): InMemoryReportRepository {
            return InMemoryReportRepository()
        }

        /**
         * Creates a seeded in-memory repository populated with realistic sample reports across zones.
         * Useful for offline demonstrations and testing multi-report consensus algorithms.
         */
        fun createSeeded(nowMillis: Long = System.currentTimeMillis()): InMemoryReportRepository {
            return InMemoryReportRepository(getSampleReports(nowMillis))
        }

        /**
         * Returns a list of realistic sample reports across Baguio zones.
         */
        fun getSampleReports(nowMillis: Long = System.currentTimeMillis()): List<GroundTruthReport> {
            val z4 = "brgy4" to "Zone 4 — Brgy. San Isidro"
            val z1 = "brgy1" to "Zone 1 — Brgy. Cabinet Hill"
            val z7 = "brgy7" to "Zone 7 — Brgy. Trancoville"
            return listOf(
                listOf("seed-z4-1", z4, TapFlowStatus.RUNNING, "Strong flow at Purok 1", 45L),
                listOf("seed-z4-2", z4, TapFlowStatus.RUNNING, "Purok 2 tap running", 30L),
                listOf("seed-z4-3", z4, TapFlowStatus.RUNNING, "Good pressure for filling drums", 20L),
                listOf("seed-z4-4", z4, TapFlowStatus.LOW_PRESSURE, "Pressure dropped slightly at upper road", 12L),
                listOf("seed-z1-1", z1, TapFlowStatus.LOW_PRESSURE, "Trickle flow observed", 25L),
                listOf("seed-z1-2", z1, TapFlowStatus.LOW_PRESSURE, "Low pressure line", 15L),
                listOf("seed-z7-1", z7, TapFlowStatus.DRY, "No supply yet", 50L),
                listOf("seed-z7-2", z7, TapFlowStatus.DRY, "Main line dry", 10L)
            ).map { row ->
                @Suppress("UNCHECKED_CAST")
                val zone = row[1] as Pair<String, String>
                GroundTruthReport(
                    id = row[0] as String,
                    zoneId = zone.first,
                    zoneName = zone.second,
                    status = row[2] as TapFlowStatus,
                    notes = row[3] as String,
                    timestamp = nowMillis - (row[4] as Long) * 60 * 1000L
                )
            }
        }
    }
}
