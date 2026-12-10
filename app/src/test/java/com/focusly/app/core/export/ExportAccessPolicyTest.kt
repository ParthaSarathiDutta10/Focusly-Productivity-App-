package com.focusly.app.core.export

import com.focusly.app.core.security.SecurityState
import org.junit.Assert.*
import org.junit.Test

class ExportAccessPolicyTest {
  @Test fun lockedNoteAndChecklistBodiesRequireTheirExportGrant() {
    val unlockedFinance = SecurityState(loaded = true, unlockedAreas = setOf("finance", "app"))
    listOf(ExportKind.NOTES, ExportKind.NOTE_CHECKLISTS).forEach { kind ->
      assertFalse(unlockedFinance.accessible(ExportAccessPolicy.area(kind), force = true))
    }
    assertTrue(unlockedFinance.copy(unlockedAreas = setOf("notes_export")).accessible(ExportAccessPolicy.area(ExportKind.NOTES), true))
  }
}
