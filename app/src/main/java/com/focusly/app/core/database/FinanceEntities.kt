package com.focusly.app.core.database

import androidx.room.*

/** BDT is stored as integer poisha: 100 minor units = ৳1. */
@Entity(tableName = "finance_categories", indices = [Index(value = ["type", "name"], unique = true)])
data class FinanceCategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val type: String = "EXPENSE",
  val color: Long = 0xFF17BD98,
  val icon: String = "category",
  val position: Int = 0,
)

@Entity(
  tableName = "finance_transactions",
  foreignKeys = [
    ForeignKey(entity = FinanceCategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = RecurringTransactionEntity::class, parentColumns = ["id"], childColumns = ["recurringSourceId"], onDelete = ForeignKey.SET_NULL),
  ],
  indices = [Index("categoryId"), Index("date"), Index(value = ["recurringSourceId", "recurringPeriod"], unique = true)],
)
data class FinanceTransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val type: String,
  val amountMinor: Long,
  val categoryId: Long,
  val date: String,
  val timeMinutes: Int? = null,
  val note: String = "",
  val isRecurringGenerated: Boolean = false,
  val recurringSourceId: Long? = null,
  val recurringPeriod: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

/** categoryKey=0 is the overall budget; a positive key refers to an expense category. */
@Entity(tableName = "finance_budgets", indices = [Index(value = ["monthKey", "categoryKey"], unique = true)])
data class BudgetEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val monthKey: String,
  val categoryKey: Long = 0,
  val limitMinor: Long,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "recurring_transactions",
  foreignKeys = [ForeignKey(entity = FinanceCategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.RESTRICT)],
  indices = [Index("categoryId"), Index(value = ["enabled", "nextDate"])],
)
data class RecurringTransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val type: String,
  val amountMinor: Long,
  val categoryId: Long,
  val note: String = "",
  val cadence: String = "MONTHLY",
  val intervalCount: Int = 1,
  val anchorDate: String,
  val nextDate: String = anchorDate,
  val lastGeneratedPeriod: String? = null,
  val enabled: Boolean = true,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "savings_goals",
  foreignKeys = [ForeignKey(entity = FinanceCategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.RESTRICT)],
  indices = [Index("deadline"), Index("categoryId")],
)
data class SavingsGoalEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val targetAmountMinor: Long,
  val deadline: String? = null,
  val note: String = "",
  val color: Long = 0xFF17BD98,
  val icon: String = "savings",
  val createdAt: Long = System.currentTimeMillis(),
  val completedAt: Long? = null,
  val categoryId: Long? = null,
)

@Entity(
  tableName = "savings_contributions",
  foreignKeys = [ForeignKey(entity = SavingsGoalEntity::class, parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index("goalId"), Index("date")],
)
data class SavingsContributionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val goalId: Long,
  val amountMinor: Long,
  val date: String,
  val note: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

data class FinanceTransactionRecord(
  @Embedded val transaction: FinanceTransactionEntity,
  val categoryName: String,
  val categoryColor: Long,
  val categoryIcon: String,
)

data class FinancePeriodTotals(val incomeMinor: Long = 0, val expenseMinor: Long = 0, val transactionCount: Int = 0) {
  val balanceMinor: Long get() = incomeMinor - expenseMinor
}

data class FinanceCategoryTotal(val categoryId: Long, val name: String, val color: Long, val icon: String, val totalMinor: Long, val transactionCount: Int)
data class FinanceDailyTotal(val date: String, val incomeMinor: Long, val expenseMinor: Long)
data class SavingsGoalRecord(@Embedded val goal: SavingsGoalEntity, val currentAmountMinor: Long)
data class SavingsMonthTotal(val monthKey: String, val totalMinor: Long)

/** Used by the one additive migration; SQL mirrors Room's exported schema. */
object FinanceSchema {
  val createStatements = listOf(
    "CREATE TABLE IF NOT EXISTS `finance_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `color` INTEGER NOT NULL, `icon` TEXT NOT NULL, `position` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_categories_type_name` ON `finance_categories` (`type`, `name`)",
    "CREATE TABLE IF NOT EXISTS `recurring_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, `note` TEXT NOT NULL, `cadence` TEXT NOT NULL, `intervalCount` INTEGER NOT NULL, `anchorDate` TEXT NOT NULL, `nextDate` TEXT NOT NULL, `lastGeneratedPeriod` TEXT, `enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `finance_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
    "CREATE INDEX IF NOT EXISTS `index_recurring_transactions_categoryId` ON `recurring_transactions` (`categoryId`)",
    "CREATE INDEX IF NOT EXISTS `index_recurring_transactions_enabled_nextDate` ON `recurring_transactions` (`enabled`, `nextDate`)",
    "CREATE TABLE IF NOT EXISTS `finance_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, `date` TEXT NOT NULL, `timeMinutes` INTEGER, `note` TEXT NOT NULL, `isRecurringGenerated` INTEGER NOT NULL, `recurringSourceId` INTEGER, `recurringPeriod` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `finance_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`recurringSourceId`) REFERENCES `recurring_transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)",
    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_categoryId` ON `finance_transactions` (`categoryId`)",
    "CREATE INDEX IF NOT EXISTS `index_finance_transactions_date` ON `finance_transactions` (`date`)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_transactions_recurringSourceId_recurringPeriod` ON `finance_transactions` (`recurringSourceId`, `recurringPeriod`)",
    "CREATE TABLE IF NOT EXISTS `finance_budgets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `monthKey` TEXT NOT NULL, `categoryKey` INTEGER NOT NULL, `limitMinor` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_budgets_monthKey_categoryKey` ON `finance_budgets` (`monthKey`, `categoryKey`)",
    "CREATE TABLE IF NOT EXISTS `savings_goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `targetAmountMinor` INTEGER NOT NULL, `deadline` TEXT, `note` TEXT NOT NULL, `color` INTEGER NOT NULL, `icon` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `completedAt` INTEGER)",
    "CREATE INDEX IF NOT EXISTS `index_savings_goals_deadline` ON `savings_goals` (`deadline`)",
    "CREATE TABLE IF NOT EXISTS `savings_contributions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goalId` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL, `date` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`goalId`) REFERENCES `savings_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
    "CREATE INDEX IF NOT EXISTS `index_savings_contributions_goalId` ON `savings_contributions` (`goalId`)",
    "CREATE INDEX IF NOT EXISTS `index_savings_contributions_date` ON `savings_contributions` (`date`)",
  )
}
