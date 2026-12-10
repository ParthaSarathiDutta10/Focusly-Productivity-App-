package com.focusly.app

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Before
import org.junit.Rule
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.EntryPointAccessors
import com.focusly.app.core.database.*
import com.focusly.app.data.repository.LifeRepository
import com.focusly.app.feature.finance.FinanceRepository
import com.focusly.app.feature.goals.GoalsRepository
import java.time.*
import kotlinx.coroutines.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class) class ExtensionNavigationTest {
  @get:Rule val compose=createAndroidComposeRule<MainActivity>()
  @Before fun seedScreens() = runBlocking(Dispatchers.IO) {
    val deps=EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext<android.content.Context>(),TestDependencies::class.java)
    val db=deps.db()
    listOf("app","finance","journal","backup").forEach {compose.activity.security.setProtection(it,false)}
    db.clearAllTables();deps.local().ensureLists();LifeRepository(db).ensureDefaults()
    val today=LocalDate.now();val scheduled=today.atTime(9,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val task=deps.repo().saveTask(TaskEntity(title="Networking Assignment",scheduledAt=scheduled,alarmEnabled=false,isPinned=true))
    db.lifeDao().saveSubtask(TaskSubtaskEntity(taskId=task,title="Review subnetting",isCompleted=true))
    db.lifeDao().saveSubtask(TaskSubtaskEntity(taskId=task,title="Test lab routing",position=1))
    val habit=deps.repo().saveHabit(HabitEntity(name="Morning Hydration",startDate=today.minusDays(14).toString()))
    deps.repo().saveEntry(HabitEntryEntity(habitId=habit,localDate=today.toString(),booleanValue=true))
    val folder=db.notesDao().saveFolder(NoteFolderEntity(name="Study / CCNA"))
    val note=db.notesDao().saveNote(NoteEntity(title="CCNA Exam Blueprint & Subnetting",content="# Key takeaways\nReview OSI Layer 3 vs Layer 4 routing logic and CIDR notation.",folderId=folder,isPinned=true,backgroundColor=0xFF123C66))
    val checklist=db.notesDao().saveNote(NoteEntity(title="Networking Lab Checklist",noteType="CHECKLIST"))
    db.notesDao().saveChecklist(NoteChecklistItemEntity(noteId=checklist,text="Configure trunk ports",isCompleted=true))
    db.notesDao().saveChecklist(NoteChecklistItemEntity(noteId=checklist,text="Test inter-VLAN routing",position=1))
    val finance=FinanceRepository(db);finance.ensureCategories();val categories=db.financeDao().getCategories()
    finance.saveTransaction(FinanceTransactionEntity(type="INCOME",amountMinor=2500000,categoryId=categories.first{it.name=="Salary"}.id,date=today.toString(),note="Freelance project"))
    finance.saveTransaction(FinanceTransactionEntity(type="EXPENSE",amountMinor=35000,categoryId=categories.first{it.name=="Food"}.id,date=today.toString(),note="Artisan Coffee & Lunch"))
    finance.saveTransaction(FinanceTransactionEntity(type="EXPENSE",amountMinor=22000,categoryId=categories.first{it.name=="Transport"}.id,date=today.toString(),note="Uber to Tech Hub"))
    finance.saveBudget(BudgetEntity(monthKey=today.toString().take(7),limitMinor=3000000))
    val savings=finance.saveSavingsGoal(SavingsGoalEntity(name="MacBook Pro Vault",targetAmountMinor=10000000,deadline=today.plusMonths(3).toString()))
    finance.saveContribution(SavingsContributionEntity(goalId=savings,amountMinor=4500000,date=today.toString(),note="Initial savings"))
    GoalsRepository(db).saveGoal(GoalEntity(name="Read Ten Chapters",goalType="COUNT",currentValue="4",targetValue="10",startDate=today.toString(),deadline=today.plusDays(30).toString()))
    LifeRepository(db).savePlanner(PlannerEntryEntity(title="Deep Work Architecture Sprint",date=today.toString(),timeMinutes=570,durationMinutes=90))
    LifeRepository(db).saveBookmark(BookmarkEntity(url="https://developer.android.com",title="Android Architecture Reference",description="Read the official Android architecture documentation.",isFavorite=true),listOf("Architecture","Android"))
  }
  private fun open(route:String,title:String) {
    compose.activityRule.scenario.onActivity {it.startActivity(Intent(it,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("route",route))}
    compose.waitUntil(20000) {compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()}
    compose.onNodeWithTag("nav-home").assertExists()
    compose.onNodeWithTag("nav-tasks").assertExists()
    compose.onNodeWithTag("nav-habits").assertExists()
    compose.onNodeWithTag("nav-focus").assertExists()
    compose.onNodeWithTag("nav-sounds").assertExists()
  }
  private fun capture(name:String) {
    compose.waitForIdle()
    val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    val file=File(compose.activity.filesDir,"qa-extension/$name.png");file.parentFile!!.mkdirs()
    file.outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
    bitmap.recycle()
  }
  @Test fun allHomeModulesOpenWithFiveTabsAndCaptureNativeUi() {
    listOf("home" to "Home","notes" to "Notes","finance" to "Finance","goals" to "Goals","planner" to "Daily Planner","calendar" to "Calendar","detox" to "Digital Detox","bookmarks" to "Bookmarks","reviews" to "Reviews","focus-stats" to "Focus Statistics","export" to "Export Center","backup" to "Backup & Restore","widgets" to "Widgets","security" to "Security").forEach {(route,title)->open(route,title);capture(route)}
  }
  @Test fun quickAddTaskAndNoteRoutesCanRepeat() {
    open("task_add","Tasks")
    compose.onNodeWithTag("task-title").assertExists()
    compose.onNodeWithContentDescription("Back to tasks").performClick()
    open("task_add","Tasks")
    compose.onNodeWithTag("task-title").assertExists()
    open("note_add","Notes")
    compose.waitUntil(10000){compose.onAllNodesWithTag("note-editor").fetchSemanticsNodes().isNotEmpty()}
  }
}
