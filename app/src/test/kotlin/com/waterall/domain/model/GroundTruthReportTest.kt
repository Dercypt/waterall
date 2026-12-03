package com.waterall.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroundTruthReportTest {

    @Test
    fun `newId is unique even for ids created in the same millisecond`() {
        val ids = List(1_000) { GroundTruthReport.newId() }

        assertEquals(1_000, ids.toSet().size)
        assertTrue(ids.all { it.startsWith("rep_") })
    }
}
