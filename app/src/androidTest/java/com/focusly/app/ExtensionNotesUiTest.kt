package com.focusly.app

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExtensionNotesUiTest {
  @get:Rule val ui = createAndroidComposeRule<MainActivity>()
  private lateinit var deps: TestDependencies
  private fun <T> io(block:suspend ()->T):T = runBlocking(Dispatchers.IO) { block() }
  @Before fun reset() {
    deps=EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext<Context>(),TestDependencies::class.java)
    io {
      listOf("app","finance","journal","backup").forEach { ui.activity.security.setProtection(it,false) }
      deps.focus().resetAfterRestore();deps.db().clearAllTables();deps.local().ensureLists()
    }
    ui.runOnUiThread { deps.audio().stopPlayback() }
    ui.waitUntil(10000) { ui.activity.security.state.value.loaded && !ui.activity.security.state.value.app && !ui.activity.security.state.value.journal }
  }
  private fun open(route:String) {
    ui.runOnUiThread { ui.activity.startActivity(Intent(ui.activity,MainActivity::class.java)
      .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("route",route)) }
    ui.waitForIdle()
  }
  private fun noteRows()=io { deps.db().notesDao().observeNotes("",null,"ALL",false).first() }
  private fun scroll(list:String, matcher:SemanticsMatcher) {
    ui.onNodeWithTag(list).performScrollToNode(matcher)
  }
  @Test fun noteHeadingTagsAndPinPersistAndReopenInEditor() {
    open("note_add")
    ui.waitUntil(10000) { ui.onAllNodesWithTag("note-title").fetchSemanticsNodes().isNotEmpty() }
    ui.onNodeWithTag("note-title").performTextReplacement("A quiet plan")
    scroll("note-editor",hasTestTag("note-tags"))
    ui.onNodeWithTag("note-tags").performTextInput("Study, বাংলা")
    scroll("note-editor",hasTestTag("note-content"))
    ui.onNodeWithTag("note-content").performTextInput("A calm idea")
    scroll("note-editor",hasText("H1"))
    ui.onNodeWithText("H1").performClick()
    scroll("note-editor",hasContentDescription("Pin note"))
    ui.onNodeWithContentDescription("Pin note").performClick()
    ui.onNodeWithTag("note-save").performClick()
    ui.waitUntil(10000) { noteRows().any { it.title=="A quiet plan" && it.isPinned && it.content=="# A calm idea" } }
    val id=noteRows().single().id
    assertEquals(setOf("Study","বাংলা"),io { deps.db().notesDao().observeNote(id).first()!!.tags.map { it.name }.toSet() })
    scroll("notes-list",hasText("A quiet plan"))
    ui.onNode(hasText("A quiet plan") and hasClickAction()).performClick()
    ui.waitUntil(10000) { ui.onAllNodesWithTag("note-editor").fetchSemanticsNodes().isNotEmpty() }
    scroll("note-editor",hasTestTag("note-content"))
    ui.onNodeWithTag("note-content").assertTextContains("# A calm idea")
  }
}
