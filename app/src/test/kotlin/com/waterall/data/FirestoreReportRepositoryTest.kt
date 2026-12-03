package com.waterall.data

import com.waterall.domain.model.GroundTruthReport
import com.waterall.domain.model.TapFlowStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreReportRepositoryTest {

    @Test
    fun `toFirestoreMap and fromFirestoreMap round-trip preserves all fields`() {
        val now = System.currentTimeMillis()
        val report = GroundTruthReport(
            id = "rep_1",
            zoneId = "brgy4",
            zoneName = "Zone 4 — Brgy. San Isidro",
            status = TapFlowStatus.LOW_PRESSURE,
            notes = "Trickle at upper road",
            timestamp = now - 60_000L,
            uid = "user-123"
        )

        val map = FirestoreReportRepository.toFirestoreMap(report)
        val parsed = FirestoreReportRepository.fromFirestoreMap("rep_1", map, maxTimestampMillis = now)

        assertNotNull(parsed)
        assertEquals(report, parsed)
        assertEquals("user-123", map["uid"])
    }

    @Test
    fun `fromFirestoreMap accepts legacy documents without a uid`() {
        val now = 1_700_000_000_000L
        val legacy = mapOf(
            "zoneId" to "brgy4",
            "zoneName" to "Zone 4",
            "status" to "DRY",
            "notes" to "",
            "timestamp" to now
        )

        assertEquals("", FirestoreReportRepository.fromFirestoreMap("old", legacy, maxTimestampMillis = now)?.uid)
    }

    @Test
    fun `fromFirestoreMap rejects invalid status or future timestamp`() {
        val now = 1_700_000_000_000L
        val invalidStatus = mapOf(
            "zoneId" to "brgy4",
            "zoneName" to "Zone 4",
            "status" to "UNKNOWN",
            "notes" to "",
            "timestamp" to now
        )
        assertNull(FirestoreReportRepository.fromFirestoreMap("id1", invalidStatus, maxTimestampMillis = now))

        val futureReport = mapOf(
            "zoneId" to "brgy4",
            "zoneName" to "Zone 4",
            "status" to "RUNNING",
            "notes" to "",
            "timestamp" to now + 10_000L
        )
        assertNull(FirestoreReportRepository.fromFirestoreMap("id2", futureReport, maxTimestampMillis = now))
    }

    @Test
    fun `addReport works offline when firestore is null and increments syncVersion`() {
        val repo = FirestoreReportRepository(firestoreProvider = { null })
        val now = System.currentTimeMillis()
        val report = GroundTruthReport(
            id = "offline_1",
            zoneId = "brgy1",
            zoneName = "Zone 1 — Brgy. Cabinet Hill",
            status = TapFlowStatus.RUNNING,
            notes = "Offline test",
            timestamp = now
        )

        assertEquals(0L, repo.syncVersion.value)
        repo.addReport(report)
        assertEquals(1L, repo.syncVersion.value)
        assertEquals(listOf(report), repo.getAllReports())
    }

    @Test
    fun `addReport reports failure when the report cannot reach firestore`() {
        val repo = FirestoreReportRepository(firestoreProvider = { null })
        val report = GroundTruthReport("unsent", "brgy1", "Zone 1", TapFlowStatus.DRY)
        var result: Result<Unit>? = null

        repo.addReport(report) { result = it }

        assertTrue(result?.isFailure == true)
        assertEquals(listOf(report), repo.getAllReports())
    }

    @Test
    fun `applyRemoteSnapshot replaces cache and notifies syncVersion`() {
        val repo = FirestoreReportRepository(firestoreProvider = { null })
        val now = System.currentTimeMillis()
        val r1 = GroundTruthReport("r1", "brgy4", "Zone 4", TapFlowStatus.RUNNING, "", now - 5_000L)
        val r2 = GroundTruthReport("r2", "brgy4", "Zone 4", TapFlowStatus.DRY, "Stopped", now - 1_000L)

        repo.applyRemoteSnapshot(listOf(r1, r2))

        assertEquals(1L, repo.syncVersion.value)
        assertEquals(2, repo.getAllReports().size)
        assertEquals(r2, repo.getReportsForZone("brgy4").first())
        assertTrue(repo.getConsensus("brgy4", "Zone 4", now).totalReports == 2)
    }
}
