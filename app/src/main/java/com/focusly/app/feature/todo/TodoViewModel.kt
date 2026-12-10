package com.focusly.app.feature.todo

import androidx.lifecycle.*
import androidx.room.withTransaction
import com.focusly.app.data.repository.LifeRepository
import com.focusly.app.core.alarms.AlarmScheduler
import com.focusly.app.core.database.*
import com.focusly.app.data.repository.LocalRepository
import com.focusly.app.domain.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class TodoViewModel
@Inject
constructor(
  private val repo: AppRepository,
  private val alarms: AlarmScheduler,
  local: LocalRepository,
  private val life: LifeRepository,
  private val db: FocuslyDatabase,
) : ViewModel() {
  val tasks = repo.tasks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val lists = repo.lists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val subtasks = life.subtasks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val error = MutableStateFlow<String?>(null)

  init {
    viewModelScope.launch {
      local.ensureLists()
      alarms.restoreAll()
    }
  }

  fun save(task: TaskEntity, onSaved: () -> Unit = {}) {
    viewModelScope.launch {
      runCatching {
          val id =
            repo.saveTask(
              task.copy(title = task.title.trim(), updatedAt = System.currentTimeMillis())
            )
          alarms.scheduleTask(task.copy(id = id))
          onSaved()
        }
        .onFailure { error.value = it.message ?: "Could not save task" }
    }
  }

  fun saveWithSubtasks(task: TaskEntity, children: List<TaskSubtaskEntity>, onSaved: () -> Unit) {
    viewModelScope.launch {
      runCatching {
        require(task.title.isNotBlank())
        val retainedChildren = children.filter { it.title.isNotBlank() }
        val retainedIds = retainedChildren.map { it.id }.toSet()
        val saved = db.withTransaction {
          val id = repo.saveTask(task.copy(title=task.title.trim(),updatedAt=System.currentTimeMillis()))
          val existing = life.dao.subtaskSnapshot(id)
          existing.filter { it.id !in retainedIds }.forEach { life.dao.deleteSubtask(it.id) }
          retainedChildren.forEachIndexed { index, child -> life.saveSubtask(child.copy(taskId=id,position=index)) }
          task.copy(id=id)
        }
        alarms.scheduleTask(saved)
        onSaved()
      }.onFailure { error.value=it.message?:"Could not save task" }
    }
  }

  fun togglePin(task:TaskEntity) = save(task.copy(isPinned=!task.isPinned))

  fun toggle(task: TaskEntity) =
    save(
      task.copy(
        completed = !task.completed,
        completedAt = if (task.completed) null else System.currentTimeMillis(),
      )
    )

  fun delete(task: TaskEntity, onDeleted: () -> Unit = {}) {
    viewModelScope.launch {
      alarms.cancelTask(task.id)
      repo.deleteTask(task.id)
      onDeleted()
    }
  }

  fun duplicate(task: TaskEntity, onSaved: () -> Unit = {}) =
    saveWithSubtasks(
      task.copy(
        id = 0,
        title = "${task.title} (copy)",
        scheduledAt = null,
        completed = false,
        completedAt = null,
        repeatDays = "",
        lastFiredAt = null,
      ),
      subtasks.value.filter {it.taskId==task.id}.map {it.copy(id=0,taskId=0,createdAt=System.currentTimeMillis(),updatedAt=System.currentTimeMillis())},
      onSaved,
    )

  fun saveList(list: TaskListEntity) {
    viewModelScope.launch { repo.saveList(list) }
  }

  fun deleteList(list: TaskListEntity, deleteTasks: Boolean) {
    viewModelScope.launch {
      if (deleteTasks)
        tasks.value.filter { it.listId == list.id }.forEach { alarms.cancelTask(it.id) }
      repo.deleteList(list.id, deleteTasks)
    }
  }
}
