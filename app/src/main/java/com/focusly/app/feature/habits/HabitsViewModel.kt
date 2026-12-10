package com.focusly.app.feature.habits

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.alarms.AlarmScheduler
import com.focusly.app.core.database.HabitCategoryEntity
import com.focusly.app.data.repository.LifeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import com.focusly.app.core.database.HabitEntity
import com.focusly.app.core.database.HabitEntryEntity
import com.focusly.app.core.datastore.SettingsStore
import com.focusly.app.domain.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HabitDraft(
  val original: HabitEntity? = null,
  val type: String = "YES_NO",
  val name: String = "",
  val question: String = "",
  val color: Long = 0xFFCCB9FF,
  val unit: String = "min",
  val target: String = "45",
  val targetType: String = "AT_LEAST",
  val frequencyType: String = "DAILY",
  val count: String = "3",
  val interval: String = "3",
  val weekdays: Set<Int> = (1..7).toSet(),
  val reminderMinutes: Int? = null,
  val reminderDays: Set<Int> = (1..7).toSet(),
  val notes: String = "",
  val categoryId: Long? = null,
) {
  fun entity(): HabitEntity =
    (original ?: HabitEntity(name = name.trim())).copy(
      name = name.trim(),
      question = question.trim(),
      type = type,
      colorArgb = color,
      unit = if (type == "MEASURABLE") unit.trim() else "",
      targetValue = if (type == "MEASURABLE") target.toDouble() else 1.0,
      targetType = targetType,
      frequencyType = frequencyType,
      frequencyCount = count.toIntOrNull() ?: 1,
      frequencyInterval = interval.toIntOrNull() ?: 1,
      weekdays = weekdays.sorted().joinToString(","),
      reminderMinutes = reminderMinutes,
      reminderDays = reminderDays.sorted().joinToString(","),
      notes = notes.trim(),
      categoryId = categoryId,
    )

  companion object {
    fun from(habit: HabitEntity) =
      HabitDraft(
        habit,
        habit.type,
        habit.name,
        habit.question,
        habit.colorArgb,
        habit.unit,
        formatHabitNumber(habit.targetValue),
        habit.targetType,
        habit.frequencyType,
        habit.frequencyCount.toString(),
        habit.frequencyInterval.toString(),
        HabitCalculations.days(habit.weekdays),
        habit.reminderMinutes,
        HabitCalculations.days(habit.reminderDays),
        habit.notes,
        habit.categoryId,
      )
  }
}

fun formatHabitNumber(value: Double): String =
  if (value == value.toLong().toDouble()) value.toLong().toString()
  else "%.1f".format(java.util.Locale.US, value)

data class HabitLogTarget(val habitId: Long, val date: LocalDate)

data class HabitLocalState(
  val screen: String = "LIST",
  val activeId: Long? = null,
  val draft: HabitDraft = HabitDraft(),
  val selectedDate: LocalDate = LocalDate.now(),
  val filter: String = "ACTIVE",
  val categoryId: Long? = null,
  val status: String = "ALL",
  val logTarget: HabitLogTarget? = null,
  val error: String? = null,
  val busy: Boolean = false,
  val message: String? = null,
  val celebration: Int = 0,
  val scorePeriod: String = "Month",
  val historyPeriod: String = "Day",
)

data class HabitUiState(
  val habits: List<HabitEntity> = emptyList(),
  val entries: List<HabitEntryEntity> = emptyList(),
  val local: HabitLocalState = HabitLocalState(),
  val celebrationEnabled: Boolean = true,
  val categories: List<HabitCategoryEntity> = emptyList(),
  val grouped: Map<Long,List<HabitEntryEntity>> = emptyMap(),
  val lookup: Map<Pair<Long,String>,HabitEntryEntity> = emptyMap(),
  val overviews: Map<Long,HabitOverview> = emptyMap(),
) {
  val visibleHabits: List<HabitEntity>
    get() =
      habits.filter { habit ->
        (local.categoryId==null || habit.categoryId==local.categoryId) &&
        (local.status=="ALL" || (local.status=="DONE")==HabitCalculations.successful(habit,entry(habit.id,local.selectedDate))) &&
        when (local.filter) {
          "ARCHIVED" -> habit.archived
          "YES_NO" -> !habit.archived && habit.type == "YES_NO"
          "MEASURABLE" -> !habit.archived && habit.type == "MEASURABLE"
          else -> !habit.archived
        }
      }

  val activeHabit: HabitEntity?
    get() = habits.find { it.id == local.activeId }

  fun entriesFor(id: Long) = grouped[id].orEmpty()

  fun entry(id: Long, date: LocalDate) =
    lookup[id to date.toString()]
}

@HiltViewModel
class HabitsViewModel
@Inject
constructor(
  private val repository: AppRepository,
  private val settings: SettingsStore,
  private val alarms: AlarmScheduler,
  private val life: LifeRepository,
) : ViewModel() {
  private val local = MutableStateFlow(HabitLocalState())
  private val history = combine(repository.habits,repository.entries) { habits,entries ->
    val grouped=entries.groupBy { it.habitId }
    HabitUiState(habits=habits,entries=entries,grouped=grouped,
      lookup=entries.associateBy { it.habitId to it.localDate },
      overviews=habits.associate { it.id to HabitCalculations.overview(it,grouped[it.id].orEmpty(),LocalDate.now()) })
  }.flowOn(Dispatchers.Default)
  val state: StateFlow<HabitUiState> = combine(history,local,settings.values,life.categories) { data,screen,prefs,categories ->
    data.copy(local=screen,celebrationEnabled=prefs[booleanPreferencesKey("habit_celebration")]?:true,categories=categories)
  }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),HabitUiState())
  fun category(id:Long?) = local.update { it.copy(categoryId=id) }
  fun status(value:String) = local.update { it.copy(status=value) }
  fun saveCategory(value:HabitCategoryEntity) { viewModelScope.launch { runCatching {life.saveCategory(value)}.onFailure { error -> local.update { it.copy(error=error.message) } } } }
  fun deleteCategory(id:Long) { viewModelScope.launch { life.dao.deleteHabitCategory(id)
    local.update { it.copy(categoryId=if(it.categoryId==id)null else it.categoryId,
      draft=if(it.draft.categoryId==id)it.draft.copy(categoryId=null) else it.draft) } } }

  fun back() =
    local.update { it.copy(screen = "LIST", activeId = null, logTarget = null, error = null) }

  fun chooseType() = local.update { it.copy(screen = "TYPE", error = null) }

  fun create(type: String) =
    local.update {
      it.copy(
        screen = "FORM",
        draft =
          HabitDraft(type = type, color = if (type == "MEASURABLE") 0xFF9FC4FF else 0xFFCCB9FF),
        error = null,
      )
    }

  fun detail(id: Long) =
    local.update {
      it.copy(
        screen = "DETAIL",
        activeId = id,
        error = null,
        historyPeriod =
          if (state.value.habits.find { h -> h.id == id }?.type == "MEASURABLE") "Day" else "Week",
      )
    }

  fun edit(habit: HabitEntity) =
    local.update { it.copy(screen = "FORM", draft = HabitDraft.from(habit), error = null) }

  fun updateDraft(change: (HabitDraft) -> HabitDraft) =
    local.update { it.copy(draft = change(it.draft), error = null) }

  fun selectDate(date: LocalDate) = local.update { it.copy(selectedDate = date) }

  fun filter(value: String) = local.update { it.copy(filter = value) }

  fun period(score: Boolean, value: String) =
    local.update { if (score) it.copy(scorePeriod = value) else it.copy(historyPeriod = value) }

  fun showLog(habit: HabitEntity, date: LocalDate = LocalDate.now()) {
    if (date.isAfter(LocalDate.now())) return
    local.update { it.copy(logTarget = HabitLogTarget(habit.id, date), error = null) }
  }

  fun closeLog() = local.update { it.copy(logTarget = null, error = null) }

  fun clearMessage() = local.update { it.copy(message = null) }

  fun setCelebration(enabled: Boolean) {
    viewModelScope.launch { settings.putBoolean("habit_celebration", enabled) }
  }

  fun save() {
    val draft = local.value.draft
    val error =
      when {
        draft.name.isBlank() -> "Give your habit a name."
        draft.type == "MEASURABLE" &&
          (draft.target.toDoubleOrNull()?.let { !it.isFinite() || it < 0 } != false) ->
          "Enter a valid target of zero or more."
        draft.type == "MEASURABLE" && draft.unit.isBlank() ->
          "Add a unit, such as minutes, pages or ml."
        draft.frequencyType == "WEEKDAYS" && draft.weekdays.isEmpty() ->
          "Choose at least one habit day."
        draft.frequencyType != "DAILY" &&
          draft.frequencyType != "WEEKDAYS" &&
          (draft.interval.toIntOrNull() ?: 0) < 1 -> "The interval must be at least one."
        draft.frequencyType in setOf("WEEKLY_COUNT", "MONTHLY_COUNT", "COUNT_IN_N_DAYS") &&
          (draft.count.toIntOrNull() ?: 0) < 1 -> "The number of occurrences must be at least one."
        draft.frequencyType == "WEEKLY_COUNT" && (draft.count.toIntOrNull() ?: 0) > 7 ->
          "Choose one to seven occurrences per week."
        draft.frequencyType == "MONTHLY_COUNT" && (draft.count.toIntOrNull() ?: 0) > 28 ->
          "Choose one to 28 occurrences so every month supports your schedule."
        draft.frequencyType == "COUNT_IN_N_DAYS" &&
          (draft.count.toIntOrNull() ?: 0) > (draft.interval.toIntOrNull() ?: 0) ->
          "Occurrences cannot exceed the number of days."
        draft.reminderMinutes != null && draft.reminderDays.isEmpty() ->
          "Choose at least one reminder day."
        else -> null
      }
    if (error != null) {
      local.update { it.copy(error = error) }
      return
    }
    viewModelScope.launch {
      local.update { it.copy(busy = true) }
      runCatching {
          val habit = draft.entity()
          val id = repository.saveHabit(habit)
          val saved = habit.copy(id = id)
          if (saved.reminderMinutes != null && !saved.archived) alarms.scheduleHabit(saved)
          else alarms.cancelHabit(id)
          local.update {
            it.copy(
              screen = "LIST",
              busy = false,
              error = null,
              message = if (draft.original == null) "Habit created" else "Habit updated",
            )
          }
        }
        .onFailure { error ->
          local.update {
            it.copy(
              busy = false,
              error = error.message ?: "Couldn't save this habit. Please try again.",
            )
          }
        }
    }
  }

  fun saveLog(boolean: Boolean? = null, numeric: String? = null, note: String = "") {
    val target = local.value.logTarget ?: return
    val habit = state.value.habits.find { it.id == target.habitId } ?: return
    val number = numeric?.toDoubleOrNull()
    if (habit.type == "MEASURABLE" && (number == null || !number.isFinite() || number < 0)) {
      local.update { it.copy(error = "Enter a number of zero or more.") }
      return
    }
    viewModelScope.launch {
      runCatching {
          // A retroactive log establishes an earlier local start without losing any history.
          if (target.date.isBefore(HabitCalculations.start(habit))) {
            val earlier = habit.copy(startDate = target.date.toString())
            repository.saveHabit(earlier)
            if (earlier.reminderMinutes != null) alarms.scheduleHabit(earlier)
          }
          val old = state.value.entry(habit.id, target.date)
          val entry =
            HabitEntryEntity(
              id = old?.id ?: 0,
              habitId = habit.id,
              localDate = target.date.toString(),
              booleanValue = if (habit.type == "YES_NO") boolean else null,
              numericValue = if (habit.type == "MEASURABLE") number else null,
              note = note.trim(),
              createdAt = old?.createdAt ?: System.currentTimeMillis(),
              updatedAt = System.currentTimeMillis(),
            )
          repository.saveEntry(entry)
          if (habit.reminderMinutes != null)
            alarms.scheduleHabit(repository.getHabit(habit.id) ?: habit)
          local.update {
            it.copy(
              logTarget = null,
              error = null,
              celebration =
                it.celebration +
                  if (
                    state.value.celebrationEnabled &&
                      HabitCalculations.successful(habit, entry) &&
                      !HabitCalculations.successful(habit, old)
                  )
                    1
                  else 0,
            )
          }
        }
        .onFailure { error ->
          local.update { it.copy(error = error.message ?: "Couldn't save this entry.") }
        }
    }
  }

  fun clearLog() {
    val target = local.value.logTarget ?: return
    viewModelScope.launch {
      runCatching {
          repository.clearEntry(target.habitId, target.date.toString())
          closeLog()
        }
        .onFailure { error ->
          local.update { it.copy(error = error.message ?: "Couldn't clear this entry.") }
        }
    }
  }

  fun archive(habit: HabitEntity) {
    viewModelScope.launch {
      val updated = habit.copy(archived = !habit.archived)
      runCatching {
          repository.saveHabit(updated)
          if (updated.archived) alarms.cancelHabit(habit.id)
          else if (updated.reminderMinutes != null) alarms.scheduleHabit(updated)
          back()
        }
        .onFailure { error ->
          local.update { it.copy(error = error.message ?: "Couldn't archive this habit.") }
        }
    }
  }

  fun delete(habit: HabitEntity) {
    viewModelScope.launch {
      runCatching {
          alarms.cancelHabit(habit.id)
          repository.deleteHabit(habit.id)
          back()
        }
        .onFailure { error ->
          local.update { it.copy(error = error.message ?: "Couldn't delete this habit.") }
        }
    }
  }
}
