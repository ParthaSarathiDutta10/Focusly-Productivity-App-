package com.focusly.app

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.focusly.app.core.alarms.AlarmScheduler
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.backup.BackupFormat
import com.focusly.app.core.backup.FullBackup
import com.focusly.app.core.database.*
import com.focusly.app.core.datastore.SettingsStore
import com.focusly.app.core.export.*
import com.focusly.app.core.security.SecurityController
import com.focusly.app.data.repository.LocalRepository
import com.focusly.app.feature.focus.*
import java.io.*
import java.util.UUID
import java.util.zip.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullBackupIntegrationTest {
  private suspend fun fixture(seedData: Boolean = true, action: suspend (FocuslyDatabase, FullBackup, SettingsStore, SecurityController) -> Unit) {
    val base = InstrumentationRegistry.getInstrumentation().targetContext
    val directory = File(base.cacheDir, "backup-test-${UUID.randomUUID()}").apply { mkdirs() }
    val context = object : ContextWrapper(base) {
      override fun getApplicationContext(): Context = this
      override fun getFilesDir(): File = directory
    }
    val db = Room.inMemoryDatabaseBuilder(context, FocuslyDatabase::class.java).build()
    val preferenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val settings = SettingsStore.isolated(PreferenceDataStoreFactory.create(scope = preferenceScope) { File(directory, "settings.preferences_pb") })
    val repository = LocalRepository(db)
    val audio = withContext(Dispatchers.Main) { AudioEngine(context, settings) }
    val focus = FocusController(context, FocusStore(settings), repository, audio)
    val security = SecurityController(context, settings)
    security.state.first { it.loaded }
    val backup = FullBackup(context, db, settings, AlarmScheduler(context, repository), audio, focus, security)
    try {
      if (seedData) {
        seed(db)
        settings.putString("display_name", "বাংলা Sanctuary")
      }
      action(db, backup, settings, security)
    }
    finally { withContext(Dispatchers.Main) { audio.stopPlayback() }; db.close(); preferenceScope.cancel() }
  }

  private suspend fun seed(db: FocuslyDatabase) {
    val dao = db.dao(); val notes = db.notesDao(); val life = db.lifeDao(); val finance = db.financeDao(); val goals = db.goalsDao()
    val now = System.currentTimeMillis()
    dao.saveList(TaskListEntity(1, "Study"))
    life.saveHabitCategory(HabitCategoryEntity(1, "Health"))
    dao.saveTask(TaskEntity(id=1,title="Pinned networking",listId=1,isPinned=true,alarmEnabled=false))
    life.saveSubtask(TaskSubtaskEntity(id=1,taskId=1,title="Verify VLAN",isCompleted=true))
    dao.saveHabit(HabitEntity(id=1,name="Read",categoryId=1))
    dao.upsertEntry(HabitEntryEntity(id=1,habitId=1,localDate="2026-10-01",booleanValue=true,note="বাংলা, \"note\"\nsecond line"))
    dao.saveFocusSession(FocusSessionEntity(1,"WORK",1_800_000,1_800_000,now-1_800_000,now,"COMPLETED"))
    dao.saveMix(SoundMixEntity(1,"Rainy Focus"))
    dao.saveTracks(listOf(SoundMixTrackEntity(1,1,"rain_light",.65f)))
    dao.addFavorite(FavoriteSoundEntity("rain_light"))
    notes.saveFolder(NoteFolderEntity(1,"Study",0xFF342744))
    notes.insertTag(TagEntity(1,"CCNA","ccna"))
    notes.saveNote(NoteEntity(id=1,title="Architecture",content="# Heading\n**Bold**",backgroundColor=0xFF203143,folderId=1,isPinned=true))
    notes.saveChecklist(NoteChecklistItemEntity(id=1,noteId=1,text="Subnet review",isCompleted=true,position=2))
    notes.addNoteTags(listOf(NoteTagCrossRef(1,1)))
    notes.saveJournal(JournalEntryEntity(id=1,date="2026-10-01",title="Steady progress",content="Reflection",mood="CALM"))
    notes.addJournalTags(listOf(JournalTagCrossRef(1,1)))
    finance.saveCategory(FinanceCategoryEntity(1,"Food","EXPENSE"))
    finance.saveRecurringTransaction(RecurringTransactionEntity(id=1,type="EXPENSE",amountMinor=35000,categoryId=1,anchorDate="2026-10-01",nextDate="2026-11-01",lastGeneratedPeriod="2026-10-01"))
    finance.saveTransaction(FinanceTransactionEntity(id=1,type="EXPENSE",amountMinor=35000,categoryId=1,date="2026-10-01",note="Coffee, lunch",isRecurringGenerated=true,recurringSourceId=1,recurringPeriod="2026-10-01"))
    finance.saveBudget(BudgetEntity(1,"2026-10",1,500000))
    finance.saveCategory(FinanceCategoryEntity(2,"Devices","SAVINGS"))
    finance.saveSavingsGoal(SavingsGoalEntity(1,"Laptop",10000000,categoryId=2))
    finance.saveContribution(SavingsContributionEntity(1,1,250000,"2026-10-01"))
    goals.saveGoal(GoalEntity(id=1,name="Study goal",startDate="2026-10-01"))
    goals.saveGoal(GoalEntity(id=2,name="Subnet goal",parentGoalId=1,startDate="2026-10-01"))
    goals.saveMilestone(GoalMilestoneEntity(id=1,goalId=2,title="First lab",isCompleted=true))
    goals.insertProgress(GoalProgressEntryEntity(id=1,goalId=2,value="25",localDate="2026-10-01"))
    life.saveBookmarkCategory(BookmarkCategoryEntity(1,"Networks"))
    life.saveBookmark(BookmarkEntity(id=1,url="https://developer.android.com",title="Android",categoryId=1))
    life.saveBookmarkTags(listOf(BookmarkTagCrossRef(1,1)))
    life.savePlannerEntry(PlannerEntryEntity(id=1,title="Plan lab",date="2026-10-01"))
    life.saveDetoxSession(DetoxSessionEntity(id=1,startedAt=now-3_600_000,endsAt=now-1_800_000,completedAt=now-1_800_000,status="COMPLETED"))
    life.saveAppQuota(AppQuotaEntity("com.example.reader",30))
  }

  @Test fun fullRoundTripRestoresEveryTableAndExactRelationships() = runBlocking {
    fixture { db, backup, settings, security ->
      val output = ByteArrayOutputStream(); backup.create(output)
      val preview = backup.inspect(ByteArrayInputStream(output.toByteArray()))
      assertEquals(32, preview.counts.size); assertTrue(preview.counts.values.all { it > 0 })
      db.clearAllTables()
      backup.restore(preview, false)
      val restored = ByteArrayOutputStream(); backup.create(restored)
      val again = backup.inspect(ByteArrayInputStream(restored.toByteArray()))
      assertEquals(preview.counts, again.counts)
      assertEquals(2L, db.financeDao().getSavingsGoal(1)!!.categoryId)
      assertEquals(0xFF203143, db.notesDao().note(1)!!.backgroundColor)
      assertEquals("# Heading\n**Bold**", db.notesDao().note(1)!!.content)
      assertTrue(db.dao().getTask(1)!!.isPinned)
      assertEquals(1L, db.lifeDao().subtaskSnapshot(1).single().taskId)
      assertEquals(1L, db.goalsDao().getGoal(2)!!.parentGoalId)
      assertEquals("বাংলা Sanctuary", settings.snapshot().asMap().entries.first { it.key.name=="display_name" }.value)
      assertEquals(35000L, db.financeDao().getTotals("2026-10-01","2026-10-31").expenseMinor)
      val csv = ByteArrayOutputStream()
      ExportRepository(db, security).write(ExportKind.HABITS,java.time.LocalDate.of(2026,10,1),java.time.LocalDate.of(2026,10,31),1,csv)
      assertTrue(csv.toString("UTF-8").contains("বাংলা, \"\"note\"\"\nsecond line"))
    }
  }

  @Test fun csvRestoresAllRecordsAndPortableSettingsToAFreshInstallation() = runBlocking {
    val text = "বাংলা, \"note\"\r\nsecond line\n=SUM(1,2)"
    val output = ByteArrayOutputStream()
    fixture { db, backup, settings, _ ->
      db.notesDao().saveNote(db.notesDao().note(1)!!.copy(content = text))
      settings.putString("focus_settings", FocusCodec.encode(FocusSettings(workMinutes = 45, objectiveTaskId = 1)))
      settings.putInt("planner_bedtime_minutes", 1260)
      settings.putBoolean("habit_celebration", false)
      settings.putString("sounds_active_tracks", "rain_light:0.5")
      settings.putFloat("sounds_master_volume", 0.65f)
      settings.putBoolean("sounds_fade", false)
      settings.putLong("sounds_session_minutes", 75L)
      backup.create(output, BackupFormat.CSV)
    }
    val file = output.toByteArray()

    fixture(seedData = false) { db, backup, settings, _ ->
      assertNull(db.notesDao().note(1))
      assertFalse(settings.snapshot().asMap().keys.any { it.name == "display_name" })
      val empty = ByteArrayOutputStream()
      backup.create(empty, BackupFormat.CSV)
      val emptyPreview = backup.inspect(empty.toByteArray().inputStream())
      assertEquals(32, emptyPreview.counts.size)
      assertEquals(0, emptyPreview.totalRecords)

      val preview = backup.inspect(file.inputStream())
      assertEquals(32, preview.counts.size)
      assertTrue(preview.counts.values.all { it > 0 })
      val restored = backup.restore(preview, merge = false)
      assertEquals(preview.totalRecords, restored.records)
      assertEquals(text, db.notesDao().note(1)!!.content)

      val reexport = ByteArrayOutputStream()
      backup.create(reexport, BackupFormat.CSV)
      val again = backup.inspect(reexport.toByteArray().inputStream())
      assertEquals(preview.data.getJSONObject("tables").toString(), again.data.getJSONObject("tables").toString())
      assertEquals(preview.preferences, again.preferences)
      assertEquals("বাংলা Sanctuary", again.preferences["display_name"])
      assertEquals(1L, FocusCodec.settings(again.preferences["focus_settings"] as String).objectiveTaskId)
      restored.safetyFile.inputStream().use { assertEquals(0, backup.inspect(it).totalRecords) }
    }
  }

  @Test fun csvRejectsChangedRecordsMissingFooterAndReportsWithoutChangingData() = runBlocking {
    fixture { db, backup, _, _ ->
      val output = ByteArrayOutputStream()
      backup.create(output, BackupFormat.CSV)
      val csv = output.toString("UTF-8")
      val changed = csv.replace("Pinned networking", "Different task")
      assertTrue(changed != csv)
      for (invalid in listOf(changed, csv.substringBefore("manifest,focusly,"), "name,completed\r\nExample,true\r\n")) {
        assertTrue(runCatching { backup.inspect(invalid.byteInputStream()) }.isFailure)
      }
      assertEquals("Pinned networking", db.dao().getTask(1)!!.title)
    }
  }

  @Test fun mergeMapsParentsChildrenAndNaturalUniqueCategories() = runBlocking {
    fixture { db, backup, _, _ ->
      val output = ByteArrayOutputStream(); backup.create(output)
      val preview = backup.inspect(ByteArrayInputStream(output.toByteArray()))
      db.financeDao().saveBudget(BudgetEntity(1,"2026-10",1,600000))
      backup.restore(preview, true)
      assertEquals(2, db.dao().tasks().first().size)
      assertEquals(1, db.lifeDao().allHabitCategories().size)
      assertEquals(1, db.notesDao().allTags().size)
      val tasks = db.dao().tasks().first()
      tasks.forEach { assertEquals(it.id, db.lifeDao().subtaskSnapshot(it.id).single().taskId) }
      val allGoals = db.goalsDao().getGoals()
      assertEquals(4, allGoals.size)
      assertEquals(2, allGoals.count { it.parentGoalId != null })
      val food = db.financeDao().getCategory(1)!!
      assertEquals("Food",food.name)
      assertEquals(1L,db.financeDao().getBudgets("2026-10").single().categoryKey)
      assertEquals(600000L,db.financeDao().getBudgets("2026-10").single().limitMinor)
      db.openHelper.writableDatabase.query("SELECT DISTINCT categoryId FROM finance_transactions").use {
        assertTrue(it.moveToFirst()); assertEquals(1L,it.getLong(0)); assertFalse(it.moveToNext())
      }
      db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
      assertEquals(70000L, db.financeDao().getTotals("2026-10-01","2026-10-31").expenseMinor)
    }
  }

  @Test fun corruptionPathTraversalAndFailedTransactionLeaveDataIntact() = runBlocking {
    fixture { db, backup, settings, _ ->
      val output = ByteArrayOutputStream(); backup.create(output)
      val preview = backup.inspect(ByteArrayInputStream(output.toByteArray()))
      val malicious = ByteArrayOutputStream()
      ZipOutputStream(malicious).use { it.putNextEntry(ZipEntry("../data.json")); it.write("{}".toByteArray()); it.closeEntry() }
      assertTrue(runCatching { backup.inspect(ByteArrayInputStream(malicious.toByteArray())) }.isFailure)
      val entries = mutableMapOf<String,ByteArray>()
      ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip -> while(true) { val entry=zip.nextEntry?:break; entries[entry.name]=zip.readBytes() } }
      entries["data.json"] = entries.getValue("data.json") + " ".toByteArray()
      val corrupted=ByteArrayOutputStream()
      ZipOutputStream(corrupted).use { zip -> entries.forEach { (name,bytes) -> zip.putNextEntry(ZipEntry(name));zip.write(bytes);zip.closeEntry() } }
      assertTrue(runCatching { backup.inspect(ByteArrayInputStream(corrupted.toByteArray())) }.isFailure)
      settings.putString("display_name","Keep this after rollback")
      settings.putString("planner_dismissals","2026-10-08|focus|task_1")
      db.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_note_restore BEFORE INSERT ON notes BEGIN SELECT RAISE(ABORT,'forced restore failure'); END")
      assertTrue(runCatching { backup.restore(preview,false) }.isFailure)
      assertEquals("Architecture",db.notesDao().note(1)!!.title)
      assertEquals(1,db.dao().tasks().first().size)
      assertEquals(35000L,db.financeDao().getTotals("2026-10-01","2026-10-31").expenseMinor)
      assertEquals("Keep this after rollback",settings.snapshot().asMap().entries.first { it.key.name=="display_name" }.value)
      assertEquals("2026-10-08|focus|task_1",settings.snapshot().asMap().entries.first { it.key.name=="planner_dismissals" }.value)
    }
  }

  @Test fun forgedButChecksummedInvalidValuesFailBeforeAnyMutation() = runBlocking {
    fixture { db, backup, _, _ ->
      val output=ByteArrayOutputStream();backup.create(output)
      val source=output.toByteArray()
      val mutations: List<(JSONObject)->Unit> = listOf(
        { it.getJSONObject("tables").getJSONArray("finance_budgets").getJSONObject(0).put("limitMinor",0) },
        { it.getJSONObject("tables").getJSONArray("finance_transactions").getJSONObject(0).put("amountMinor",0) },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(0).put("goalType","COUNT").put("currentValue","1.5") },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(0).put("currentValue","101") },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(0).put("goalType","MONEY").put("currentValue","1.001") },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(0).put("targetValue","0") },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(0).put("targetValue","101") },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(0).put("goalType","NUMERIC").put("targetValue","10000000000") },
        { it.getJSONObject("tables").getJSONArray("goal_progress_entries").getJSONObject(0).put("value","not a number") },
        { it.getJSONObject("tables").getJSONArray("goal_progress_entries").getJSONObject(0).put("value","101") },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(1).put("goalType","COUNT");it.getJSONObject("tables").getJSONArray("goal_progress_entries").getJSONObject(0).put("value","1.5") },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(1).put("goalType","MONEY");it.getJSONObject("tables").getJSONArray("goal_progress_entries").getJSONObject(0).put("value","1.001") },
        { it.getJSONObject("tables").getJSONArray("recurring_transactions").getJSONObject(0).put("cadence","INVALID") },
        { it.getJSONObject("tables").getJSONArray("recurring_transactions").getJSONObject(0).put("intervalCount",0) },
        { it.getJSONObject("tables").getJSONArray("recurring_transactions").getJSONObject(0).put("lastGeneratedPeriod","2026-12-01") },
        { it.getJSONObject("tables").getJSONArray("recurring_transactions").getJSONObject(0).put("nextDate","2026-09-01") },
        { it.getJSONObject("tables").getJSONArray("finance_categories").getJSONObject(0).put("type","INCOME") },
        { it.getJSONObject("tables").getJSONArray("focus_sessions").getJSONObject(0).put("status","RUNNING") },
        { it.getJSONObject("tables").getJSONArray("habits").getJSONObject(0).put("frequencyInterval",0) },
        { it.getJSONObject("tables").getJSONArray("notes").getJSONObject(0).put("isLocked",2) },
        { it.getJSONObject("tables").getJSONArray("planner_entries").getJSONObject(0).put("timeMinutes",1440) },
        { it.getJSONObject("tables").getJSONArray("task_lists").getJSONObject(0).put("id",2);it.getJSONObject("tables").getJSONArray("tasks").getJSONObject(0).put("listId",2) },
        { it.getJSONObject("tables").getJSONArray("goals").getJSONObject(0).put("id",Long.MAX_VALUE) },
      )
      mutations.forEachIndexed { index, mutation ->
        assertTrue("Rejected forged case $index",runCatching { backup.inspect(ByteArrayInputStream(forge(source,mutation))) }.isFailure)
        assertEquals("Architecture",db.notesDao().note(1)!!.title)
        assertEquals(35000L,db.financeDao().getTotals("2026-10-01","2026-10-31").expenseMinor)
      }
    }
  }

  @Test fun restoreReadsImportedFocusSettingsAndPrivateExportsRequireTheirOwnGrant() = runBlocking {
    fixture { db,backup,settings,security ->
      settings.putString("focus_settings",FocusCodec.encode(FocusSettings(workMinutes=45)))
      settings.putInt("planner_bedtime_minutes",1260)
      settings.putString("planner_dismissals","2026-10-08|focus|task_1\n2026-10-08|habit|1")
      val output=ByteArrayOutputStream();backup.create(output)
      val preview=backup.inspect(ByteArrayInputStream(output.toByteArray()))
      settings.putString("focus_settings",FocusCodec.encode(FocusSettings(workMinutes=10)))
      backup.restore(preview,false)
      val snapshot=FocusCodec.snapshot(settings.snapshot().asMap().entries.first { it.key.name=="focus_snapshot" }.value.toString())
      assertEquals(FocusStatus.IDLE,snapshot.status);assertEquals(45*60_000L,snapshot.plannedDurationMillis)
      assertEquals(1260,settings.snapshot().asMap().entries.first { it.key.name=="planner_bedtime_minutes" }.value)
      assertEquals("2026-10-08|focus|task_1\n2026-10-08|habit|1",settings.snapshot().asMap().entries.first { it.key.name=="planner_dismissals" }.value)
      db.notesDao().saveNote(db.notesDao().note(1)!!.copy(isLocked=true))
      val exporter=ExportRepository(db,security)
      val from=java.time.LocalDate.of(2020,1,1);val through=java.time.LocalDate.of(2030,1,1)
      assertTrue(runCatching { exporter.write(ExportKind.NOTES,from,through,null,ByteArrayOutputStream()) }.isFailure)
      assertTrue(runCatching { exporter.write(ExportKind.NOTE_CHECKLISTS,from,through,null,ByteArrayOutputStream()) }.isFailure)
      assertTrue(runCatching { backup.create(ByteArrayOutputStream()) }.isFailure)
      val incoming=backup.inspect(ByteArrayInputStream(forge(output.toByteArray()) { it.getJSONObject("tables").getJSONArray("notes").getJSONObject(0).put("isLocked",1) }))
      db.notesDao().saveNote(db.notesDao().note(1)!!.copy(isLocked=false))
      assertTrue(backup.requiresAuthentication(incoming))
      assertTrue(runCatching { backup.restore(incoming,false) }.isFailure)
    }
  }

  @Test fun mergeIdExhaustionRollsBackWithoutChangingExistingRecords() = runBlocking {
    fixture { db,backup,settings,_ ->
      val output=ByteArrayOutputStream();backup.create(output)
      val preview=backup.inspect(ByteArrayInputStream(output.toByteArray()))
      db.notesDao().saveNote(NoteEntity(id=Long.MAX_VALUE-1,title="Last safe ID"))
      settings.putString("display_name","Current name")
      assertTrue(runCatching { backup.restore(preview,true) }.isFailure)
      assertEquals("Last safe ID",db.notesDao().note(Long.MAX_VALUE-1)!!.title)
      assertEquals("Architecture",db.notesDao().note(1)!!.title)
      assertEquals(1,db.dao().tasks().first().size)
      assertEquals("Current name",settings.snapshot().asMap().entries.first { it.key.name=="display_name" }.value)
      db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
    }
  }

  private fun forge(source: ByteArray, mutate:(JSONObject)->Unit):ByteArray {
    val entries=mutableMapOf<String,ByteArray>()
    ZipInputStream(ByteArrayInputStream(source)).use { zip -> while(true) { val entry=zip.nextEntry?:break;entries[entry.name]=zip.readBytes() } }
    val data=JSONObject(entries.getValue("data.json").toString(Charsets.UTF_8));mutate(data)
    entries["data.json"]=data.toString().toByteArray(Charsets.UTF_8)
    val manifest=JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8)).put("dataSha256",FullBackup.sha256(entries.getValue("data.json")))
    entries["manifest.json"]=manifest.toString().toByteArray(Charsets.UTF_8)
    return ByteArrayOutputStream().also { result -> ZipOutputStream(result).use { zip -> entries.forEach { (name,bytes) -> zip.putNextEntry(ZipEntry(name));zip.write(bytes);zip.closeEntry() } } }.toByteArray()
  }
}
