package com.waterall.domain.repository

import com.waterall.domain.calculator.ZoneConsensus
import com.waterall.domain.model.GroundTruthReport

/**
 * Repository abstraction for storing and retrieving crowdsourced tap flow reports.
 */
interface ReportRepository {
    /**
     * Adds [report]. [onResult] is called once the write is confirmed or rejected;
     * a remote implementation may call it much later, or not at all while offline.
     */
    fun addReport(report: GroundTruthReport, onResult: (Result<Unit>) -> Unit = {})
    fun getReportsForZone(zoneId: String): List<GroundTruthReport>
    fun getAllReports(): List<GroundTruthReport>
    fun getConsensus(zoneId: String, zoneName: String, currentTimeMillis: Long = System.currentTimeMillis()): ZoneConsensus
    fun clear()
}
