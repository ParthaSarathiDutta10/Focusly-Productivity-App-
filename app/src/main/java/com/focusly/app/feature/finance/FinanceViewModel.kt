package com.focusly.app.feature.finance

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusly.app.core.database.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FinanceExportResult(val uri: Uri, val mimeType: String)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class FinanceViewModel @Inject constructor(
  private val repository: FinanceRepository,
  private val exports: FinanceExportService,
) : ViewModel() {
  val filter = MutableStateFlow(FinanceFilter())
  private val historyLimit = MutableStateFlow(200)
  val transactionLimit = historyLimit.asStateFlow()
  val selectedSavingsId = MutableStateFlow<Long?>(null)
  private val contributionLimit = MutableStateFlow(200)
  val loadedContributionLimit = contributionLimit.asStateFlow()
  val error = MutableStateFlow<String?>(null)
  val busy = MutableStateFlow(false)
  val exportResult = MutableStateFlow<FinanceExportResult?>(null)
  private val sharing = SharingStarted.WhileSubscribed(5000)

  val categories = repository.categories.stateIn(viewModelScope, sharing, emptyList())
  val balance = repository.balance.stateIn(viewModelScope, sharing, 0L)
  val totals = filter.map { it.start to it.end }.distinctUntilChanged().flatMapLatest { repository.totals(it.first, it.second) }
    .stateIn(viewModelScope, sharing, FinancePeriodTotals())
  val categoryTotals = filter.map { it.start to it.end }.distinctUntilChanged().flatMapLatest { repository.categoryTotals(it.first, it.second) }
    .stateIn(viewModelScope, sharing, emptyList())
  val dailyTotals = filter.map { it.start to it.end }.distinctUntilChanged().flatMapLatest { repository.dailyTotals(it.first, it.second) }
    .stateIn(viewModelScope, sharing, emptyList())
  val budgets = filter.map { YearMonth.from(it.start) }.distinctUntilChanged().flatMapLatest(repository::budgets)
    .stateIn(viewModelScope, sharing, emptyList())
  val budgetTotals = filter.map { YearMonth.from(it.start) }.distinctUntilChanged().flatMapLatest { repository.totals(it.atDay(1), it.atEndOfMonth()) }
    .stateIn(viewModelScope, sharing, FinancePeriodTotals())
  val budgetCategoryTotals = filter.map { YearMonth.from(it.start) }.distinctUntilChanged().flatMapLatest { repository.categoryTotals(it.atDay(1), it.atEndOfMonth()) }
    .stateIn(viewModelScope, sharing, emptyList())
  val transactions = combine(filter.debounce(250), historyLimit) { filter, limit -> filter to limit }
    .flatMapLatest { (filter, limit) -> repository.transactions(filter.start, filter.end, filter.type, filter.categoryId, filter.query, filter.minAmount, filter.maxAmount, limit) }
    .stateIn(viewModelScope, sharing, emptyList())
  val savingsGoals = repository.savingsGoals.stateIn(viewModelScope, sharing, emptyList())
  val recurring = repository.recurringTransactions.stateIn(viewModelScope, sharing, emptyList())
  val savingsGoal = selectedSavingsId.flatMapLatest { id -> if (id == null) flowOf(null) else repository.savingsGoal(id).onStart { emit(null) } }
    .stateIn(viewModelScope, sharing, null)
  private val contributionScope = combine(selectedSavingsId, contributionLimit) { id, limit -> id to limit }
    .flatMapLatest { (id, limit) -> if (id == null) flowOf(null to emptyList<SavingsContributionEntity>()) else repository.savingsContributions(id, limit).map { id to it } }
    .stateIn(viewModelScope, sharing, null to emptyList())
  val contributions = combine(selectedSavingsId, contributionScope) { id, scope -> if (scope.first == id) scope.second else emptyList() }
    .stateIn(viewModelScope, sharing, emptyList())
  val savingsTrend = selectedSavingsId.flatMapLatest { id ->
    if (id == null) flowOf(emptyList()) else repository.savingsMonthlyTotals(id, YearMonth.now().minusMonths(5).atDay(1), YearMonth.now().atEndOfMonth()).onStart { emit(emptyList()) }
  }.stateIn(viewModelScope, sharing, emptyList())

  init {
    viewModelScope.launch(Dispatchers.IO) {
      try { repository.ensureCategories(); repository.generateDueTransactions() }
      catch (cancelled: CancellationException) { throw cancelled }
      catch (exception: Exception) { error.value = financeFailure(exception) }
    }
  }

  fun changeMonth(offset: Long) {
    val month = YearMonth.from(filter.value.start).plusMonths(offset)
    filter.value = filter.value.copy(start = month.atDay(1), end = month.atEndOfMonth())
    historyLimit.value = 200
  }

  fun setFilter(value: FinanceFilter) {
    require(value.end >= value.start) { "End date must follow start date" }
    filter.value = value
    historyLimit.value = 200
  }

  fun loadMoreTransactions() { historyLimit.value = (historyLimit.value.toLong() + 200).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
  fun loadMoreContributions() { contributionLimit.value = (contributionLimit.value.toLong() + 200).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
  fun openSavings(id: Long?) { selectedSavingsId.value = id; contributionLimit.value = 200 }

  private fun mutate(onSuccess: () -> Unit = {}, operation: suspend () -> Unit) {
    if (busy.value) return
    busy.value = true
    error.value = null
    viewModelScope.launch {
      try { withContext(Dispatchers.IO) { operation() }; onSuccess() }
      catch (cancelled: CancellationException) { throw cancelled }
      catch (exception: Exception) { error.value = financeFailure(exception) }
      finally { busy.value = false }
    }
  }

  fun saveTransaction(value: FinanceTransactionEntity, done: () -> Unit) = mutate(done) { repository.saveTransaction(value) }
  fun deleteTransaction(id: Long, done: () -> Unit) = mutate(done) { repository.deleteTransaction(id) }
  fun saveCategory(value: FinanceCategoryEntity, done: () -> Unit = {}) = mutate(done) { repository.saveCategory(value) }
  fun deleteCategory(id: Long) = mutate { repository.deleteCategory(id) }
  fun saveBudget(value: BudgetEntity, done: () -> Unit = {}) = mutate(done) { repository.saveBudget(value) }
  fun deleteBudget(id: Long) = mutate { repository.deleteBudget(id) }
  fun saveRecurring(value: RecurringTransactionEntity, done: () -> Unit = {}) = mutate(done) { repository.saveRecurringTransaction(value); repository.generateDueTransactions() }
  fun enableRecurring(id: Long, enabled: Boolean) = mutate { repository.setRecurringEnabled(id, enabled); if (enabled) repository.generateDueTransactions() }
  fun deleteRecurring(id: Long) = mutate { repository.deleteRecurringTransaction(id) }
  fun saveSavings(value: SavingsGoalEntity, seedMinor: Long = 0, done: () -> Unit) = mutate(done) {
    if (value.id == 0L) repository.createSavingsGoalWithSeed(value, seedMinor) else repository.saveSavingsGoal(value)
  }
  fun deleteSavings(id: Long, done: () -> Unit) = mutate(done) { repository.deleteSavingsGoal(id); openSavings(null) }
  fun saveContribution(value: SavingsContributionEntity, done: () -> Unit) = mutate(done) { repository.saveContribution(value) }
  fun deleteContribution(id: Long) = mutate { repository.deleteContribution(id) }
  fun exportCsv(uri: Uri, value: FinanceFilter) = mutate { exports.csv(uri, value); exportResult.value = FinanceExportResult(uri, "text/csv") }
  fun exportPdf(uri: Uri, value: FinanceFilter) = mutate { exports.pdf(uri, value); exportResult.value = FinanceExportResult(uri, "application/pdf") }
}

private fun financeFailure(exception: Exception): String = when (exception) {
  is android.database.sqlite.SQLiteConstraintException -> "These details are already used, or the record is still referenced."
  else -> exception.message ?: "Could not save changes"
}
