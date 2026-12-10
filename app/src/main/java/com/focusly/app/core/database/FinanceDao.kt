package com.focusly.app.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

private const val TRANSACTIONS_QUERY = """
  SELECT t.*, c.name AS categoryName, c.color AS categoryColor, c.icon AS categoryIcon
  FROM finance_transactions t JOIN finance_categories c ON c.id=t.categoryId
  WHERE t.date BETWEEN :startDate AND :endDate
    AND (:type IS NULL OR t.type=:type) AND (:categoryId IS NULL OR t.categoryId=:categoryId)
    AND (:minAmount IS NULL OR t.amountMinor>=:minAmount) AND (:maxAmount IS NULL OR t.amountMinor<=:maxAmount)
    AND (:query='' OR t.note LIKE '%'||:query||'%' OR c.name LIKE '%'||:query||'%')
  ORDER BY t.date DESC, t.timeMinutes DESC, t.createdAt DESC, t.id DESC
"""
private const val FINANCE_TOTALS_QUERY = """
  SELECT COALESCE(SUM(CASE WHEN type='INCOME' THEN amountMinor ELSE 0 END),0) AS incomeMinor,
    COALESCE(SUM(CASE WHEN type='EXPENSE' THEN amountMinor ELSE 0 END),0) AS expenseMinor,
    COUNT(*) AS transactionCount FROM finance_transactions WHERE date BETWEEN :startDate AND :endDate
"""
private const val SAVINGS_GOALS_QUERY = """
  SELECT g.*, COALESCE(SUM(c.amountMinor),0) AS currentAmountMinor
  FROM savings_goals g LEFT JOIN savings_contributions c ON c.goalId=g.id
"""

@Dao
interface FinanceDao {
  @Query("SELECT * FROM finance_categories ORDER BY type,position,name")
  fun categories(): Flow<List<FinanceCategoryEntity>>

  @Query("SELECT * FROM finance_categories ORDER BY type,position,name")
  suspend fun getCategories(): List<FinanceCategoryEntity>

  @Query("SELECT * FROM finance_categories WHERE id=:id")
  suspend fun getCategory(id: Long): FinanceCategoryEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertCategories(categories: List<FinanceCategoryEntity>)

  @Upsert suspend fun saveCategory(category: FinanceCategoryEntity): Long

  @Query("SELECT (SELECT COUNT(*) FROM finance_transactions WHERE categoryId=:id)+(SELECT COUNT(*) FROM recurring_transactions WHERE categoryId=:id)+(SELECT COUNT(*) FROM finance_budgets WHERE categoryKey=:id)+(SELECT COUNT(*) FROM savings_goals WHERE categoryId=:id)")
  suspend fun categoryUsage(id: Long): Int

  @Query("DELETE FROM finance_categories WHERE id=:id") suspend fun deleteCategory(id: Long)

  @Query(TRANSACTIONS_QUERY + " LIMIT :limit OFFSET :offset")
  fun transactions(startDate: String, endDate: String, type: String? = null, categoryId: Long? = null, query: String = "", minAmount: Long? = null, maxAmount: Long? = null, limit: Int = 200, offset: Int = 0): Flow<List<FinanceTransactionRecord>>

  @Query(TRANSACTIONS_QUERY + " LIMIT :limit OFFSET :offset")
  suspend fun getTransactions(startDate: String, endDate: String, type: String? = null, categoryId: Long? = null, query: String = "", minAmount: Long? = null, maxAmount: Long? = null, limit: Int = 1000, offset: Int = 0): List<FinanceTransactionRecord>

  @Query("SELECT * FROM finance_transactions WHERE id=:id")
  suspend fun getTransaction(id: Long): FinanceTransactionEntity?

  @Upsert suspend fun saveTransaction(transaction: FinanceTransactionEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertGeneratedTransaction(transaction: FinanceTransactionEntity): Long

  @Query("DELETE FROM finance_transactions WHERE id=:id") suspend fun deleteTransaction(id: Long)

  @Query("SELECT COALESCE(SUM(CASE WHEN type='INCOME' THEN amountMinor ELSE -amountMinor END),0) FROM finance_transactions")
  fun balance(): Flow<Long>

  @Query(FINANCE_TOTALS_QUERY)
  fun totals(startDate: String, endDate: String): Flow<FinancePeriodTotals>

  @Query(FINANCE_TOTALS_QUERY)
  suspend fun getTotals(startDate: String, endDate: String): FinancePeriodTotals

  @Query("SELECT c.id AS categoryId,c.name,c.color,c.icon,SUM(t.amountMinor) AS totalMinor,COUNT(t.id) AS transactionCount FROM finance_transactions t JOIN finance_categories c ON c.id=t.categoryId WHERE t.type='EXPENSE' AND t.date BETWEEN :startDate AND :endDate GROUP BY c.id ORDER BY totalMinor DESC")
  fun categoryTotals(startDate: String, endDate: String): Flow<List<FinanceCategoryTotal>>

  @Query("SELECT c.id AS categoryId,c.name,c.color,c.icon,SUM(t.amountMinor) AS totalMinor,COUNT(t.id) AS transactionCount FROM finance_transactions t JOIN finance_categories c ON c.id=t.categoryId WHERE t.type='EXPENSE' AND t.date BETWEEN :startDate AND :endDate GROUP BY c.id ORDER BY totalMinor DESC")
  suspend fun getCategoryTotals(startDate: String, endDate: String): List<FinanceCategoryTotal>

  @Query("SELECT date,COALESCE(SUM(CASE WHEN type='INCOME' THEN amountMinor ELSE 0 END),0) AS incomeMinor,COALESCE(SUM(CASE WHEN type='EXPENSE' THEN amountMinor ELSE 0 END),0) AS expenseMinor FROM finance_transactions WHERE date BETWEEN :startDate AND :endDate GROUP BY date ORDER BY date")
  fun dailyTotals(startDate: String, endDate: String): Flow<List<FinanceDailyTotal>>

  @Query("SELECT * FROM finance_budgets WHERE monthKey=:monthKey ORDER BY categoryKey")
  fun budgets(monthKey: String): Flow<List<BudgetEntity>>

  @Query("SELECT * FROM finance_budgets WHERE monthKey=:monthKey ORDER BY categoryKey")
  suspend fun getBudgets(monthKey: String): List<BudgetEntity>

  @Query("SELECT id FROM finance_budgets WHERE monthKey=:monthKey AND categoryKey=:categoryKey")
  suspend fun budgetId(monthKey: String, categoryKey: Long): Long?

  @Upsert suspend fun saveBudget(budget: BudgetEntity): Long

  @Query("DELETE FROM finance_budgets WHERE id=:id") suspend fun deleteBudget(id: Long)

  @Query("SELECT * FROM recurring_transactions ORDER BY enabled DESC,nextDate,id")
  fun recurringTransactions(): Flow<List<RecurringTransactionEntity>>

  @Query("SELECT * FROM recurring_transactions WHERE enabled=1 AND nextDate<=:throughDate ORDER BY nextDate,id")
  suspend fun dueRecurringTransactions(throughDate: String): List<RecurringTransactionEntity>

  @Query("SELECT * FROM recurring_transactions WHERE enabled=1 AND nextDate BETWEEN :startDate AND :endDate ORDER BY nextDate,id")
  fun upcomingRecurringTransactions(startDate: String, endDate: String): Flow<List<RecurringTransactionEntity>>

  @Query("""SELECT t.*,c.name AS categoryName,c.color AS categoryColor,c.icon AS categoryIcon
    FROM finance_transactions t JOIN finance_categories c ON c.id=t.categoryId
    WHERE t.type='EXPENSE' AND t.isRecurringGenerated=1 AND t.date=:date
    ORDER BY t.createdAt DESC,t.id DESC LIMIT :limit""")
  fun recurringExpensesOnDate(date: String, limit: Int = 100): Flow<List<FinanceTransactionRecord>>

  @Query("""SELECT
    (SELECT COUNT(*) FROM finance_transactions WHERE type='EXPENSE' AND isRecurringGenerated=1 AND date=:date) +
    (SELECT COUNT(*) FROM recurring_transactions r WHERE r.enabled=1 AND r.type='EXPENSE' AND r.nextDate=:date
      AND NOT EXISTS(SELECT 1 FROM finance_transactions t WHERE t.recurringSourceId=r.id AND t.type='EXPENSE' AND t.isRecurringGenerated=1 AND t.date=:date))""")
  fun billItemCountOnDate(date: String): Flow<Int>

  @Query("SELECT * FROM recurring_transactions WHERE enabled=1 AND nextDate<=:endDate ORDER BY nextDate,id")
  fun plannerRecurringRules(endDate: String): Flow<List<RecurringTransactionEntity>>

  @Query("SELECT * FROM finance_transactions WHERE isRecurringGenerated=1 AND date BETWEEN :startDate AND :endDate ORDER BY date,id")
  fun plannerRecordedRecurrences(startDate: String, endDate: String): Flow<List<FinanceTransactionEntity>>

  @Query("SELECT * FROM recurring_transactions WHERE id=:id")
  suspend fun getRecurringTransaction(id: Long): RecurringTransactionEntity?

  @Upsert suspend fun saveRecurringTransaction(recurring: RecurringTransactionEntity): Long

  @Query("DELETE FROM recurring_transactions WHERE id=:id") suspend fun deleteRecurringTransaction(id: Long)

  @Query(SAVINGS_GOALS_QUERY + " GROUP BY g.id ORDER BY g.completedAt IS NOT NULL,g.createdAt DESC")
  fun savingsGoals(): Flow<List<SavingsGoalRecord>>

  @Query(SAVINGS_GOALS_QUERY + " WHERE g.id=:id GROUP BY g.id")
  fun savingsGoal(id: Long): Flow<SavingsGoalRecord?>

  @Query("SELECT * FROM savings_goals WHERE id=:id") suspend fun getSavingsGoal(id: Long): SavingsGoalEntity?

  @Upsert suspend fun saveSavingsGoal(goal: SavingsGoalEntity): Long

  @Query("DELETE FROM savings_goals WHERE id=:id") suspend fun deleteSavingsGoal(id: Long)

  @Query("SELECT COALESCE(SUM(amountMinor),0) FROM savings_contributions WHERE goalId=:goalId")
  suspend fun savingsBalance(goalId: Long): Long

  @Query("SELECT * FROM savings_contributions WHERE goalId=:goalId ORDER BY date DESC,createdAt DESC LIMIT :limit")
  fun savingsContributions(goalId: Long, limit: Int = 200): Flow<List<SavingsContributionEntity>>

  @Query("SELECT substr(date,1,7) AS monthKey,SUM(amountMinor) AS totalMinor FROM savings_contributions WHERE goalId=:goalId AND date BETWEEN :startDate AND :endDate GROUP BY monthKey ORDER BY monthKey")
  fun savingsMonthlyTotals(goalId: Long, startDate: String, endDate: String): Flow<List<SavingsMonthTotal>>

  @Query("SELECT * FROM savings_contributions WHERE date BETWEEN :startDate AND :endDate ORDER BY date,id")
  suspend fun getContributionsBetween(startDate: String, endDate: String): List<SavingsContributionEntity>

  @Query("SELECT COALESCE(SUM(amountMinor),0) FROM savings_contributions WHERE date BETWEEN :startDate AND :endDate")
  fun contributionsTotal(startDate: String, endDate: String): Flow<Long>

  @Query("SELECT * FROM savings_contributions WHERE id=:id")
  suspend fun getContribution(id: Long): SavingsContributionEntity?

  @Upsert suspend fun saveContribution(contribution: SavingsContributionEntity): Long

  @Query("DELETE FROM savings_contributions WHERE id=:id") suspend fun deleteContribution(id: Long)
}
