package com.focusly.app.data.repository

import androidx.room.withTransaction
import com.focusly.app.core.database.*
import java.net.URI
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LifeRepository @Inject constructor(private val db: FocuslyDatabase) {
  val dao get() = db.lifeDao()
  val categories get() = dao.habitCategories()
  val subtasks get() = dao.subtasks()
  val bookmarkCategories get() = dao.bookmarkCategories()

  suspend fun ensureDefaults() = db.withTransaction {
    if (dao.allHabitCategories().isEmpty()) {
      listOf("Health", "Study", "Work", "Fitness", "Mindfulness", "Personal", "Finance")
        .forEach { dao.saveHabitCategory(HabitCategoryEntity(name = it)) }
    }
  }

  suspend fun saveCategory(category: HabitCategoryEntity): Long {
    require(category.name.isNotBlank()) { "Enter a category name." }
    return dao.saveHabitCategory(category.copy(name = category.name.trim()))
  }

  suspend fun saveSubtask(subtask: TaskSubtaskEntity): Long {
    require(subtask.title.isNotBlank()) { "Enter a subtask title." }
    require(db.dao().getTask(subtask.taskId) != null) { "Save the parent task first." }
    return dao.saveSubtask(subtask.copy(title = subtask.title.trim(), updatedAt = System.currentTimeMillis()))
  }

  suspend fun reorderSubtasks(taskId: Long, ids: List<Long>) = db.withTransaction {
    val items = dao.subtaskSnapshot(taskId)
    require(ids.toSet() == items.map { it.id }.toSet() && ids.size == items.size) { "The subtask list changed. Try again." }
    val byId = items.associateBy { it.id }
    ids.forEachIndexed { index, id -> dao.saveSubtask(byId.getValue(id).copy(position = index)) }
  }

  suspend fun saveBookmark(bookmark: BookmarkEntity, tagNames: List<String>): Long = db.withTransaction {
    val url = normalizeBookmarkUrl(bookmark.url)
    val stored = bookmark.copy(url = url, title = bookmark.title.trim().ifEmpty { URI(url).host }, updatedAt = System.currentTimeMillis())
    val result = dao.saveBookmark(stored)
    val id = if (stored.id == 0L) result else stored.id
    dao.clearBookmarkTags(id)
    val notes = db.notesDao()
    val tags = tagNames.map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
    val refs = tags.map { name ->
      val normalized = name.lowercase(Locale.ROOT)
      val tagId = notes.tagByName(normalized)?.id
        ?: notes.insertTag(TagEntity(name = name, normalizedName = normalized)).let { inserted ->
          if (inserted != -1L) inserted else notes.tagByName(normalized)!!.id
        }
      BookmarkTagCrossRef(id, tagId)
    }
    dao.saveBookmarkTags(refs)
    id
  }

  suspend fun savePlanner(entry: PlannerEntryEntity): Long {
    require(entry.title.isNotBlank()) { "Enter a plan title." }
    LocalDate.parse(entry.date)
    require(entry.timeMinutes == null || entry.timeMinutes in 0..1439)
    require(entry.durationMinutes in 1..1440)
    return dao.savePlannerEntry(entry.copy(title = entry.title.trim(), updatedAt = System.currentTimeMillis()))
  }
}

fun normalizeBookmarkUrl(raw: String): String {
  val text = raw.trim()
  val candidate = if (text.contains("://")) text else "https://$text"
  val uri = runCatching { URI(candidate) }.getOrNull()
  require(uri != null && uri.scheme.lowercase(Locale.ROOT) in setOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null) {
    "Enter a valid http or https website address."
  }
  return uri.toASCIIString()
}
