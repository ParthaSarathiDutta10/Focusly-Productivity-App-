package com.focusly.app.core.backup

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focusly.app.BuildConfig
import com.focusly.app.core.alarms.AlarmScheduler
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.database.FocuslyDatabase
import com.focusly.app.core.datastore.SettingsStore
import com.focusly.app.core.security.SecurityController
import com.focusly.app.feature.focus.FocusCodec
import com.focusly.app.feature.focus.FocusController
import com.focusly.app.feature.finance.FinanceMath
import com.focusly.app.feature.finance.FinanceSchedules
import com.focusly.app.feature.goals.GoalMath
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.*
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupPreview(val createdAt: String, val appVersion: String, val schemaVersion: Int,
  val counts: Map<String, Int>, internal val data: JSONObject, internal val preferences: Map<String, Any>) {
  val totalRecords: Int get() = counts.values.sum()
}
data class RestoreResult(val records: Int, val safetyFile: File, val remindersRestored: Boolean)
enum class BackupFormat(val extension: String, val mimeType: String) {
  CSV("csv", "text/csv"),
  ARCHIVE("focuslybackup", "application/zip"),
  JSON("json", "application/json"),
}
private data class BackupColumn(val name: String, val type: String, val required: Boolean, val primary: Int)
private data class BackupReference(val column: String, val table: String, val parentColumn: String)
private data class BackupTable(val name: String, val columns: List<BackupColumn>, val references: List<BackupReference>, val unique: List<List<String>>)

/** A versioned, device-independent snapshot of all registered Room tables, never raw WAL files. */
@Singleton
class FullBackup @Inject constructor(
  @ApplicationContext private val context: Context,
  private val db: FocuslyDatabase,
  private val settings: SettingsStore,
  private val alarms: AlarmScheduler,
  private val audio: AudioEngine,
  private val focus: FocusController,
  private val security: SecurityController,
) {
  private val operation = Mutex()
  private val settingTypes = mapOf(
    "display_name" to "String", "premium_access" to "Boolean", "habit_celebration" to "Boolean",
    "focus_settings" to "String", "sounds_active_tracks" to "String", "sounds_master_volume" to "Float",
    "sounds_fade" to "Boolean", "sounds_session_minutes" to "Long", "security_app" to "Boolean",
    "security_finance" to "Boolean", "security_journal" to "Boolean", "security_backup" to "Boolean",
    "security_timeout" to "Long", "security_on_close" to "Boolean", "planner_bedtime_minutes" to "Int",
    "planner_dismissals" to "String",
  )

  suspend fun requiresAuthentication(preview: BackupPreview? = null): Boolean = withContext(Dispatchers.IO) {
    val state = security.state.first { it.loaded }
    val incomingPrivate = preview?.let { incoming ->
      incoming.preferences.any { (key, value) -> key in setOf("security_app", "security_finance", "security_journal", "security_backup") && value == true } ||
        listOf("notes", "journal_entries").any { name -> incoming.data.getJSONObject("tables").getJSONArray(name).let { rows ->
          (0 until rows.length()).any { rows.getJSONObject(it).getLong("isLocked") == 1L }
        } }
    } ?: false
    incomingPrivate || state.app || state.finance || state.journal || state.backup || db.openHelper.writableDatabase
      .query("SELECT (SELECT COUNT(*) FROM notes WHERE isLocked=1)+(SELECT COUNT(*) FROM journal_entries WHERE isLocked=1)")
      .use { it.moveToFirst(); it.getLong(0) > 0 }
  }

  suspend fun create(output: OutputStream, format: BackupFormat = BackupFormat.ARCHIVE) = operation.withLock { withContext(Dispatchers.IO) {
    require(security.state.first { it.loaded }.accessible("backup", requiresAuthentication())) { "Unlock Backup & Restore before exporting private data." }
    createUnlocked(output, format)
  } }

  suspend fun exportSafety(source: File, output: OutputStream) = withContext(Dispatchers.IO) {
    val directory = File(context.filesDir, "restore-safety").canonicalFile
    require(source.canonicalFile.parentFile == directory && source.isFile) { "Invalid safety backup." }
    val preview = source.inputStream().use { inspect(it) }
    require(security.state.first { it.loaded }.accessible("backup", requiresAuthentication(preview))) { "Unlock Backup & Restore before exporting private data." }
    source.inputStream().use { it.copyTo(output) }
  }

  private suspend fun createUnlocked(output: OutputStream, format: BackupFormat = BackupFormat.ARCHIVE) {
    val schema = schema()
    val tables = JSONObject()
    var totalRows = 0
    db.withTransaction {
      val sql = db.openHelper.writableDatabase
      schema.forEach { table ->
        val rows = JSONArray()
        sql.query("SELECT * FROM `${table.name}`").use { cursor ->
          while (cursor.moveToNext()) {
            require(rows.length() < MAX_ROWS && totalRows < MAX_TOTAL_ROWS) { "Too many records in backup." }
            val row = JSONObject()
            table.columns.forEach { column ->
              val index = cursor.getColumnIndexOrThrow(column.name)
              row.put(column.name, when (cursor.getType(index)) {
                Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
                Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
                else -> error("Attachment blobs require a newer backup format.")
              })
            }
            rows.put(row)
            totalRows++
          }
        }
        tables.put(table.name, rows)
      }
    }
    val preferences = JSONObject()
    settings.snapshot().asMap().forEach { (key, value) ->
      settingTypes[key.name]?.let { type -> preferences.put(key.name, JSONObject().put("type", type).put("value", value)) }
    }
    val data = JSONObject().put("tables", tables).put("settings", preferences)
    val counts = JSONObject()
    schema.forEach { counts.put(it.name, tables.getJSONArray(it.name).length()) }
    val manifest = JSONObject().put("schemaVersion", 1).put("databaseVersion", 3)
      .put("appVersion", BuildConfig.VERSION_NAME).put("createdAt", Instant.now().toString())
      .put("recordCounts", counts)
    when (format) {
      BackupFormat.CSV -> CsvBackup.write(output, data, manifest)
      BackupFormat.ARCHIVE -> writeArchive(output, data, manifest)
      BackupFormat.JSON -> {
        val payload = data.toString().toByteArray(Charsets.UTF_8)
        require(payload.size <= MAX_BYTES) { "Backup data exceeds 64 MiB." }
        manifest.put("dataSha256", sha256(payload))
        output.write(JSONObject().put("manifest", manifest).put("data", data).toString().toByteArray(Charsets.UTF_8))
      }
    }
  }

  private fun writeArchive(output: OutputStream, data: JSONObject, manifest: JSONObject) {
    val payload = data.toString().toByteArray(Charsets.UTF_8)
    require(payload.size <= MAX_BYTES) { "Backup data exceeds 64 MiB." }
    val metadata = manifest.put("dataSha256", sha256(payload)).toString().toByteArray(Charsets.UTF_8)
    ZipOutputStream(output).use { zip ->
      listOf("manifest.json" to metadata, "data.json" to payload).forEach { (name, bytes) ->
        zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
      }
    }
  }

  suspend fun inspect(input: InputStream): BackupPreview = withContext(Dispatchers.IO) {
    val current = schema()
    val (manifest, data) = input.buffered().use { stream ->
      stream.mark(2)
      val first = stream.read(); val second = stream.read()
      val archive = first == 'P'.code && second == 'K'.code
      val json = first == '{'.code
      stream.reset()
      if (archive) readArchive(stream) else if (json) readJson(stream) else CsvBackup.read(stream, current.map { it.name }, settingTypes.keys)
    }
    val databaseVersion = manifest.getInt("databaseVersion")
    require(manifest.getInt("schemaVersion") == 1 && databaseVersion in 2..3) { "Unsupported backup version. Update Focusly first." }
    Instant.parse(manifest.getString("createdAt"))
    val tables = data.getJSONObject("tables")
    if (databaseVersion == 2) {
      val savings = tables.getJSONArray("savings_goals")
      for (i in 0 until savings.length()) {
        savings.getJSONObject(i).put("categoryId", JSONObject.NULL)
      }
    }
    validateTables(current, tables)
    val counts = current.associate { it.name to tables.getJSONArray(it.name).length() }
    val expectedCounts = manifest.getJSONObject("recordCounts")
    require(expectedCounts.keys().asSequence().toSet() == counts.keys && counts.all { (name, count) ->
      expectedCounts.getInt(name) == count
    }) { "Record counts do not match." }
    val preferences = decodeSettings(data.getJSONObject("settings"))
    BackupPreview(manifest.getString("createdAt"), manifest.getString("appVersion"), 1, counts, data, preferences)
  }

  private fun readArchive(input: InputStream): BackupDocument {
    val entries = mutableMapOf<String, ByteArray>()
    var total = 0
    ZipInputStream(input).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        require(validEntryName(entry.name) && !entry.isDirectory) { "Invalid backup entry path." }
        require(entry.name in setOf("manifest.json", "data.json") && entry.name !in entries) { "Unexpected or duplicate backup entry." }
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
          val read = zip.read(buffer)
          if (read < 0) break
          total += read
          val entryLimit = if (entry.name == "manifest.json") 32_768 else MAX_BYTES
          require(total <= MAX_BYTES + 32_768 && bytes.size() + read <= entryLimit) { "Backup exceeds safe size limits." }
          bytes.write(buffer, 0, read)
        }
        entries[entry.name] = bytes.toByteArray()
        zip.closeEntry()
      }
    }
    require(entries.keys == setOf("manifest.json", "data.json")) { "Backup is incomplete." }
    val manifest = JSONObject(entries.getValue("manifest.json").toString(Charsets.UTF_8))
    val payload = entries.getValue("data.json")
    require(sha256(payload) == manifest.getString("dataSha256")) { "Backup checksum does not match." }
    return BackupDocument(manifest, JSONObject(payload.toString(Charsets.UTF_8)))
  }

  private fun readJson(input: InputStream): BackupDocument {
    val bytes = input.readBytes()
    require(bytes.size <= MAX_BYTES + 32_768) { "Backup exceeds safe size limits." }
    val document = JSONObject(bytes.toString(Charsets.UTF_8))
    require(document.keys().asSequence().toSet() == setOf("manifest", "data")) { "Invalid JSON backup." }
    val manifest = document.getJSONObject("manifest")
    val data = document.getJSONObject("data")
    require(sha256(data.toString().toByteArray(Charsets.UTF_8)) == manifest.getString("dataSha256")) { "Backup checksum does not match." }
    return BackupDocument(manifest, data)
  }

  suspend fun restore(preview: BackupPreview, merge: Boolean): RestoreResult = operation.withLock { withContext(Dispatchers.IO) {
    require(security.state.first { it.loaded }.accessible("backup", requiresAuthentication(preview))) { "Unlock Backup & Restore before restoring protected data." }
    val schema = schema()
    validateTables(schema, preview.data.getJSONObject("tables"))
    val safetyDirectory = File(context.filesDir, "restore-safety").apply { mkdirs() }
    val safety = File(safetyDirectory, "before-restore-${System.currentTimeMillis()}.focuslybackup")
    safety.outputStream().use { createUnlocked(it) }
    val oldTasks = db.dao().tasks().first()
    val oldHabits = db.dao().habits().first()
    val mappings = mutableMapOf<String, Map<Long, Long>>()
    audio.prepareForRestore()
    focus.resetAfterRestore()
    // A restore attempt ends live timers even if it rolls back. Never resurrect stale RUNNING state.
    val oldSettings = settings.snapshot().asMap().mapKeys { it.key.name }
    oldTasks.forEach { alarms.cancelTask(it.id) }
    oldHabits.forEach { alarms.cancelHabit(it.id) }
    try {
      db.withTransaction {
        val sql = db.openHelper.writableDatabase
        sql.execSQL("PRAGMA defer_foreign_keys=ON")
        val ordered = dependencyOrder(schema)
        if (!merge) ordered.asReversed().forEach { sql.execSQL("DELETE FROM `${it.name}`") }
        // Every numeric ID is allocated before insertion, including self-referencing goal trees.
        ordered.forEach { table ->
          if (table.columns.any { it.name == "id" && it.primary > 0 }) {
            var next = if (merge) scalar(sql, "SELECT COALESCE(MAX(id),0) FROM `${table.name}`") else 0
            val rows = preview.data.getJSONObject("tables").getJSONArray(table.name)
            if (merge) require(next >= 0 && rows.length().toLong() < Long.MAX_VALUE - next) { "No safe record IDs remain in ${table.name}." }
            mappings[table.name] = (0 until rows.length()).associate { index ->
              val oldId = rows.getJSONObject(index).getLong("id")
              oldId to if (merge) Math.addExact(next, 1L).also { require(it < Long.MAX_VALUE); next = it } else oldId
            }.toMutableMap()
          }
        }
        ordered.forEach { table ->
          val rows = preview.data.getJSONObject("tables").getJSONArray(table.name)
          for (index in 0 until rows.length()) {
            val row = JSONObject(rows.getJSONObject(index).toString())
            val oldId = if (row.has("id")) row.getLong("id") else null
            oldId?.let { row.put("id", mappings.getValue(table.name).getValue(it)) }
            table.references.forEach { reference ->
              if (!row.isNull(reference.column) && reference.parentColumn == "id") {
                val id = row.getLong(reference.column)
                row.put(reference.column, mappings.getValue(reference.table).getValue(id))
              }
            }
            if (table.name == "finance_budgets" && row.getLong("categoryKey") != 0L)
              row.put("categoryKey", mappings.getValue("finance_categories").getValue(row.getLong("categoryKey")))
            if (table.name == "tasks") row.put("lastFiredAt", JSONObject.NULL)
            if (table.name == "detox_sessions" && row.getString("status") == "ACTIVE") {
              row.put("status", "CANCELLED"); row.put("completedAt", System.currentTimeMillis())
            }
            val match = if (merge && oldId != null) uniqueExisting(sql, table, row) else null
            if (match != null) {
              (mappings.getValue(table.name) as MutableMap<Long, Long>)[oldId!!] = match
              continue
            }
            sql.insert(table.name, if (merge && oldId == null) SQLiteDatabase.CONFLICT_IGNORE else SQLiteDatabase.CONFLICT_ABORT,
              values(table, row))
          }
        }
        sql.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) { "Restored relationships failed validation." } }
        val restoredSettings = preview.preferences.toMutableMap()
        (restoredSettings["focus_settings"] as? String)?.let { encoded ->
          val value = FocusCodec.settings(encoded)
          restoredSettings["focus_settings"] = FocusCodec.encode(value.copy(objectiveTaskId =
            if (value.objectiveTaskId == 0L) 0 else mappings["tasks"]?.get(value.objectiveTaskId) ?: 0))
        }
        // DataStore's single atomic edit commits while the Room transaction is still rollback-able.
        settings.restoreValues(if (merge) restoredSettings.filterKeys { it !in oldSettings } else restoredSettings, replace = !merge)
      }
    } catch (failure: Throwable) {
      settings.restoreValues(oldSettings, replace = true)
      focus.resetAfterRestore()
      audio.restoreSettingsAfterBackup()
      runCatching { alarms.restoreAll() }
      throw failure
    }
    focus.resetAfterRestore()
    val scheduled = runCatching { alarms.restoreAll(); focus.restoreScheduling(false); FinanceSchedules.schedule(context) }.isSuccess
    withContext(Dispatchers.Main) { audio.restoreSettingsAfterBackup() }
    security.lock()
    // Keep the latest three private safety backups; the UI can export the newest one.
    safetyDirectory.listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
    RestoreResult(preview.totalRecords, safety, scheduled)
  } }

  private fun schema(): List<BackupTable> {
    val sql = db.openHelper.writableDatabase
    val names = mutableListOf<String>()
    sql.query("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('room_master_table','android_metadata') ORDER BY name").use {
      while (it.moveToNext()) names.add(it.getString(0))
    }
    require(names.size == 32 && names.all { it.matches(Regex("[a-z_]+")) }) { "Database schema is not supported by this backup version." }
    return names.map { name ->
      val columns = mutableListOf<BackupColumn>()
      sql.query("PRAGMA table_info(`$name`)").use { while (it.moveToNext()) columns.add(BackupColumn(it.getString(1), it.getString(2), it.getInt(3) == 1, it.getInt(5))) }
      val references = mutableListOf<BackupReference>()
      sql.query("PRAGMA foreign_key_list(`$name`)").use { while (it.moveToNext()) references.add(BackupReference(it.getString(3), it.getString(2), it.getString(4))) }
      val indexes = mutableListOf<List<String>>()
      sql.query("PRAGMA index_list(`$name`)").use { cursor -> while (cursor.moveToNext()) {
        if (cursor.getInt(2) == 1 && cursor.getString(3) != "pk") {
          val indexName = cursor.getString(1)
          val fields = mutableListOf<String>()
          sql.query("PRAGMA index_info(`$indexName`)").use { while (it.moveToNext()) fields.add(it.getString(2)) }
          indexes.add(fields)
        }
      } }
      BackupTable(name, columns, references, indexes)
    }
  }

  private fun validateTables(schema: List<BackupTable>, tables: JSONObject) {
    require(tables.keys().asSequence().toSet() == schema.map { it.name }.toSet()) { "Backup tables do not match this database version." }
    var count = 0
    schema.forEach { table ->
      val rows = tables.getJSONArray(table.name)
      count += rows.length()
      require(rows.length() <= MAX_ROWS && count <= MAX_TOTAL_ROWS) { "Too many records in backup." }
      val keys = mutableSetOf<String>()
      val uniqueKeys = table.unique.map { mutableSetOf<String>() }
      for (index in 0 until rows.length()) {
        val row = rows.getJSONObject(index)
        require(row.keys().asSequence().toSet() == table.columns.map { it.name }.toSet()) { "Invalid fields in ${table.name}." }
        table.columns.forEach { column ->
          val value = row.get(column.name)
          if (value == JSONObject.NULL) require(!column.required) { "Missing ${column.name}." }
          else when (column.type) {
            "INTEGER" -> require(value is Number && value.toString().toLongOrNull() != null) { "Invalid integer field." }
            "REAL" -> require(value is Number && value.toDouble().isFinite()) { "Invalid decimal field." }
            "TEXT" -> require(value is String && value.length <= 1_000_000) { "Invalid text field." }
            else -> error("Unsupported field type.")
          }
          if (value != JSONObject.NULL && column.name in setOf("date", "localDate", "startDate", "deadline", "dueDate", "anchorDate", "nextDate", "lastGeneratedPeriod", "recurringPeriod")) LocalDate.parse(value.toString())
          if (value != JSONObject.NULL && column.name == "monthKey") YearMonth.parse(value.toString())
          if (value != JSONObject.NULL && column.name in setOf("amountMinor", "targetAmountMinor", "limitMinor")) require((value as Number).toLong() in 1..FinanceMath.MAX_AMOUNT_MINOR) { "Money amount is outside supported bounds." }
          if (value != JSONObject.NULL && column.name in setOf("timeMinutes", "reminderMinutes")) require((value as Number).toLong() in 0..1439) { "Invalid clock time." }
          if (value != JSONObject.NULL && (column.name.startsWith("is") || column.name in setOf("completed", "enabled", "archived", "alarmEnabled", "fullscreen", "booleanValue"))) require((value as Number).toLong() in 0..1) { "Invalid boolean field." }
        }
        val primary = table.columns.filter { it.primary > 0 }.sortedBy { it.primary }.map { row.get(it.name).toString() }
        require(keys.add(primary.joinToString("\u0000"))) { "Duplicate primary record." }
        if (row.has("id")) require(row.getLong("id") in 1 until Long.MAX_VALUE) { "Invalid record ID." }
        when (table.name) {
          "finance_transactions" -> require(row.getString("type") in FinanceMath.transactionTypes)
          "finance_categories" -> require(row.getString("type") in FinanceMath.categoryTypes)
          "recurring_transactions" -> {
            require(row.getString("type") in FinanceMath.transactionTypes && row.getString("cadence") in FinanceMath.cadences)
            require(row.getLong("intervalCount") in 1..365)
            val next = LocalDate.parse(row.getString("nextDate"))
            require(next >= LocalDate.parse(row.getString("anchorDate")))
            if (!row.isNull("lastGeneratedPeriod")) require(next > LocalDate.parse(row.getString("lastGeneratedPeriod")))
          }
          "notes" -> require(row.getString("noteType") in setOf("TEXT", "CHECKLIST") && row.getString("contentFormat") == "MARKDOWN")
          "journal_entries" -> require(row.getString("mood") in setOf("EXCELLENT", "HAPPY", "CALM", "NEUTRAL", "TIRED", "STRESSED", "SAD"))
          "focus_sessions" -> {
            require(row.getString("type") in setOf("WORK", "SHORT_BREAK", "LONG_BREAK") && row.getString("status") in setOf("COMPLETED", "INTERRUPTED"))
            require(row.getLong("plannedDurationMillis") in 1..14_400_000 && row.getLong("actualDurationMillis") >= 0)
            require(row.getLong("startedAt") > 0 && row.getLong("completedAt") >= row.getLong("startedAt"))
          }
          "detox_sessions" -> {
            require(row.getString("status") in setOf("ACTIVE", "COMPLETED", "CANCELLED"))
            require(row.getLong("endsAt") > row.getLong("startedAt") && row.getLong("startedAt") > 0)
          }
          "goals" -> {
            val type = row.getString("goalType")
            GoalMath.value(row.getString("currentValue"), type)
            require(GoalMath.value(row.getString("targetValue"), type).signum() > 0)
            if (!row.isNull("deadline")) require(LocalDate.parse(row.getString("deadline")) >= LocalDate.parse(row.getString("startDate")))
          }
          "habits" -> validateHabit(row)
          "habit_entries" -> if (!row.isNull("numericValue")) require(row.getDouble("numericValue") >= 0)
          "app_quotas" -> require(row.getLong("limitMinutes") in 1..1440 && row.getString("packageName").isNotBlank())
          "planner_entries" -> require(row.getLong("durationMinutes") in 1..1440)
          "sound_mix_tracks" -> require(row.getDouble("volume") in 0.0..1.0)
        }
        table.unique.forEachIndexed { i, fields -> if (fields.none { row.isNull(it) })
          require(uniqueKeys[i].add(fields.joinToString("\u0000") { row.get(it).toString() })) { "Duplicate unique record." }
        }
      }
    }
    schema.forEach { table ->
      table.references.forEach { reference ->
        val parent = tables.getJSONArray(reference.table)
        val ids = (0 until parent.length()).map { parent.getJSONObject(it).get(reference.parentColumn).toString() }.toSet()
        val rows = tables.getJSONArray(table.name)
        for (i in 0 until rows.length()) require(rows.getJSONObject(i).isNull(reference.column) || rows.getJSONObject(i).get(reference.column).toString() in ids) { "Broken relationship in ${table.name}." }
      }
    }
    val categories = tables.getJSONArray("finance_categories")
    val categoryTypes = (0 until categories.length()).associate { categories.getJSONObject(it).let { row -> row.getLong("id") to row.getString("type") } }
    val savings = tables.getJSONArray("savings_goals")
    for (i in 0 until savings.length()) {
      val row = savings.getJSONObject(i)
      require(row.isNull("categoryId") || categoryTypes[row.getLong("categoryId")] == "SAVINGS") { "Savings category type does not match its vault." }
    }
    val budgets = tables.getJSONArray("finance_budgets")
    for (i in 0 until budgets.length()) require(budgets.getJSONObject(i).getLong("categoryKey").let { it == 0L || categoryTypes[it] == "EXPENSE" })
    listOf("finance_transactions", "recurring_transactions").forEach { name ->
      val rows = tables.getJSONArray(name)
      for (i in 0 until rows.length()) require(rows.getJSONObject(i).let { categoryTypes[it.getLong("categoryId")] == it.getString("type") }) { "Finance category type does not match its transaction." }
    }
    val lists = tables.getJSONArray("task_lists")
    require(lists.length() == 0 || (0 until lists.length()).any { lists.getJSONObject(it).getLong("id") == 1L }) { "Default task list is missing." }
    val goals = tables.getJSONArray("goals")
    val goalTypes = (0 until goals.length()).associate { goals.getJSONObject(it).let { row -> row.getLong("id") to row.getString("goalType") } }
    val progress = tables.getJSONArray("goal_progress_entries")
    for (i in 0 until progress.length()) progress.getJSONObject(i).let { row ->
      GoalMath.value(row.getString("value"), goalTypes.getValue(row.getLong("goalId")))
    }
    val parents = (0 until goals.length()).associate { goals.getJSONObject(it).getLong("id") to goals.getJSONObject(it).let { row -> if (row.isNull("parentGoalId")) null else row.getLong("parentGoalId") } }
    parents.keys.forEach { id -> var current: Long? = id; val seen = mutableSetOf<Long>()
      while (current != null) { require(seen.add(current)) { "Goal hierarchy contains a cycle." }; current = parents[current] }
    }
  }

  private fun validateHabit(row: JSONObject) {
    require(row.getString("type") in setOf("YES_NO", "MEASURABLE"))
    require(row.getString("targetType") in setOf("AT_LEAST", "AT_MOST", "EXACTLY"))
    require(row.getDouble("targetValue") >= 0)
    val frequency = row.getString("frequencyType")
    require(frequency in setOf("DAILY", "EVERY_N_DAYS", "WEEKLY_COUNT", "MONTHLY_COUNT", "COUNT_IN_N_DAYS", "WEEKDAYS"))
    val count = row.getLong("frequencyCount"); val interval = row.getLong("frequencyInterval")
    require(count > 0 && interval in 1..Int.MAX_VALUE.toLong())
    if (frequency == "WEEKLY_COUNT") require(count <= 7)
    if (frequency == "MONTHLY_COUNT") require(count <= 28)
    if (frequency == "COUNT_IN_N_DAYS") require(count <= interval)
    listOf("weekdays", "reminderDays").forEach { key ->
      val days = row.getString(key)
      require(days.isBlank() || days.split(',').all { it.toIntOrNull() in 1..7 }) { "Invalid habit weekday." }
    }
    if (frequency == "WEEKDAYS") require(row.getString("weekdays").isNotBlank())
    if (!row.isNull("reminderMinutes")) require(row.getString("reminderDays").isNotBlank())
  }

  private fun decodeSettings(settings: JSONObject): Map<String, Any> = settings.keys().asSequence().associateWith { key ->
    val item = settings.getJSONObject(key)
    val type = settingTypes[key] ?: error("Unknown backup setting.")
    require(item.getString("type") == type)
    when (type) {
      "String" -> item.getString("value").also { require(it.length <= 1_000_000) }
      "Boolean" -> item.getBoolean("value")
      "Int" -> item.getInt("value").also { if (key == "planner_bedtime_minutes") require(it in 0..1439) }
      "Long" -> item.getLong("value").also {
        if (key == "sounds_session_minutes") require(it in 1..1440)
        if (key == "security_timeout") require(it in setOf(0L, 30_000L, 60_000L, 300_000L))
      }
      "Float" -> item.getDouble("value").toFloat().also { require(it.isFinite() && it in 0f..1f) }
      else -> error("Unknown settings type.")
    }
  }

  private fun dependencyOrder(schema: List<BackupTable>): List<BackupTable> {
    val remaining = schema.toMutableList(); val ordered = mutableListOf<BackupTable>()
    while (remaining.isNotEmpty()) {
      val next = remaining.firstOrNull { table ->
        table.references.all { it.table == table.name || ordered.any { row -> row.name == it.table } } &&
          (table.name != "finance_budgets" || ordered.any { it.name == "finance_categories" })
      }
        ?: error("Unsupported cyclic table relationships.")
      ordered.add(next); remaining.remove(next)
    }
    return ordered
  }

  private fun uniqueExisting(sql: SupportSQLiteDatabase, table: BackupTable, row: JSONObject): Long? {
    table.unique.forEach { fields ->
      if (fields.none { row.isNull(it) }) {
        sql.query("SELECT id FROM `${table.name}` WHERE ${fields.joinToString(" AND ") { "`$it`=?" }} LIMIT 1",
          fields.map { row.get(it) }.toTypedArray()).use { if (it.moveToFirst()) return it.getLong(0) }
      }
    }
    return null
  }

  private fun values(table: BackupTable, row: JSONObject): ContentValues = ContentValues().apply {
    table.columns.forEach { column ->
      if (row.isNull(column.name)) putNull(column.name)
      else when (column.type) {
        "INTEGER" -> put(column.name, row.getLong(column.name))
        "REAL" -> put(column.name, row.getDouble(column.name))
        else -> put(column.name, row.getString(column.name))
      }
    }
  }

  private fun scalar(sql: SupportSQLiteDatabase, query: String): Long = sql.query(query).use { it.moveToFirst(); it.getLong(0) }

  companion object {
    const val MAX_BYTES = 64 * 1024 * 1024
    const val MAX_ROWS = 100_000
    const val MAX_TOTAL_ROWS = 200_000
    fun validEntryName(name: String): Boolean = name.isNotBlank() && !name.contains('/') && !name.contains('\\') && name != "." && name != ".." && !name.contains('\u0000')
    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
  }
}
