package com.focusly.app.feature.planner

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.alarms.AlarmScheduler
import com.focusly.app.core.audio.AudioEngine
import com.focusly.app.core.database.*
import com.focusly.app.core.datastore.SettingsStore
import com.focusly.app.core.security.SecurityController
import com.focusly.app.data.repository.LifeRepository
import com.focusly.app.domain.repository.AppRepository
import com.focusly.app.feature.habits.HabitCalculations
import com.focusly.app.feature.focus.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private data class PlannerPreferences(val dismissed: Set<String> = emptySet(), val bedtime: Int = 1320)
private data class SuggestionInputs(val now: ZonedDateTime, val preferences: PlannerPreferences,
  val limit: Long, val spent: Long, val financeVisible: Boolean)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlannerViewModel @Inject constructor(
  private val db: FocuslyDatabase, private val life: LifeRepository, private val repo: AppRepository,
  private val focus: FocusController, private val audio: AudioEngine, private val alarms: AlarmScheduler,
  private val settings: SettingsStore, private val security: SecurityController,
) : ViewModel() {
  val range = MutableStateFlow(PlanRange())
  val selectedDate = MutableStateFlow(LocalDate.now())
  val error = MutableStateFlow<String?>(null)
  private val clock = flow { while (true) { emit(ZonedDateTime.now()); delay(30_000) } }
  private val preferences = settings.values.map {
    PlannerPreferences((it[stringPreferencesKey("planner_dismissals")] ?: "").lineSequence().filter(String::isNotBlank).toSet(),
      (it[intPreferencesKey("planner_bedtime_minutes")] ?: 1320).coerceIn(0, 1439))
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlannerPreferences())
  val bedtime = preferences.map { it.bedtime }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1320)
  private fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
  private fun time(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }
  private fun stamp(date: LocalDate) = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

  val items = range.flatMapLatest { r ->
    val start = stamp(r.from); val end = stamp(r.through.plusDays(1))
    val core = combine(db.dao().tasksBetween(start, end), db.dao().habits(),
      db.dao().entriesBetween(r.from.toString(), r.through.toString()), db.dao().sessionsStartingBetween(start, end),
      life.dao.plannerEntries(r.from.toString(), r.through.toString())) { tasks, habits, entries, sessions, manual ->
      buildList {
        tasks.forEach { task ->
          val at = task.scheduledAt?.takeIf { day(it) in r.from..r.through } ?: task.completedAt?.takeIf { task.completed && day(it) in r.from..r.through }
          at?.let { add(PlanItem("task_${task.id}", task.id, task.title, day(it), time(it), "Task", "tasks", task.completed, durationMinutes = 25)) }
        }
        val lookup = entries.associateBy { it.habitId to it.localDate }
        var date = r.from
        while (date <= r.through) {
          val current = date
          habits.filter { !it.archived && HabitCalculations.eligible(it, current) }.forEach { habit ->
            add(PlanItem("habit_${habit.id}_$current", habit.id, habit.name, current, habit.reminderMinutes, "Habit", "habits",
              HabitCalculations.successful(habit, lookup[habit.id to current.toString()]), HabitCalculations.frequencyLabel(habit), 10).copy(
                time = habit.reminderMinutes?.takeIf { current.dayOfWeek.value in HabitCalculations.days(habit.reminderDays) }))
          }
          date = date.plusDays(1)
        }
        sessions.forEach { add(PlanItem("focus_${it.id}", it.id, "${it.type.lowercase().replaceFirstChar(Char::uppercase)} session",
          day(it.startedAt), time(it.startedAt), "Focus", "focus-stats", it.status == "COMPLETED",
          "${it.actualDurationMillis / 60000} min • ${it.status.lowercase()}", (it.actualDurationMillis / 60000).toInt().coerceAtLeast(1))) }
        manual.forEach { add(PlanItem("manual_${it.id}", it.id, it.title, LocalDate.parse(it.date), it.timeMinutes,
          "Plan", "planner", it.isCompleted, "${it.durationMinutes} min • ${it.notes}", it.durationMinutes)) }
      }
    }
    val billsForRange = combine(db.financeDao().plannerRecurringRules(r.through.toString()),
      db.financeDao().plannerRecordedRecurrences(r.from.toString(), r.through.toString())) { rules, recorded ->
      PlannerMath.recurringItems(rules, recorded, r)
    }
    val extras = combine(billsForRange,
      db.goalsDao().milestonesBetween(r.from.toString(), r.through.toString()), db.goalsDao().goals(), audio.state, preferences) { bills, milestones, goals, audioState, prefs ->
      buildList {
        addAll(bills)
        milestones.forEach { add(PlanItem("milestone_${it.id}", it.id, it.title, LocalDate.parse(it.dueDate!!), null, "Milestone", "goals", it.isCompleted,
          privateFinance = goals.any { goal -> goal.id == it.goalId && goal.goalType == "MONEY" })) }
        goals.filter { it.deadline != null && LocalDate.parse(it.deadline) in r.from..r.through }.forEach {
          add(PlanItem("goal_${it.id}", it.id, it.name, LocalDate.parse(it.deadline!!), null, "Goal", "goals", it.isCompleted, "Deadline", privateFinance = it.goalType == "MONEY"))
        }
        var date = r.from
        while (date <= r.through) {
          add(PlanItem("bedtime_$date", 0, "Bedtime wind-down", date, prefs.bedtime, "Sleep", "sounds", detail = "Your configured bedtime", durationMinutes = 15))
          date = date.plusDays(1)
        }
        audioState.timerEndAt?.let { if (day(it) in r.from..r.through)
          add(PlanItem("sleep_timer", 0, "Sleep sounds auto-off", day(it), time(it), "Sleep", "sounds", detail = "Stops at your chosen deadline", durationMinutes = 1)) }
      }
    }
    combine(core, extras, security.state) { a, b, auth ->
      (a + b.map { if (it.privateFinance && !auth.accessible("finance")) it.copy(title = "Private Finance Item", detail = "Unlock Finance to view", route = "finance") else it })
        .sortedWith(compareBy<PlanItem> { it.date }.thenBy { it.time ?: 1440 }.thenBy { it.key })
    }
  }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val unscheduled = db.dao().unscheduledTasks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  private val budget = selectedDate.flatMapLatest { date ->
    val month = YearMonth.from(date)
    combine(db.financeDao().budgets(month.toString()), db.financeDao().totals(month.atDay(1).toString(), month.atEndOfMonth().toString()), security.state) { budgets, totals, auth ->
      Triple(budgets.firstOrNull { it.categoryKey == 0L }?.limitMinor ?: 0, totals.expenseMinor, auth.accessible("finance"))
    }
  }
  private val inputs = combine(clock, preferences, budget) { now, prefs, budget -> SuggestionInputs(now, prefs, budget.first, budget.second, budget.third) }
  private val hasSleepMix = combine(db.dao().mixes(), audio.state) { mixes, state -> mixes.isNotEmpty() || state.tracks.isNotEmpty() }
  val suggestions = combine(selectedDate, items, unscheduled, inputs, hasSleepMix) { date, items, tasks, input, hasMix ->
    PlannerMath.suggestions(date, input.now, items, tasks.size, tasks.firstOrNull()?.title, input.limit, input.spent,
      input.preferences.bedtime, hasMix, input.financeVisible)
      .filterNot { PlannerMath.dismissalKey(date, it.id) in input.preferences.dismissed }
  }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  fun dismiss(suggestion: PlannerSuggestion) = action {
    val key = PlannerMath.dismissalKey(selectedDate.value, suggestion.id)
    settings.editValues { values ->
      val existing = (values[stringPreferencesKey("planner_dismissals")] ?: "").lineSequence().filter(String::isNotBlank).toList()
      values[stringPreferencesKey("planner_dismissals")] = (existing.filterNot { it == key } + key).takeLast(200).joinToString("\n")
    }
  }
  fun setBedtime(minutes: Int) = action { settings.putInt("planner_bedtime_minutes", minutes.coerceIn(0, 1439)) }
  fun freeSlot(date: LocalDate, duration: Int = 25) = PlannerMath.firstFreeSlot(date, items.value, ZonedDateTime.now(), duration)
  fun save(entry: PlannerEntryEntity, onSaved: () -> Unit = {}) = action { life.savePlanner(entry); onSaved() }
  fun delete(id: Long) = action { life.dao.deletePlannerEntry(id) }
  suspend fun manual(id: Long) = life.dao.plannerEntry(id)
  fun scheduleTask(id: Long, date: LocalDate, minutes: Int) = action {
    val task = requireNotNull(repo.getTask(id)) { "Task no longer exists" }
    val at = date.atTime(minutes / 60, minutes % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    require(!task.alarmEnabled || at - task.advanceMinutes * 60000L > System.currentTimeMillis()) { "Choose a future time for this task alarm." }
    val saved = task.copy(scheduledAt = at, lastFiredAt = null, updatedAt = System.currentTimeMillis())
    repo.saveTask(saved); alarms.scheduleTask(saved)
  }
  fun toggle(item: PlanItem) = action {
    when (item.kind) {
      "Task" -> repo.getTask(item.id)?.let {
        val task = it.copy(completed = !it.completed, completedAt = if (it.completed) null else System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        repo.saveTask(task); alarms.scheduleTask(task)
      }
      "Plan" -> manual(item.id)?.let { life.savePlanner(it.copy(isCompleted = !it.isCompleted)) }
    }
  }
  fun startBlock(minutes: Int) = action {
    val current = focus.snapshot.value
    require(current.phase == FocusPhase.WORK && current.startedAt == 0L) { "Open Focus to finish or reset the existing session before starting this block." }
    focus.saveSettings(focus.settings.value.copy(workMinutes = minutes.coerceIn(1, 180))); focus.resume()
  }
  private fun action(block: suspend () -> Unit) { viewModelScope.launch {
    error.value = null
    try { block() } catch (e: Exception) { if (e is CancellationException) throw e; error.value = e.message ?: "Could not update the plan" }
  } }
}
