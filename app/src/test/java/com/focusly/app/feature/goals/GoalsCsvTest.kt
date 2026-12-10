package com.focusly.app.feature.goals

import com.focusly.app.core.database.GoalEntity
import com.focusly.app.core.export.CsvWriter
import org.junit.Assert.*
import org.junit.Test

class GoalsCsvTest {
  @Test fun exportsExactMoneyAndRelationshipsWithoutFloatingPoint() {
    val row = GoalsCsv.row(GoalEntity(id = 8, name = "যাত্রা, Japan", category = "Travel", goalType = "MONEY", currentValue = "0.01", targetValue = "120000.99", parentGoalId = 3, startDate = "2026-10-08", notes = "Save \"daily\"\nTrack progress"))
    assertEquals(GoalsCsv.headers.size, row.size)
    assertEquals("0.01", row[4])
    assertEquals("120000.99", row[5])
    assertEquals(3L, row[8])
    assertTrue(CsvWriter.row(row).contains("\"যাত্রা, Japan\""))
    assertTrue(CsvWriter.row(row).contains("\"Save \"\"daily\"\"\nTrack progress\""))
  }
}
