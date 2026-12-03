package com.waterall.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GroundTruthReportTest {

    @Test
    fun `newId is unique even for ids created in the same millisecond`() {
        val ids = List(1_000) { GroundTruthReport.newId() }

        assertEquals(1_000, ids.toSet().size)
        assertTrue(ids.all { it.startsWith("rep_") })
    }

    @Test
    fun `notes input is capped at the length the Firestore rules accept`() {
        val max = GroundTruthReport.MAX_NOTES_LENGTH
        val layout = File("src/main/res/layout/activity_main.xml").readText()
        val notesField = layout.substringAfter("@+id/etReportNotes").substringBefore("/>")

        assertTrue(notesField.contains("android:maxLength=\"$max\""))
        assertTrue(File("../firestore.rules").readText().contains("notes.size() <= $max"))
    }
}
