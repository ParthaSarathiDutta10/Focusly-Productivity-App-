package com.focusly.app.core.security

import org.junit.Assert.*
import org.junit.Test

class SecurityStateTest {
  @Test fun neverExposeContentBeforePreferencesLoad() {
    assertFalse(SecurityState().accessible("finance"))
    assertFalse(SecurityState(unlockedAreas = setOf("finance")).accessible("finance"))
  }

  @Test fun moduleAuthenticationCannotOpenAnotherModuleOrPrivateNote() {
    val state = SecurityState(loaded = true, app = true, finance = true, journal = true,
      unlockedAreas = setOf("app", "finance", "note_8"))
    assertTrue(state.accessible("finance"))
    assertFalse(state.accessible("journal"))
    assertTrue(state.accessible("note_8", force = true))
    assertFalse(state.accessible("note_9", force = true))
  }

  @Test fun privateNoteRequiresAuthenticationEvenWithoutModuleLock() {
    assertFalse(SecurityState(loaded = true).accessible("note_1", force = true))
    assertTrue(SecurityState(loaded = true).accessible("notes"))
  }
}
