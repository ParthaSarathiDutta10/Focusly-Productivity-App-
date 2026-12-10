package com.focusly.app.feature.finance

import com.focusly.app.core.database.FinanceCategoryEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.time.LocalDate

data class BudgetStatus(val limitMinor: Long, val spentMinor: Long, val remainingMinor: Long, val fraction: Float, val usagePercent: String)

object FinanceMath {
  const val MAX_AMOUNT_MINOR = 999_999_999_999L
  val transactionTypes = setOf("INCOME", "EXPENSE")
  val categoryTypes = transactionTypes + "SAVINGS"
  val cadences = setOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY")

  /** Decimal input rounds half-up to one poisha. Floating-point never enters money arithmetic. */
  fun parseMinor(input: String): Long {
    val cleaned = input.trim().removePrefix("৳").replace(",", "").map { char ->
      if (char.isDigit()) Character.digit(char, 10).toString() else char.toString()
    }.joinToString("")
    require(cleaned.isNotBlank() && cleaned.length <= 40) { "Enter a valid amount" }
    require(cleaned.matches(Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)"))) { "Enter a decimal amount" }
    val decimal = try { BigDecimal(cleaned) }
      catch (_: NumberFormatException) { throw IllegalArgumentException("Enter a valid amount") }
    require(decimal.abs() <= BigDecimal.valueOf(MAX_AMOUNT_MINOR, 2)) { "Amount is too large" }
    val amount = try { decimal.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact() }
      catch (_: ArithmeticException) { throw IllegalArgumentException("Amount is too large") }
      catch (_: NumberFormatException) { throw IllegalArgumentException("Enter a valid amount") }
    require(amount in -MAX_AMOUNT_MINOR..MAX_AMOUNT_MINOR) { "Amount is too large" }
    return amount
  }

  fun decimalAmount(amountMinor: Long): String = BigDecimal.valueOf(amountMinor, 2).toPlainString()

  fun formatMoney(amountMinor: Long): String {
    val amount = BigDecimal.valueOf(amountMinor, 2)
    val number = DecimalFormat("#,##0.##").format(amount.abs())
    return (if (amountMinor < 0) "-" else "") + "৳" + number
  }

  fun ratio(currentMinor: Long, targetMinor: Long): Float =
    if (targetMinor <= 0) 0f else BigDecimal.valueOf(currentMinor)
      .divide(BigDecimal.valueOf(targetMinor), 6, RoundingMode.HALF_UP)
      .toFloat().coerceIn(0f, 1f)

  fun budget(limitMinor: Long, spentMinor: Long): BudgetStatus {
    require(limitMinor > 0 && spentMinor >= 0)
    val percent = BigDecimal.valueOf(spentMinor).multiply(BigDecimal("100")).divide(BigDecimal.valueOf(limitMinor), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    return BudgetStatus(limitMinor, spentMinor, limitMinor - spentMinor, ratio(spentMinor, limitMinor), percent)
  }

  /** Keep the original day-of-month through short months and leap years. */
  fun nextOccurrence(anchor: LocalDate, current: LocalDate, cadence: String, interval: Int = 1): LocalDate {
    require(interval in 1..365) { "Interval must be between 1 and 365" }
    return when (cadence) {
      "DAILY" -> current.plusDays(interval.toLong())
      "WEEKLY" -> current.plusWeeks(interval.toLong())
      "MONTHLY" -> current.plusMonths(interval.toLong()).let { next ->
        next.withDayOfMonth(anchor.dayOfMonth.coerceAtMost(next.lengthOfMonth()))
      }
      "YEARLY" -> current.plusYears(interval.toLong()).withMonth(anchor.monthValue).let { next ->
        next.withDayOfMonth(anchor.dayOfMonth.coerceAtMost(next.lengthOfMonth()))
      }
      else -> throw IllegalArgumentException("Choose a supported recurrence")
    }
  }

  fun defaultCategories(): List<FinanceCategoryEntity> {
    val expenses = listOf(
      "Food" to "restaurant", "Transport" to "directions_bus", "Shopping" to "shopping_bag",
      "Bills" to "receipt", "Education" to "school", "Health" to "medical_services",
      "Home" to "home", "Entertainment" to "movie", "Subscriptions" to "subscriptions",
      "Travel" to "flight", "Other" to "category",
    )
    val incomes = listOf("Salary" to "work", "Freelance" to "laptop", "Business" to "storefront", "Gift" to "card_giftcard", "Other" to "category")
    val colors = listOf(0xFF17BD98, 0xFF18BBCB, 0xFFAA81FF, 0xFFF5BE89, 0xFF9FC4FF)
    return expenses.mapIndexed { index, (name, icon) -> FinanceCategoryEntity(name = name, type = "EXPENSE", color = colors[index % colors.size], icon = icon, position = index) } +
      incomes.mapIndexed { index, (name, icon) -> FinanceCategoryEntity(name = name, type = "INCOME", color = 0xFF17BD98, icon = icon, position = index) }
  }
}
