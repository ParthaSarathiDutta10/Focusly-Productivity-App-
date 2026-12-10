package com.focusly.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focusly.app.core.database.*
import com.focusly.app.feature.finance.FinanceRepository
import com.focusly.app.feature.goals.GoalsRepository
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceGoalsPersistenceTest {
  private lateinit var db: FocuslyDatabase
  private lateinit var finance: FinanceRepository
  private lateinit var goals: GoalsRepository

  @Before fun setup() = runBlocking {
    db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FocuslyDatabase::class.java).build()
    finance = FinanceRepository(db)
    goals = GoalsRepository(db)
    finance.ensureCategories()
  }

  @After fun close() { db.close() }

  @Test fun actualTotalsBudgetUniquenessAndCategoryAggregation() = runBlocking {
    val categories = db.financeDao().getCategories()
    val food = categories.first { it.name == "Food" }
    val salary = categories.first { it.name == "Salary" }
    finance.saveTransaction(FinanceTransactionEntity(type = "INCOME", amountMinor = 100000, categoryId = salary.id, date = "2026-10-08"))
    finance.saveTransaction(FinanceTransactionEntity(type = "EXPENSE", amountMinor = 12550, categoryId = food.id, date = "2026-10-08", note = "চা, coffee"))
    finance.saveTransaction(FinanceTransactionEntity(type = "EXPENSE", amountMinor = 999, categoryId = food.id, date = "2026-09-30"))
    val totals = db.financeDao().getTotals("2026-10-01", "2026-10-31")
    assertEquals(100000L, totals.incomeMinor)
    assertEquals(12550L, totals.expenseMinor)
    assertEquals(87450L, totals.balanceMinor)
    assertEquals(12550L, db.financeDao().getCategoryTotals("2026-10-01", "2026-10-31").single().totalMinor)
    finance.saveBudget(BudgetEntity(monthKey = "2026-10", limitMinor = 50000))
    finance.saveBudget(BudgetEntity(monthKey = "2026-10", limitMinor = 60000))
    assertEquals(60000L, db.financeDao().getBudgets("2026-10").single().limitMinor)
  }

  @Test fun concurrentCatchUpDoesNotDuplicateAndPreservesMonthAnchor() = runBlocking {
    val food = db.financeDao().getCategories().first { it.name == "Food" }
    finance.saveRecurringTransaction(RecurringTransactionEntity(type = "EXPENSE", amountMinor = 100, categoryId = food.id, anchorDate = "2026-01-31"))
    coroutineScope {
      val first = async { finance.generateDueTransactions(LocalDate.of(2026, 3, 31)) }
      val second = async { finance.generateDueTransactions(LocalDate.of(2026, 3, 31)) }
      first.await(); second.await()
    }
    val records = db.financeDao().getTransactions("2026-01-01", "2026-03-31")
    assertEquals(listOf("2026-03-31", "2026-02-28", "2026-01-31"), records.map { it.transaction.date })
    assertEquals("2026-04-30", finance.recurringTransactions.first().single().nextDate)
    assertEquals(0, finance.generateDueTransactions(LocalDate.of(2026, 3, 31)).inserted)
  }

  @Test fun savingsIsDerivedAndReturnsToIncompleteAfterContributionDeletion() = runBlocking {
    val id = finance.saveSavingsGoal(SavingsGoalEntity(name = "Laptop", targetAmountMinor = 10000))
    finance.saveContribution(SavingsContributionEntity(goalId = id, amountMinor = 2500, date = "2026-10-08"))
    val contribution = finance.saveContribution(SavingsContributionEntity(goalId = id, amountMinor = 7500, date = "2026-10-08"))
    assertEquals(10000L, finance.savingsGoal(id).first()!!.currentAmountMinor)
    assertNotNull(finance.getSavingsGoal(id)!!.completedAt)
    finance.deleteContribution(contribution)
    assertEquals(2500L, finance.savingsGoal(id).first()!!.currentAmountMinor)
    assertNull(finance.getSavingsGoal(id)!!.completedAt)
  }

  @Test fun goalProgressHistoryMilestonesAndCycleGuardAreCanonical() = runBlocking {
    val parent = goals.saveGoal(GoalEntity(name = "Learn", goalType = "COUNT", targetValue = "10", startDate = "2026-10-08"))
    val child = goals.saveGoal(GoalEntity(name = "Read", parentGoalId = parent, startDate = "2026-10-08"))
    try {
      goals.saveGoal(goals.getGoal(parent)!!.copy(parentGoalId = child))
      fail("Cycle should fail")
    } catch (_: IllegalArgumentException) { }
    goals.recordProgress(parent, "4", "Four chapters")
    assertEquals("4", goals.getGoal(parent)!!.currentValue)
    assertEquals("Four chapters", goals.history(parent).first().first().note)
    val milestoneGoal = goals.saveGoal(GoalEntity(name = "Launch", goalType = "MILESTONE", targetValue = "1", startDate = "2026-10-08"))
    val milestone = goals.saveMilestone(GoalMilestoneEntity(goalId = milestoneGoal, title = "Ship"))
    goals.setMilestoneCompleted(milestone, true)
    assertTrue(goals.getGoal(milestoneGoal)!!.isCompleted)
    val historySize = goals.history(milestoneGoal).first().size
    goals.saveGoal(goals.getGoal(milestoneGoal)!!.copy(name = "Launch renamed", currentValue = "0"))
    assertEquals("1", goals.getGoal(milestoneGoal)!!.currentValue)
    assertEquals(historySize, goals.history(milestoneGoal).first().size)
    goals.setMilestoneCompleted(milestone, false)
    assertFalse(goals.getGoal(milestoneGoal)!!.isCompleted)
  }
}
