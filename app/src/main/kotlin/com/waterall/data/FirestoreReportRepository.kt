package com.waterall.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.waterall.domain.calculator.ZoneConsensus
import com.waterall.domain.calculator.ZoneConsensusCalculator
import com.waterall.domain.model.GroundTruthReport
import com.waterall.domain.model.TapFlowStatus
import com.waterall.domain.repository.InMemoryReportRepository
import com.waterall.domain.repository.ReportRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Firestore-backed [ReportRepository] that caches reports locally in [InMemoryReportRepository]
 * for synchronous Law 4 consensus queries and syncs across devices via Cloud Firestore.
 */
class FirestoreReportRepository(
    private val localCache: InMemoryReportRepository = InMemoryReportRepository.createDefault(),
    private val firestoreProvider: () -> FirebaseFirestore? = {
        runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }
) : ReportRepository {

    private val _syncVersion = MutableStateFlow(0L)
    val syncVersion: StateFlow<Long> = _syncVersion.asStateFlow()

    private var listenerRegistration: ListenerRegistration? = null

    /** Starts listening for real-time 24-hour report updates from Firestore. */
    fun startListening(currentTimeMillis: Long = System.currentTimeMillis()) {
        if (listenerRegistration != null) return
        val firestore = firestoreProvider() ?: return
        val cutoff = currentTimeMillis - ZoneConsensusCalculator.REPORT_EXPIRATION_WINDOW_MS
        listenerRegistration = firestore.collection(COLLECTION_REPORTS)
            .whereGreaterThanOrEqualTo(FIELD_TIMESTAMP, cutoff)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val remoteReports = snapshot.documents.mapNotNull { doc ->
                    doc.data?.let { fromFirestoreMap(doc.id, it) }
                }
                applyRemoteSnapshot(remoteReports)
            }
    }

    /** Detaches the active Firestore snapshot listener to prevent leaks. */
    fun stopListening() {
        listenerRegistration?.remove()
        listenerRegistration = null
    }

    internal fun applyRemoteSnapshot(remoteReports: List<GroundTruthReport>) {
        localCache.clear()
        remoteReports.sortedBy { it.timestamp }.forEach { report ->
            runCatching { localCache.addReport(report) }
        }
        _syncVersion.value += 1L
    }

    override fun addReport(report: GroundTruthReport, onResult: (Result<Unit>) -> Unit) {
        localCache.addReport(report)
        _syncVersion.value += 1L
        val firestore = firestoreProvider()
        if (firestore == null) {
            onResult(Result.failure(IllegalStateException("Report service unavailable.")))
            return
        }
        firestore.collection(COLLECTION_REPORTS)
            .document(report.id)
            .set(toFirestoreMap(report))
            .addOnSuccessListener { onResult(Result.success(Unit)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    override fun getReportsForZone(zoneId: String): List<GroundTruthReport> =
        localCache.getReportsForZone(zoneId)

    override fun getAllReports(): List<GroundTruthReport> =
        localCache.getAllReports()

    override fun getConsensus(
        zoneId: String,
        zoneName: String,
        currentTimeMillis: Long
    ): ZoneConsensus = localCache.getConsensus(zoneId, zoneName, currentTimeMillis)

    override fun clear() {
        localCache.clear()
        _syncVersion.value += 1L
    }

    companion object {
        const val COLLECTION_REPORTS = "reports"
        const val FIELD_ZONE_ID = "zoneId"
        const val FIELD_ZONE_NAME = "zoneName"
        const val FIELD_STATUS = "status"
        const val FIELD_NOTES = "notes"
        const val FIELD_TIMESTAMP = "timestamp"
        const val FIELD_UID = "uid"

        /** Serializes a [GroundTruthReport] into a Firestore document map. */
        fun toFirestoreMap(report: GroundTruthReport): Map<String, Any> = mapOf(
            FIELD_ZONE_ID to report.zoneId,
            FIELD_ZONE_NAME to report.zoneName,
            FIELD_STATUS to report.status.name,
            FIELD_NOTES to report.notes,
            FIELD_TIMESTAMP to report.timestamp,
            FIELD_UID to report.uid
        )

        /** Parses a Firestore document map into a validated [GroundTruthReport], or null if invalid. */
        fun fromFirestoreMap(
            id: String,
            data: Map<String, Any?>,
            maxTimestampMillis: Long = System.currentTimeMillis() + GroundTruthReport.CLOCK_SKEW_TOLERANCE_MS
        ): GroundTruthReport? {
            val zoneId = (data[FIELD_ZONE_ID] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val zoneName = (data[FIELD_ZONE_NAME] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val statusName = data[FIELD_STATUS] as? String ?: return null
            val status = runCatching { TapFlowStatus.valueOf(statusName) }.getOrNull() ?: return null
            val timestamp = (data[FIELD_TIMESTAMP] as? Number)?.toLong() ?: return null
            if (timestamp > maxTimestampMillis) return null
            val notes = data[FIELD_NOTES] as? String ?: ""
            return runCatching {
                GroundTruthReport(
                    id = id,
                    zoneId = zoneId,
                    zoneName = zoneName,
                    status = status,
                    notes = notes,
                    timestamp = timestamp,
                    uid = data[FIELD_UID] as? String ?: ""
                )
            }.getOrNull()
        }
    }
}
