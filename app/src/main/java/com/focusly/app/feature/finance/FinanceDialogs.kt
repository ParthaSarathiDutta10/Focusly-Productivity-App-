package com.focusly.app.feature.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusly.app.core.database.*
import com.focusly.app.core.designsystem.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Composable
internal fun TransactionEditor(value: FinanceTransactionEntity, categories: List<FinanceCategoryEntity>, vm: FinanceViewModel, onClose: () -> Unit) {
  var type by remember(value.id) { mutableStateOf(value.type) }
  var amount by remember(value.id) { mutableStateOf(if (value.amountMinor == 0L) "" else FinanceMath.decimalAmount(value.amountMinor)) }
  var categoryId by remember(value.id) { mutableStateOf(value.categoryId) }
  var date by remember(value.id) { mutableStateOf(value.date) }
  var time by remember(value.id) { mutableStateOf(value.timeMinutes?.let { LocalTime.of(it / 60, it % 60).toString() } ?: "") }
  var note by remember(value.id) { mutableStateOf(value.note) }
  var localError by remember { mutableStateOf<String?>(null) }
  var delete by remember { mutableStateOf(false) }
  val busy by vm.busy.collectAsState()
  val error by vm.error.collectAsState()
  LaunchedEffect(categories, type) {
    if (categories.none { it.id == categoryId && it.type == type }) categoryId = categories.firstOrNull { it.type == type }?.id ?: 0
  }
  FinanceFormDialog(if (value.id == 0L) "Log ${type.lowercase()}" else "Edit transaction", onClose) {
    FinanceChoices(listOf("EXPENSE" to "Expense", "INCOME" to "Income"), type, { selected -> type = selected; categoryId = categories.firstOrNull { it.type == selected }?.id ?: 0 }, FinanceGreen)
    FinanceField("Amount · BDT", amount, { amount = it }, numeric = true)
    Text("Category", color = TextMuted, fontSize = 12.sp)
    FinanceChoices(categories.filter { it.type == type }.map { it.id.toString() to it.name }, categoryId.toString(), { categoryId = it.toLong() }, FinanceGreen)
    AddFinanceCategory(type, vm)
    FinanceField("Date · YYYY-MM-DD", date, { date = it })
    FinanceField("Time · HH:mm (optional)", time, { time = it })
    FinanceField("Note", note, { note = it }, singleLine = false)
    if (value.isRecurringGenerated) Text("This is a scheduled bookkeeping record. Editing it keeps its occurrence identity.", color = TextMuted, fontSize = 11.sp)
    FinanceError(localError ?: error)
    PrimaryButton("Save transaction", {
      runCatching {
        LocalDate.parse(date)
        val minutes = time.takeIf { it.isNotBlank() }?.let { LocalTime.parse(it).let { clock -> clock.hour * 60 + clock.minute } }
        value.copy(type = type, amountMinor = FinanceMath.parseMinor(amount), categoryId = categoryId, date = date, timeMinutes = minutes, note = note)
      }.onSuccess { localError = null; vm.saveTransaction(it, onClose) }.onFailure { localError = "Check the amount, date, and time" }
    }, color = FinanceGreen, enabled = !busy)
    if (value.id != 0L) TextButton({ delete = true }, Modifier.fillMaxWidth()) { Text("Delete transaction", color = Rose) }
  }
  if (delete) FinanceDeleteDialog("Delete transaction?", "This removes this recorded ${value.type.lowercase()}.", { delete = false }, { vm.deleteTransaction(value.id) { delete = false; onClose() } })
}

@Composable
internal fun SavingsEditor(value: SavingsGoalEntity, categories: List<FinanceCategoryEntity>, vm: FinanceViewModel, onClose: () -> Unit) {
  var name by remember(value.id) { mutableStateOf(value.name) }
  var categoryId by remember(value.id) { mutableStateOf(value.categoryId) }
  var target by remember(value.id) { mutableStateOf(if (value.targetAmountMinor == 0L) "" else FinanceMath.decimalAmount(value.targetAmountMinor)) }
  var seed by remember { mutableStateOf("") }
  var deadline by remember(value.id) { mutableStateOf(value.deadline ?: "") }
  var note by remember(value.id) { mutableStateOf(value.note) }
  var color by remember(value.id) { mutableStateOf(value.color) }
  var icon by remember(value.id) { mutableStateOf(value.icon) }
  var localError by remember { mutableStateOf<String?>(null) }
  val busy by vm.busy.collectAsState()
  val error by vm.error.collectAsState()
  FinanceFormDialog(if (value.id == 0L) "New Savings Vault" else "Edit Savings Vault", onClose) {
    Text("VAULT IDENTITY", fontSize = 10.sp, color = TextMuted)
    FinanceField("Vault name", name, { name = it })
    Text("Savings category", color = TextMuted, fontSize = 12.sp)
    FinanceChoices(
      listOf("" to "Uncategorized") + categories.filter { it.type == "SAVINGS" }.map { it.id.toString() to it.name },
      categoryId?.toString().orEmpty(),
      { categoryId = it.toLongOrNull() },
      FinanceGreen,
    )
    AddFinanceCategory("SAVINGS", vm)
    FinanceField("Total target · BDT", target, { target = it }, numeric = true)
    if (value.id == 0L) FinanceField("Initial contribution · BDT (optional)", seed, { seed = it }, numeric = true)
    FinanceField("Deadline · YYYY-MM-DD (optional)", deadline, { deadline = it })
    Text("VISUAL VAULT BRANDING", fontSize = 10.sp, color = TextMuted)
    FinanceChoices(listOf("savings" to "Savings", "flight" to "Vacation", "shield" to "Emergency", "laptop" to "Hardware", "home" to "Home", "school" to "Study"), icon, { icon = it }, FinanceGreen)
    FinanceColorPicker(color, { color = it })
    FinanceField("Notes", note, { note = it }, singleLine = false)
    Text("Track contributions you record. Creating a vault does not move money at your bank.", color = TextMuted, fontSize = 11.sp)
    FinanceError(localError ?: error)
    PrimaryButton(if (value.id == 0L) "Create Savings Vault" else "Save vault", {
      runCatching {
        val due = deadline.takeIf { it.isNotBlank() }?.also { LocalDate.parse(it) }
        val seedMinor = if (seed.isBlank()) 0 else FinanceMath.parseMinor(seed)
        value.copy(name = name, targetAmountMinor = FinanceMath.parseMinor(target), deadline = due, note = note, color = color, icon = icon, categoryId = categoryId) to seedMinor
      }.onSuccess { (goal, initial) -> localError = null; vm.saveSavings(goal, initial, onClose) }.onFailure { localError = "Check the target, initial contribution, and deadline" }
    }, color = FinanceGreen, enabled = !busy)
  }
}

@Composable
internal fun ContributionEditor(value: SavingsContributionEntity, vm: FinanceViewModel, onClose: () -> Unit) {
  var amount by remember(value.id) { mutableStateOf(if (value.amountMinor == 0L) "" else FinanceMath.decimalAmount(value.amountMinor)) }
  var date by remember(value.id) { mutableStateOf(value.date) }
  var note by remember(value.id) { mutableStateOf(value.note) }
  var localError by remember { mutableStateOf<String?>(null) }
  val error by vm.error.collectAsState()
  val busy by vm.busy.collectAsState()
  FinanceFormDialog(if (value.id == 0L) "Record contribution" else "Edit contribution", onClose) {
    FinanceField("Amount saved · BDT", amount, { amount = it }, numeric = true)
    FinanceField("Date · YYYY-MM-DD", date, { date = it })
    FinanceField("Note", note, { note = it }, singleLine = false)
    Text("This updates your local savings record.", fontSize = 11.sp, color = TextMuted)
    FinanceError(localError ?: error)
    PrimaryButton("Save contribution", {
      runCatching { LocalDate.parse(date); value.copy(amountMinor = FinanceMath.parseMinor(amount), date = date, note = note) }
        .onSuccess { localError = null; vm.saveContribution(it, onClose) }.onFailure { localError = "Check the amount and date" }
    }, color = FinanceGreen, enabled = !busy)
  }
}

@Composable
internal fun FinanceFilterEditor(value: FinanceFilter, categories: List<FinanceCategoryEntity>, onClose: () -> Unit, onSave: (FinanceFilter) -> Unit) {
  var start by remember { mutableStateOf(value.start.toString()) }
  var end by remember { mutableStateOf(value.end.toString()) }
  var min by remember { mutableStateOf(value.minAmount?.let(FinanceMath::decimalAmount) ?: "") }
  var max by remember { mutableStateOf(value.maxAmount?.let(FinanceMath::decimalAmount) ?: "") }
  var category by remember { mutableStateOf(value.categoryId?.toString() ?: "all") }
  var error by remember { mutableStateOf<String?>(null) }
  FinanceFormDialog("Transaction filters", onClose) {
    FinanceField("Start date · YYYY-MM-DD", start, { start = it })
    FinanceField("End date · YYYY-MM-DD", end, { end = it })
    FinanceChoices(listOf("all" to "All categories") + categories.filter { it.type in FinanceMath.transactionTypes && (value.type == null || it.type == value.type) }.map { it.id.toString() to it.name }, category, { category = it }, FinanceGreen)
    FinanceField("Minimum amount · BDT (optional)", min, { min = it }, numeric = true)
    FinanceField("Maximum amount · BDT (optional)", max, { max = it }, numeric = true)
    FinanceError(error)
    PrimaryButton("Apply filters", {
      runCatching {
        val first = LocalDate.parse(start); val last = LocalDate.parse(end)
        require(last >= first && ChronoUnit.DAYS.between(first, last) <= 36_525)
        val minimum = if (min.isBlank()) null else FinanceMath.parseMinor(min)
        val maximum = if (max.isBlank()) null else FinanceMath.parseMinor(max)
        require(minimum == null || minimum >= 0)
        require(maximum == null || maximum >= (minimum ?: 0))
        value.copy(start = first, end = last, categoryId = category.takeUnless { it == "all" }?.toLong(), minAmount = minimum, maxAmount = maximum)
      }.onSuccess(onSave).onFailure { error = "Use valid dates and an ordered amount range" }
    }, color = FinanceGreen)
    TextButton({ onSave(FinanceFilter(query = value.query)) }, Modifier.fillMaxWidth()) { Text("Reset to this month") }
  }
}

@Composable
private fun AddFinanceCategory(type: String, vm: FinanceViewModel) {
  var open by remember(type) { mutableStateOf(false) }
  val busy by vm.busy.collectAsState()
  TextButton({ open = true }, enabled = !busy) { Text("+ New category") }
  if (open) {
    var name by remember { mutableStateOf("") }
    val error by vm.error.collectAsState()
    FinanceFormDialog("New ${type.lowercase()} category", { if (!busy) open = false }) {
      FinanceField("Category name", name, { name = it })
      FinanceError(error)
      PrimaryButton("Save category", {
        vm.saveCategory(FinanceCategoryEntity(name = name, type = type)) { open = false }
      }, color = FinanceGreen, enabled = name.isNotBlank() && !busy)
    }
  }
}

@Composable
internal fun CategoryManager(categories: List<FinanceCategoryEntity>, vm: FinanceViewModel, onClose: () -> Unit) {
  var editing by remember { mutableStateOf<FinanceCategoryEntity?>(null) }
  var name by remember { mutableStateOf("") }
  var type by remember { mutableStateOf("EXPENSE") }
  var color by remember { mutableStateOf(0xFF17BD98) }
  var icon by remember { mutableStateOf("category") }
  val error by vm.error.collectAsState()
  val busy by vm.busy.collectAsState()
  fun reset() { editing = null; name = ""; type = "EXPENSE"; color = 0xFF17BD98; icon = "category" }
  FinanceFormDialog("Finance categories", onClose) {
    LazyColumn(Modifier.height(220.dp)) {
      items(categories, key = { it.id }) { category ->
        Row(Modifier.fillMaxWidth().clickable { editing = category; name = category.name; type = category.type; color = category.color; icon = category.icon }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(financeIcon(category.icon), null, tint = Color(category.color), modifier = Modifier.size(21.dp))
          Column(Modifier.weight(1f).padding(start = 9.dp)) { Text(category.name, fontSize = 13.sp); Text(category.type.lowercase(), color = TextMuted, fontSize = 10.sp) }
          IconButton({ vm.deleteCategory(category.id) }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "Delete ${category.name}", tint = TextMuted) }
        }
      }
    }
    Text(if (editing == null) "ADD CATEGORY" else "EDIT CATEGORY", fontSize = 10.sp, color = TextMuted)
    FinanceField("Category name", name, { name = it })
    FinanceChoices(listOf("EXPENSE" to "Expense", "INCOME" to "Income", "SAVINGS" to "Savings"), type, { type = it }, FinanceGreen)
    FinanceChoices(listOf("restaurant" to "Food", "directions_bus" to "Transit", "receipt" to "Bills", "laptop" to "Work", "flight" to "Travel", "category" to "Other"), icon, { icon = it })
    FinanceColorPicker(color, { color = it })
    FinanceError(error)
    PrimaryButton("Save category", { vm.saveCategory((editing ?: FinanceCategoryEntity(name = "")).copy(name = name, type = type, color = color, icon = icon), ::reset) }, color = FinanceGreen, enabled = !busy)
    if (editing != null) TextButton(::reset, Modifier.fillMaxWidth()) { Text("Add another category") }
    Text("Categories used by records cannot be deleted or change type.", fontSize = 11.sp, color = TextMuted)
  }
}

@Composable
internal fun BudgetManager(month: YearMonth, categories: List<FinanceCategoryEntity>, budgets: List<BudgetEntity>, vm: FinanceViewModel, onClose: () -> Unit) {
  var key by remember { mutableStateOf(0L) }
  var amount by remember { mutableStateOf(budgets.firstOrNull { it.categoryKey == 0L }?.limitMinor?.let(FinanceMath::decimalAmount) ?: "") }
  var localError by remember { mutableStateOf<String?>(null) }
  val error by vm.error.collectAsState()
  val busy by vm.busy.collectAsState()
  FinanceFormDialog("Monthly budgets · $month", onClose) {
    budgets.forEach { budget ->
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${if (budget.categoryKey == 0L) "Overall" else categories.find { it.id == budget.categoryKey }?.name ?: "Category"}: ${FinanceMath.formatMoney(budget.limitMinor)}", Modifier.weight(1f), fontSize = 13.sp)
        IconButton({ vm.deleteBudget(budget.id) }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "Remove budget", tint = TextMuted) }
      }
    }
    FinanceChoices(listOf("0" to "Overall") + categories.filter { it.type == "EXPENSE" }.map { it.id.toString() to it.name }, key.toString(), { selected -> key = selected.toLong(); amount = budgets.find { it.categoryKey == key }?.limitMinor?.let(FinanceMath::decimalAmount) ?: "" }, FinanceGreen)
    FinanceField("Monthly limit · BDT", amount, { amount = it }, numeric = true)
    FinanceError(localError ?: error)
    PrimaryButton("Save budget", {
      runCatching { BudgetEntity(monthKey = month.toString(), categoryKey = key, limitMinor = FinanceMath.parseMinor(amount)) }
        .onSuccess { localError = null; vm.saveBudget(it) }.onFailure { localError = "Enter a valid budget amount" }
    }, color = FinanceGreen, enabled = !busy)
    Text("Overall and category limits are independent. Choose a different month from the Finance header.", fontSize = 11.sp, color = TextMuted)
  }
}

@Composable
internal fun RecurringManager(categories: List<FinanceCategoryEntity>, recurring: List<RecurringTransactionEntity>, vm: FinanceViewModel, onClose: () -> Unit) {
  var editing by remember { mutableStateOf<RecurringTransactionEntity?>(null) }
  var type by remember { mutableStateOf("EXPENSE") }
  var category by remember { mutableStateOf(categories.firstOrNull { it.type == "EXPENSE" }?.id ?: 0) }
  var amount by remember { mutableStateOf("") }
  var note by remember { mutableStateOf("") }
  var cadence by remember { mutableStateOf("MONTHLY") }
  var interval by remember { mutableStateOf("1") }
  var anchor by remember { mutableStateOf(LocalDate.now().toString()) }
  var next by remember { mutableStateOf(anchor) }
  var localError by remember { mutableStateOf<String?>(null) }
  val busy by vm.busy.collectAsState()
  val error by vm.error.collectAsState()
  fun reset() { editing = null; amount = ""; note = ""; anchor = LocalDate.now().toString(); next = anchor; interval = "1" }
  LaunchedEffect(categories, type) {
    if (categories.none { it.id == category && it.type == type }) category = categories.firstOrNull { it.type == type }?.id ?: 0
  }
  FinanceFormDialog("Recurring records", onClose) {
    Text("Scheduled bookkeeping entries are generated locally. They do not make payments.", color = TextMuted, fontSize = 11.sp)
    LazyColumn(Modifier.heightIn(max = 220.dp)) {
      items(recurring, key = { it.id }) { item ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f).clickable {
            editing = item; type = item.type; category = item.categoryId; amount = FinanceMath.decimalAmount(item.amountMinor); note = item.note
            cadence = item.cadence; interval = item.intervalCount.toString(); anchor = item.anchorDate; next = item.nextDate
          }) {
            Text(item.note.ifBlank { categories.find { it.id == item.categoryId }?.name ?: "Recurring entry" }, fontSize = 13.sp)
            Text("${FinanceMath.formatMoney(item.amountMinor)} · ${item.cadence.lowercase()} · Next ${item.nextDate}", color = TextMuted, fontSize = 10.sp)
          }
          Switch(item.enabled, { vm.enableRecurring(item.id, it) }, enabled = !busy)
          IconButton({ vm.deleteRecurring(item.id) }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "Delete recurring rule", tint = TextMuted) }
        }
      }
    }
    Text(if (editing == null) "NEW RECURRENCE" else "EDIT RECURRENCE", fontSize = 10.sp, color = TextMuted)
    FinanceChoices(listOf("EXPENSE" to "Expense", "INCOME" to "Income"), type, { type = it; category = categories.firstOrNull { item -> item.type == it }?.id ?: 0 }, FinanceGreen)
    FinanceField("Amount · BDT", amount, { amount = it }, numeric = true)
    FinanceChoices(categories.filter { it.type == type }.map { it.id.toString() to it.name }, category.toString(), { category = it.toLong() }, FinanceGreen)
    FinanceField("Bill / salary note", note, { note = it })
    FinanceChoices(FinanceMath.cadences.map { it to it.lowercase().replaceFirstChar(Char::titlecase) }, cadence, { cadence = it })
    FinanceField("Interval count", interval, { interval = it }, numeric = true)
    FinanceField("Original start · YYYY-MM-DD", anchor, { anchor = it; if (editing == null) next = it })
    FinanceField("Next occurrence · YYYY-MM-DD", next, { next = it })
    FinanceError(localError ?: error)
    PrimaryButton("Save recurrence", {
      runCatching {
        LocalDate.parse(anchor); LocalDate.parse(next)
        (editing ?: RecurringTransactionEntity(type = type, amountMinor = 0, categoryId = category, anchorDate = anchor))
          .copy(type = type, amountMinor = FinanceMath.parseMinor(amount), categoryId = category, note = note, cadence = cadence, intervalCount = interval.toInt(), anchorDate = anchor, nextDate = next)
      }.onSuccess { localError = null; vm.saveRecurring(it, ::reset) }.onFailure { localError = "Check the amount, interval, and dates" }
    }, color = FinanceGreen, enabled = !busy)
    if (editing != null) TextButton(::reset, Modifier.fillMaxWidth()) { Text("Add another recurrence") }
  }
}
