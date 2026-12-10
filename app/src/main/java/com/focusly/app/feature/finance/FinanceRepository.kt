package com.focusly.app.feature.finance

import androidx.room.withTransaction
import com.focusly.app.core.database.*
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

data class RecurrenceGenerationResult(val inserted: Int, val processed: Int, val hasMore: Boolean)

@Singleton
class FinanceRepository @Inject constructor(private val db: FocuslyDatabase) {
  private val dao = db.financeDao()
  val categories = dao.categories()
  val balance = dao.balance()
  val recurringTransactions = dao.recurringTransactions()
  val savingsGoals = dao.savingsGoals()

  /** Defaults are categories only. No demonstration money or activity is seeded. */
  suspend fun ensureCategories() = db.withTransaction {
    if (dao.getCategories().isEmpty()) dao.insertCategories(FinanceMath.defaultCategories())
  }

  fun transactions(start: LocalDate, end: LocalDate, type: String? = null, categoryId: Long? = null, query: String = "", minAmount: Long? = null, maxAmount: Long? = null, limit: Int = 200) =
    dao.transactions(start.toString(), end.toString(), type, categoryId, query, minAmount, maxAmount, limit.coerceAtLeast(1))

  fun totals(start: LocalDate, end: LocalDate) = dao.totals(start.toString(), end.toString())
  fun categoryTotals(start: LocalDate, end: LocalDate) = dao.categoryTotals(start.toString(), end.toString())
  fun dailyTotals(start: LocalDate, end: LocalDate) = dao.dailyTotals(start.toString(), end.toString())
  fun budgets(month: YearMonth) = dao.budgets(month.toString())
  fun savingsGoal(id: Long) = dao.savingsGoal(id)
  fun savingsContributions(id: Long, limit: Int = 200) = dao.savingsContributions(id, limit.coerceAtLeast(1))
  fun savingsMonthlyTotals(id: Long, start: LocalDate, end: LocalDate) = dao.savingsMonthlyTotals(id, start.toString(), end.toString())
  fun contributionsTotal(start: LocalDate, end: LocalDate) = dao.contributionsTotal(start.toString(), end.toString())
  suspend fun getTransaction(id: Long) = dao.getTransaction(id)
  suspend fun getSavingsGoal(id: Long) = dao.getSavingsGoal(id)

  suspend fun saveCategory(category: FinanceCategoryEntity): Long = db.withTransaction {
    require(category.name.isNotBlank()) { "Enter a category name" }
    require(category.type in FinanceMath.categoryTypes) { "Choose a category type" }
    if (category.id != 0L) {
      val old = dao.getCategory(category.id)
      require(old == null || old.type == category.type || dao.categoryUsage(category.id) == 0) { "A category in use cannot change type" }
    }
    val result = dao.saveCategory(category.copy(name = category.name.trim()))
    if (category.id == 0L) result else category.id
  }

  suspend fun deleteCategory(id: Long) = db.withTransaction {
    require(dao.categoryUsage(id) == 0) { "This category is used by transactions, budgets, recurring records, or savings vaults" }
    dao.deleteCategory(id)
  }

  private suspend fun validateMoney(amountMinor: Long, categoryId: Long, type: String) {
    require(amountMinor in 1..FinanceMath.MAX_AMOUNT_MINOR) { "Amount must be greater than zero" }
    require(type in FinanceMath.transactionTypes) { "Choose income or expense" }
    require(dao.getCategory(categoryId)?.type == type) { "Choose a matching category" }
  }

  suspend fun saveTransaction(transaction: FinanceTransactionEntity): Long = db.withTransaction {
    validateMoney(transaction.amountMinor, transaction.categoryId, transaction.type)
    LocalDate.parse(transaction.date)
    require(transaction.timeMinutes == null || transaction.timeMinutes in 0..1439) { "Choose a valid time" }
    require(!transaction.isRecurringGenerated || transaction.recurringPeriod != null) { "Recurring records need an occurrence date" }
    val result = dao.saveTransaction(transaction.copy(updatedAt = System.currentTimeMillis()))
    if (transaction.id == 0L) result else transaction.id
  }

  suspend fun deleteTransaction(id: Long) = dao.deleteTransaction(id)

  suspend fun saveBudget(budget: BudgetEntity): Long = db.withTransaction {
    YearMonth.parse(budget.monthKey)
    require(budget.limitMinor in 1..FinanceMath.MAX_AMOUNT_MINOR) { "Enter a positive budget" }
    require(budget.categoryKey >= 0) { "Choose an expense category or overall budget" }
    if (budget.categoryKey > 0) require(dao.getCategory(budget.categoryKey)?.type == "EXPENSE") { "Budget categories must be expenses" }
    val existing = dao.budgetId(budget.monthKey, budget.categoryKey)
    val normalized = budget.copy(id = existing ?: budget.id, updatedAt = System.currentTimeMillis())
    val result = dao.saveBudget(normalized)
    if (normalized.id == 0L) result else normalized.id
  }

  suspend fun deleteBudget(id: Long) = dao.deleteBudget(id)

  suspend fun saveRecurringTransaction(recurring: RecurringTransactionEntity): Long = db.withTransaction {
    validateMoney(recurring.amountMinor, recurring.categoryId, recurring.type)
    require(recurring.cadence in FinanceMath.cadences && recurring.intervalCount in 1..365) { "Choose a valid recurrence" }
    val anchor = LocalDate.parse(recurring.anchorDate)
    val next = LocalDate.parse(recurring.nextDate)
    require(next >= anchor) { "Next occurrence must be on or after its start date" }
    val previous = if (recurring.id != 0L) dao.getRecurringTransaction(recurring.id) else null
    val lastPeriod = previous?.lastGeneratedPeriod ?: recurring.lastGeneratedPeriod
    require(lastPeriod == null || next > LocalDate.parse(lastPeriod)) { "Next occurrence must follow the last generated date" }
    val result = dao.saveRecurringTransaction(recurring.copy(lastGeneratedPeriod = lastPeriod, updatedAt = System.currentTimeMillis()))
    if (recurring.id == 0L) result else recurring.id
  }

  suspend fun setRecurringEnabled(id: Long, enabled: Boolean) = db.withTransaction {
    val recurring = requireNotNull(dao.getRecurringTransaction(id)) { "Recurring record no longer exists" }
    dao.saveRecurringTransaction(recurring.copy(enabled = enabled, updatedAt = System.currentTimeMillis()))
  }

  suspend fun deleteRecurringTransaction(id: Long) = dao.deleteRecurringTransaction(id)

  /**
   * Replay-safe catch-up. Each occurrence is claimed by a unique source/date key and the cursor
   * advances in the same transaction. A bounded batch keeps large historical imports responsive.
   */
  suspend fun generateDueTransactions(through: LocalDate = LocalDate.now(), batchLimit: Int = 1000): RecurrenceGenerationResult = db.withTransaction {
    require(batchLimit in 1..10_000)
    var inserted = 0
    var processed = 0
    for (recurring in dao.dueRecurringTransactions(through.toString())) {
      if (processed >= batchLimit) break
      val anchor = LocalDate.parse(recurring.anchorDate)
      var cursor = LocalDate.parse(recurring.nextDate)
      var lastPeriod = recurring.lastGeneratedPeriod
      while (cursor <= through && processed < batchLimit) {
        val period = cursor.toString()
        val result = dao.insertGeneratedTransaction(FinanceTransactionEntity(
          type = recurring.type, amountMinor = recurring.amountMinor, categoryId = recurring.categoryId,
          date = period, note = recurring.note, isRecurringGenerated = true,
          recurringSourceId = recurring.id, recurringPeriod = period,
        ))
        if (result != -1L) inserted++
        processed++
        lastPeriod = period
        cursor = FinanceMath.nextOccurrence(anchor, cursor, recurring.cadence, recurring.intervalCount)
      }
      dao.saveRecurringTransaction(recurring.copy(nextDate = cursor.toString(), lastGeneratedPeriod = lastPeriod, updatedAt = System.currentTimeMillis()))
    }
    RecurrenceGenerationResult(inserted, processed, dao.dueRecurringTransactions(through.toString()).isNotEmpty())
  }

  suspend fun saveSavingsGoal(goal: SavingsGoalEntity): Long = db.withTransaction {
    require(goal.name.isNotBlank()) { "Enter a savings goal name" }
    goal.categoryId?.let {
      require(dao.getCategory(it)?.type == "SAVINGS") { "Choose a savings category" }
    }
    require(goal.targetAmountMinor in 1..FinanceMath.MAX_AMOUNT_MINOR) { "Enter a positive target" }
    goal.deadline?.let(LocalDate::parse)
    val current = if (goal.id == 0L) 0 else dao.savingsBalance(goal.id)
    val completed = if (current >= goal.targetAmountMinor) goal.completedAt ?: System.currentTimeMillis() else null
    val result = dao.saveSavingsGoal(goal.copy(name = goal.name.trim(), completedAt = completed))
    if (goal.id == 0L) result else goal.id
  }

  suspend fun deleteSavingsGoal(id: Long) = dao.deleteSavingsGoal(id)

  suspend fun createSavingsGoalWithSeed(goal: SavingsGoalEntity, seedMinor: Long, date: LocalDate = LocalDate.now()): Long = db.withTransaction {
    require(goal.id == 0L && seedMinor >= 0) { "Enter a nonnegative initial contribution" }
    val id = saveSavingsGoal(goal)
    if (seedMinor > 0) saveContribution(SavingsContributionEntity(goalId = id, amountMinor = seedMinor, date = date.toString(), note = "Initial contribution"))
    id
  }

  suspend fun saveContribution(contribution: SavingsContributionEntity): Long = db.withTransaction {
    requireNotNull(dao.getSavingsGoal(contribution.goalId)) { "Savings goal no longer exists" }
    require(contribution.amountMinor in 1..FinanceMath.MAX_AMOUNT_MINOR) { "Enter a positive contribution" }
    LocalDate.parse(contribution.date)
    val previous = if (contribution.id != 0L) dao.getContribution(contribution.id) else null
    val oldAmount = if (previous?.goalId == contribution.goalId) previous.amountMinor else 0L
    val resulting = Math.addExact(dao.savingsBalance(contribution.goalId) - oldAmount, contribution.amountMinor)
    require(resulting <= FinanceMath.MAX_AMOUNT_MINOR) { "Savings balance is too large" }
    val result = dao.saveContribution(contribution)
    refreshSavingsCompletion(contribution.goalId)
    if (previous != null && previous.goalId != contribution.goalId) refreshSavingsCompletion(previous.goalId)
    if (contribution.id == 0L) result else contribution.id
  }

  suspend fun deleteContribution(id: Long) = db.withTransaction {
    val contribution = dao.getContribution(id) ?: return@withTransaction
    dao.deleteContribution(id)
    refreshSavingsCompletion(contribution.goalId)
  }

  private suspend fun refreshSavingsCompletion(goalId: Long) {
    val goal = dao.getSavingsGoal(goalId) ?: return
    val completed = if (dao.savingsBalance(goalId) >= goal.targetAmountMinor) goal.completedAt ?: System.currentTimeMillis() else null
    dao.saveSavingsGoal(goal.copy(completedAt = completed))
  }
}
