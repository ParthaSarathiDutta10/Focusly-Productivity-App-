package com.focusly.app.feature.goals

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.database.*
import com.focusly.app.feature.finance.FinanceExportResult
import java.math.BigDecimal
import java.math.RoundingMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class GoalsViewModel @Inject constructor(private val repository: GoalsRepository, private val exports: GoalsExportService) : ViewModel() {
  val query = MutableStateFlow("")
  val completedFilter = MutableStateFlow<Boolean?>(null)
  val selectedId = MutableStateFlow<Long?>(null)
  private val goalLimit = MutableStateFlow(200)
  val loadedGoalLimit = goalLimit.asStateFlow()
  private val historyLimit = MutableStateFlow(500)
  val loadedHistoryLimit = historyLimit.asStateFlow()
  val error = MutableStateFlow<String?>(null)
  val busy = MutableStateFlow(false)
  val exportResult = MutableStateFlow<FinanceExportResult?>(null)
  private val sharing = SharingStarted.WhileSubscribed(5000)
  val allGoals = repository.goals.stateIn(viewModelScope, sharing, emptyList())
  val goals = combine(query.debounce(250), completedFilter, goalLimit) { query, completed, limit -> Triple(query, completed, limit) }
    .flatMapLatest { (query, completed, limit) -> repository.search(query, completed, limit) }
    .stateIn(viewModelScope, sharing, emptyList())
  val selectedGoal = selectedId.flatMapLatest { id -> if (id == null) flowOf(null) else repository.goal(id).onStart { emit(null) } }
    .stateIn(viewModelScope, sharing, null)
  val milestones = selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.milestones(id).onStart { emit(emptyList()) } }
    .stateIn(viewModelScope, sharing, emptyList())
  val children = selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.subGoals(id).onStart { emit(emptyList()) } }
    .stateIn(viewModelScope, sharing, emptyList())
  private val historyScope = combine(selectedId, historyLimit) { id, limit -> id to limit }
    .flatMapLatest { (id, limit) -> if (id == null) flowOf(null to emptyList<GoalProgressEntryEntity>()) else repository.history(id, limit).map { id to it } }
    .stateIn(viewModelScope, sharing, null to emptyList())
  val history = combine(selectedId, historyScope) { id, scope -> if (scope.first == id) scope.second else emptyList() }
    .stateIn(viewModelScope, sharing, emptyList())
  val overview = allGoals.map { values ->
    withContext(Dispatchers.Default) {
      val active = values.count { !it.isCompleted }
      val average = if (values.isEmpty()) 0f else values.map { GoalMath.progress(it).fraction }.average().toFloat()
      Triple(active, values.size - active, average)
    }
  }.stateIn(viewModelScope, sharing, Triple(0, 0, 0f))
  val historyChart = combine(selectedGoal, history) { goal, records ->
    withContext(Dispatchers.Default) {
      if (goal == null) emptyList() else {
        val target = BigDecimal(goal.targetValue)
        records.sortedBy { it.recordedAt }.map { entry ->
          if (target.signum() <= 0) 0f else BigDecimal(entry.value).divide(target, 6, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f)
        }
      }
    }
  }.stateIn(viewModelScope, sharing, emptyList())

  private fun mutate(onSuccess: () -> Unit = {}, operation: suspend () -> Unit) {
    if (busy.value) return
    busy.value = true; error.value = null
    viewModelScope.launch {
      try { withContext(Dispatchers.IO) { operation() }; onSuccess() }
      catch (cancelled: CancellationException) { throw cancelled }
      catch (exception: Exception) { error.value = exception.message ?: "Could not save changes" }
      finally { busy.value = false }
    }
  }
  fun open(id: Long?) { selectedId.value = id; historyLimit.value = 500 }
  fun setQuery(value: String) { query.value = value; goalLimit.value = 200 }
  fun setCompletedFilter(value: Boolean?) { completedFilter.value = value; goalLimit.value = 200 }
  fun loadMoreGoals() { goalLimit.value = (goalLimit.value.toLong() + 200).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
  fun loadMoreHistory() { historyLimit.value = (historyLimit.value.toLong() + 500).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
  fun saveGoal(value: GoalEntity, done: () -> Unit) = mutate(done) { repository.saveGoal(value) }
  fun deleteGoal(id: Long, done: () -> Unit) = mutate(done) { repository.deleteGoal(id); selectedId.value = null }
  fun recordProgress(id: Long, value: String, note: String, done: () -> Unit) = mutate(done) { repository.recordProgress(id, value, note) }
  fun saveMilestone(value: GoalMilestoneEntity, done: () -> Unit) = mutate(done) { repository.saveMilestone(value) }
  fun completeMilestone(id: Long, completed: Boolean) = mutate { repository.setMilestoneCompleted(id, completed) }
  fun deleteMilestone(id: Long) = mutate { repository.deleteMilestone(id) }
  fun moveMilestone(goalId: Long, ids: List<Long>) = mutate { repository.reorderMilestones(goalId, ids) }
  fun deleteHistory(id: Long) = mutate { repository.deleteHistory(id) }
  fun exportCsv(uri: Uri) = mutate { exports.csv(uri); exportResult.value = FinanceExportResult(uri, "text/csv") }
  fun exportPdf(uri: Uri) = mutate { exports.pdf(uri); exportResult.value = FinanceExportResult(uri, "application/pdf") }
}
